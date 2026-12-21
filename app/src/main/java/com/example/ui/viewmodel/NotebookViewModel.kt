package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.example.UpscApplication
import com.example.data.db.NotebookPageEntity
import com.example.data.db.NotebookProgress
import com.example.data.db.NotebookSearchHit
import com.example.data.db.NotebookWithStats
import com.example.data.notebook.NotebookExports
import com.example.data.notebook.NotebookRepository
import com.example.data.notebook.OcrLanguages
import com.example.data.notebook.SearchablePdfGenerator
import com.example.data.tts.GlobalTtsManager
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NotebookUiState(
    val notebooks: List<NotebookWithStats> = emptyList(),
    val pages: List<NotebookPageEntity> = emptyList(),
    val progress: NotebookProgress? = null,
    val workInfos: List<WorkInfo> = emptyList(),
    val currentNotebookId: Long = -1L,
    val searchResults: List<NotebookSearchHit> = emptyList(),
    val searchQuery: String = "",
    val cloudConsent: Boolean = false,
    val processingLanguage: String = OcrLanguages.AUTO,
    val busy: Boolean = false,
    val currentPage: NotebookPageEntity? = null
)

/** One-shot UI effects: snackbars and share intents. */
sealed interface NotebookEvent {
    data class Toast(val message: String) : NotebookEvent
    data class ShareFile(val file: File, val mimeType: String) : NotebookEvent
}

/**
 * State holder for the Notebook Digitization section (Modules 1–5).
 * Owns import/OCR/export flows; page text editing with undo/redo lives here
 * so history survives navigation within the app shell.
 */
class NotebookViewModel(
    private val app: UpscApplication,
    private val repository: NotebookRepository,
    @Suppress("unused") private val tts: GlobalTtsManager,
    private val pdfGenerator: SearchablePdfGenerator
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotebookUiState())
    val uiState: StateFlow<NotebookUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<NotebookEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<NotebookEvent> = _events.asSharedFlow()

    private val notebookPrefs =
        app.getSharedPreferences("notebook_prefs", Context.MODE_PRIVATE)

    private var notebooksJob: Job? = null
    private var pagesJob: Job? = null
    private var progressJob: Job? = null
    private var workJob: Job? = null
    private var searchJob: Job? = null

    // per-page edit history for undo/redo (Module 2)
    private val undoStacks = HashMap<Long, ArrayDeque<String>>()
    private val redoStacks = HashMap<Long, ArrayDeque<String>>()

    init {
        _uiState.update {
            it.copy(cloudConsent = notebookPrefs.getBoolean(KEY_CLOUD_CONSENT, false))
        }
        observeNotebooks()
    }

    // ------------------------------------------------------------ observation

    private fun observeNotebooks() {
        notebooksJob?.cancel()
        notebooksJob = repository.observeNotebooks()
            .viewModelCollect { list -> _uiState.update { it.copy(notebooks = list) } }
    }

    fun openNotebook(notebookId: Long) {
        if (_uiState.value.currentNotebookId == notebookId && pagesJob?.isActive == true) return
        _uiState.update { it.copy(currentNotebookId = notebookId) }
        pagesJob?.cancel()
        pagesJob = repository.observePages(notebookId)
            .viewModelCollect { pages -> _uiState.update { it.copy(pages = pages) } }
        progressJob?.cancel()
        progressJob = repository.observeProgress(notebookId)
            .viewModelCollect { p -> _uiState.update { it.copy(progress = p) } }
        workJob?.cancel()
        workJob = repository.observeProcessingWork(notebookId)
            .viewModelCollect { infos -> _uiState.update { it.copy(workInfos = infos) } }
    }

    fun closeNotebook() {
        pagesJob?.cancel()
        progressJob?.cancel()
        workJob?.cancel()
        _uiState.update { it.copy(currentNotebookId = -1L, pages = emptyList(), progress = null, workInfos = emptyList()) }
    }

    // --------------------------------------------------------------- notebook

    fun createNotebook(title: String, subject: String, topic: String, language: String) {
        viewModelScope.launch {
            runCatching {
                val id = repository.createNotebook(title, subject, topic, language)
                openNotebook(id)
            }.onSuccess { toast("ચોપડી બનાવી દીધી ✓") }
                .onFailure { toast("ચોપડી બનાવી શકાઈ નહીં") }
        }
    }

    fun renameNotebook(id: Long, title: String, subject: String, topic: String) {
        val language = _uiState.value.notebooks
            .firstOrNull { it.notebook.id == id }?.notebook?.language
            ?: OcrLanguages.GUJ
        viewModelScope.launch {
            runCatching {
                repository.updateNotebookMeta(id, title, subject, topic, language)
            }
                .onSuccess { toast("ચોપડી સાચવી ✓") }
                .onFailure { toast("સાચવી શકાઈ નહીં") }
        }
    }

    fun deleteNotebook(id: Long) {
        viewModelScope.launch {
            runCatching { repository.deleteNotebook(id) }
                .onSuccess { toast("ચોપડી દૂર કરી ✓ (તમારી તમામ ફાઇલો પણ)") }
                .onFailure { toast("દૂર કરી શકાઈ નહીં") }
        }
    }

    // ---------------------------------------------------------------- imports

    fun importCameraCapture(notebookId: Long, uri: Uri) = importUris(notebookId, listOf(uri))

    fun importImages(notebookId: Long, uris: List<Uri>) = importUris(notebookId, uris)

    private fun importUris(notebookId: Long, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val count = runCatching { repository.importImageUris(notebookId, uris) }
                .getOrDefault(0)
            _uiState.update { it.copy(busy = false) }
            toast(
                if (count > 0) "$count પૃષ્ઠ ઉમેરાયા ✓"
                else "છબી ઉમેરી શકાઈ નહીં"
            )
        }
    }

    fun importPdf(notebookId: Long, uri: Uri, pageCount: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(busy = true) }
            val count = runCatching { repository.importPdf(notebookId, uri, pageCount) }
                .getOrDefault(0)
            _uiState.update { it.copy(busy = false) }
            toast(
                if (count > 0) "PDF માંથી $count પૃષ્ઠ ઉમેરાયા ✓"
                else "PDF વાંચી શકાઈ નહીં"
            )
        }
    }

    // ------------------------------------------------------------------ pages

    fun rotatePage(page: NotebookPageEntity) {
        viewModelScope.launch {
            val path = runCatching { repository.rotatePage(page) }.getOrNull()
            if (path != null) toast("પૃષ્ઠ ${page.pageNumber} ફર્યું ✓")
            else toast("ફેરવી શકાઈ નહીં")
        }
    }

    fun deletePage(page: NotebookPageEntity) {
        viewModelScope.launch {
            runCatching { repository.deletePage(page) }
                .onSuccess { toast("પૃષ્ઠ દૂર કર્યું ✓") }
                .onFailure { toast("દૂર કરી શકાઈ નહીં") }
        }
    }

    fun movePage(page: NotebookPageEntity, direction: Int) {
        val current = _uiState.value.pages
        val index = current.indexOfFirst { it.id == page.id }
        val target = index + direction
        if (index < 0 || target < 0 || target >= current.size) return
        val reordered = current.map { it.id }.toMutableList().also {
            val moved = it.removeAt(index)
            it.add(target, moved)
        }
        viewModelScope.launch {
            runCatching { repository.reorderPages(page.notebookId, reordered) }
        }
    }

    fun cropPage(page: NotebookPageEntity, left: Float, top: Float, right: Float, bottom: Float) {
        viewModelScope.launch {
            val path = runCatching {
                repository.cropPage(page, left, top, right, bottom)
            }.getOrNull()
            if (path != null) toast("ક્રોપ થયું ✓") else toast("ક્રોપ કરી શકાઈ નહીં")
        }
    }

    // ---------------------------------------------------------------- OCR run

    fun setCloudConsent(consent: Boolean) {
        notebookPrefs.edit().putBoolean(KEY_CLOUD_CONSENT, consent).apply()
        _uiState.update { it.copy(cloudConsent = consent) }
    }

    fun setProcessingLanguage(language: String) {
        _uiState.update { it.copy(processingLanguage = language) }
    }

    fun startProcessing() {
        val id = _uiState.value.currentNotebookId
        if (id <= 0) return
        repository.startProcessing(
            notebookId = id,
            useCloud = _uiState.value.cloudConsent,
            language = _uiState.value.processingLanguage
        )
        toast(
            if (_uiState.value.cloudConsent) "OCR શરૂ (ક્લાઉડ + ઓફલાઇન ફોલબેક)"
            else "OCR શરૂ — સંપૂર્ણ ઓફલાઇન"
        )
    }

    fun cancelProcessing() {
        val id = _uiState.value.currentNotebookId
        if (id <= 0) return
        repository.cancelProcessing(id)
        toast("OCR અટકાવ્યું")
    }

    private var singlePageJob: Job? = null

    /** Observes one page (viewer/editor screen). */
    fun openPage(pageId: Long) {
        singlePageJob?.cancel()
        singlePageJob = repository.observePage(pageId)
            .viewModelCollect { page -> _uiState.update { it.copy(currentPage = page) } }
    }

    fun closePage() {
        singlePageJob?.cancel()
        _uiState.update { it.copy(currentPage = null) }
    }

    // ------------------------------------------------------- editing (M2)

    fun saveCorrection(pageId: Long, text: String) {
        val current = currentTextOf(pageId)
        if (current == text) return
        pushUndo(pageId, current)
        viewModelScope.launch { runCatching { repository.saveCorrection(pageId, text) } }
    }

    fun undoEdit(pageId: Long): String? {
        val undo = undoStacks[pageId] ?: return null
        if (undo.isEmpty()) return null
        val previous = undo.removeLast()
        currentTextOf(pageId)?.let { redoStacks.getOrPut(pageId) { ArrayDeque() }.addLast(it) }
        pagesCache[pageId] = previous
        viewModelScope.launch { runCatching { repository.saveCorrection(pageId, previous) } }
        return previous
    }

    fun redoEdit(pageId: Long): String? {
        val redo = redoStacks[pageId] ?: return null
        if (redo.isEmpty()) return null
        val next = redo.removeLast()
        currentTextOf(pageId)?.let { undoStacks.getOrPut(pageId) { ArrayDeque() }.addLast(it) }
        pagesCache[pageId] = next
        viewModelScope.launch { runCatching { repository.saveCorrection(pageId, next) } }
        return next
    }

    fun canUndo(pageId: Long): Boolean = undoStacks[pageId]?.isNotEmpty() == true
    fun canRedo(pageId: Long): Boolean = redoStacks[pageId]?.isNotEmpty() == true

    fun resetPage(pageId: Long, currentText: String) {
        pushUndo(pageId, currentText)
        viewModelScope.launch {
            runCatching { repository.resetToOriginal(pageId) }
                .onSuccess { toast("મૂળ OCR પર પાછું ✓") }
                .onFailure { toast("રીસેટ કરી શકાઈ નહીં") }
        }
    }

    /** Freshest typed text first; flow value as fallback. */
    private fun currentTextOf(pageId: Long): String? =
        pagesCache[pageId]
            ?: _uiState.value.pages.firstOrNull { it.id == pageId }
                ?.let { it.correctedText ?: it.extractedText }

    /** Page text cache so undo works even when the page flow re-emits. */
    private val pagesCache = HashMap<Long, String>()

    fun cachePageText(pageId: Long, text: String) {
        pagesCache[pageId] = text
    }

    private fun pushUndo(pageId: Long, text: String?) {
        if (text == null) return
        undoStacks.getOrPut(pageId) { ArrayDeque() }.addLast(text)
        redoStacks[pageId]?.clear()
    }

    // --------------------------------------------------------------- exports

    fun exportTxt(context: Context, notebookId: Long) = export(notebookId, "txt") { notebook, pages ->
        val content = NotebookExports.buildTxt(notebook, pages)
        val file = exportFile(context, notebook, "txt")
        file.writeText(content)
        file
    }

    fun exportDocx(context: Context, notebookId: Long) = export(notebookId, "docx") { notebook, pages ->
        val bytes = NotebookExports.buildDocx(notebook, pages)
        val file = exportFile(context, notebook, "docx")
        file.writeBytes(bytes)
        file
    }

    fun exportPdf(context: Context, notebookId: Long, originalOnly: Boolean) =
        export(notebookId, "pdf") { notebook, pages ->
            val file = exportFile(context, notebook, "pdf")
            val exportPages = pages.map {
                SearchablePdfGenerator.ExportPage(
                    imagePath = it.originalImagePath,
                    text = it.correctedText ?: it.extractedText,
                    wordBoxesJson = it.wordBoxesJson
                )
            }
            pdfGenerator.export(exportPages, file, withTextLayer = !originalOnly)
            file
        }

    private fun export(
        notebookId: Long,
        kind: String,
        writer: (com.example.data.db.NotebookEntity, List<NotebookPageEntity>) -> File
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val notebook = _uiState.value.notebooks.firstOrNull { it.notebook.id == notebookId }?.notebook
            if (notebook == null) {
                toast("ચોપડી મળી નહીં")
                return@launch
            }
            val pages = repository.getPagesForExport(notebookId)
            runCatching { writer(notebook, pages) }
                .onSuccess { file ->
                    val mime = when (kind) {
                        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                        "pdf" -> "application/pdf"
                        else -> "text/plain"
                    }
                    _events.emit(NotebookEvent.ShareFile(file, mime))
                    toast("એક્સપોર્ટ તૈયાર ✓")
                }
                .onFailure { error ->
                    toast("એક્સપોર્ટ નિષ્ફળ: ${error.message ?: ""}")
                }
        }
    }

    private fun exportFile(context: Context, notebook: com.example.data.db.NotebookEntity, ext: String): File {
        val dir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = notebook.title.replace(Regex("[^\\p{L}\\p{N}]+"), "_").trim('_')
            .ifBlank { "notebook" }
        return File(dir, "${safeName}_${notebook.id}.$ext")
    }

    // ----------------------------------------------------------------- search

    fun search(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update { it.copy(searchResults = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            val results = runCatching { repository.search(query) }.getOrDefault(emptyList())
            _uiState.update { it.copy(searchResults = results) }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update { it.copy(searchQuery = "", searchResults = emptyList()) }
    }

    // ---------------------------------------------------------------- helpers

    /** Collects a flow for the lifetime of this ViewModel. */
    private fun <T> kotlinx.coroutines.flow.Flow<T>.viewModelCollect(
        collector: suspend (T) -> Unit
    ): Job = viewModelScope.launch { collect { collector(it) } }

    private fun toast(message: String) {
        viewModelScope.launch { _events.emit(NotebookEvent.Toast(message)) }
    }

    private companion object {
        const val KEY_CLOUD_CONSENT = "cloud_consent"
    }
}


