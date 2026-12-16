package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.UpscApplication
import com.example.data.background.AppBackgroundTaskType
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.mains.MainsVisionOcrService
import com.example.data.repository.AppRepository
import com.example.data.translator.DocumentTranslationRecord
import com.example.data.translator.DocumentTranslatorService
import com.example.data.translator.TranslatedPdfExporter
import com.example.data.translator.TranslationTargetLanguage
import com.example.data.translator.TranslatorLocalStore
import com.example.data.translator.TranslatorSourceMode
import com.example.ui.components.DateTimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class DocumentTranslatorUiState(
    val sourceMode: TranslatorSourceMode = TranslatorSourceMode.PDF,
    val targetLanguage: TranslationTargetLanguage = TranslationTargetLanguage.GU,
    val keepEnglishTerms: Boolean = true,
    val forceVisionOcr: Boolean = false,
    val bilingualView: Boolean = false,
    val selectedPdfUri: Uri? = null,
    val selectedPdfName: String = "",
    val selectedPdfPageCount: Int = 1,
    val allPagesMode: Boolean = true,
    val startPageText: String = "1",
    val endPageText: String = "10",
    val selectedImageUris: List<Uri> = emptyList(),
    val selectedImageBitmaps: List<Bitmap> = emptyList(),
    val rawTextInput: String = "",
    val isTranslating: Boolean = false,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val progressPhase: String = "",
    val activeResult: DocumentTranslationRecord? = null,
    val history: List<DocumentTranslationRecord> = emptyList(),
    val readerFontSizeSp: Float = 15.5f,
    val isExportingPdf: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

class DocumentTranslatorViewModel(
    private val app: Application,
    private val repository: AppRepository
) : ViewModel() {

    private val translatorService = DocumentTranslatorService(app)
    private val _uiState = MutableStateFlow(DocumentTranslatorUiState())
    val uiState: StateFlow<DocumentTranslatorUiState> = _uiState.asStateFlow()

    private val appScope get() = (app as? UpscApplication)?.applicationScope ?: viewModelScope
    private val taskManager get() = (app as? UpscApplication)?.backgroundTaskManager

    private var activeJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = TranslatorLocalStore.loadAll(app)
            _uiState.value = _uiState.value.copy(history = saved)
        }
    }

    fun clearMessages() {
        _uiState.value = _uiState.value.copy(statusMessage = null, errorMessage = null)
    }

    fun setSourceMode(mode: TranslatorSourceMode) {
        _uiState.value = _uiState.value.copy(sourceMode = mode, errorMessage = null)
    }

    fun setTargetLanguage(lang: TranslationTargetLanguage) {
        _uiState.value = _uiState.value.copy(targetLanguage = lang)
    }

    fun setKeepEnglishTerms(keep: Boolean) {
        _uiState.value = _uiState.value.copy(keepEnglishTerms = keep)
    }

    fun setForceVisionOcr(force: Boolean) {
        _uiState.value = _uiState.value.copy(forceVisionOcr = force)
    }

    fun setBilingualView(bilingual: Boolean) {
        _uiState.value = _uiState.value.copy(bilingualView = bilingual)
    }

    fun setPageRange(allPages: Boolean, startText: String, endText: String) {
        _uiState.value = _uiState.value.copy(
            allPagesMode = allPages,
            startPageText = startText,
            endPageText = endText
        )
    }

    fun setRawTextInput(text: String) {
        _uiState.value = _uiState.value.copy(rawTextInput = text)
    }

    fun setReaderFontSize(sizeSp: Float) {
        _uiState.value = _uiState.value.copy(readerFontSizeSp = sizeSp.coerceIn(12f, 22f))
    }

    fun setSelectedPdf(uri: Uri) {
        viewModelScope.launch {
            val (name, count) = runCatching {
                val n = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
                val pages = app.contentResolver.openInputStream(uri)?.use { stream ->
                    com.tom_roush.pdfbox.pdmodel.PDDocument.load(stream).use { doc -> doc.numberOfPages }
                } ?: 1
                n to pages.coerceAtLeast(1)
            }.getOrDefault("document.pdf" to 1)
            _uiState.value = _uiState.value.copy(
                sourceMode = TranslatorSourceMode.PDF,
                selectedPdfUri = uri,
                selectedPdfName = name,
                selectedPdfPageCount = count,
                endPageText = minOf(count, 20).toString(),
                errorMessage = null
            )
        }
    }

    fun clearSelectedPdf() {
        _uiState.value = _uiState.value.copy(selectedPdfUri = null, selectedPdfName = "", selectedPdfPageCount = 1)
    }

    fun addImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val mergedUris = (_uiState.value.selectedImageUris + uris).take(12)
            val loaded = MainsVisionOcrService.loadBitmapsFromImageUris(app, uris)
            loaded.onSuccess { prepared ->
                val mergedBmps = (_uiState.value.selectedImageBitmaps + prepared.bitmaps).take(12)
                _uiState.value = _uiState.value.copy(
                    sourceMode = TranslatorSourceMode.IMAGE,
                    selectedImageUris = mergedUris,
                    selectedImageBitmaps = mergedBmps,
                    errorMessage = null
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(errorMessage = err.localizedMessage)
            }
        }
    }

    fun removeImageAt(index: Int) {
        val uris = _uiState.value.selectedImageUris.toMutableList()
        val bmps = _uiState.value.selectedImageBitmaps.toMutableList()
        if (index in uris.indices) uris.removeAt(index)
        if (index in bmps.indices) bmps.removeAt(index)
        _uiState.value = _uiState.value.copy(selectedImageUris = uris, selectedImageBitmaps = bmps)
    }

    fun clearImages() {
        _uiState.value = _uiState.value.copy(selectedImageUris = emptyList(), selectedImageBitmaps = emptyList())
    }

    fun startTranslation() {
        val st = _uiState.value
        val taskId = "doc_translator_active"
        activeJob?.cancel()
        activeJob = appScope.launch {
            _uiState.value = _uiState.value.copy(
                isTranslating = true,
                progressCurrent = 0,
                progressTotal = 1,
                progressPhase = "ભાષાંતર શરૂ થઈ રહ્યું છે...",
                errorMessage = null
            )
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.DOCUMENT_TRANSLATOR,
                title = "દસ્તાવેજ ભાષાંતર (${st.targetLanguage.nativeName})",
                detail = "ભાષાંતર શરૂ થઈ રહ્યું છે...",
                routeKey = "doc_translator",
                progressCurrent = 0,
                progressTotal = 1
            )
            try {
                val res = when (st.sourceMode) {
                    TranslatorSourceMode.PDF -> {
                        val uri = st.selectedPdfUri
                        if (uri == null) {
                            taskManager?.finishTask(taskId)
                            _uiState.value = _uiState.value.copy(isTranslating = false, errorMessage = "કૃપા કરીને પહેલા PDF પસંદ કરો.")
                            return@launch
                        }
                        val sPage = if (st.allPagesMode) 1 else (st.startPageText.toIntOrNull() ?: 1).coerceAtLeast(1)
                        val ePage = if (st.allPagesMode) Int.MAX_VALUE else (st.endPageText.toIntOrNull() ?: sPage).coerceAtLeast(sPage)
                        translatorService.translatePdfUri(
                            uri = uri,
                            target = st.targetLanguage,
                            startPage = sPage,
                            endPage = ePage,
                            keepEnglishTerms = st.keepEnglishTerms,
                            forceVisionOcr = st.forceVisionOcr,
                            onProgress = { cur, tot, phase ->
                                val safeTot = tot.coerceAtLeast(1)
                                _uiState.value = _uiState.value.copy(
                                    progressCurrent = cur,
                                    progressTotal = safeTot,
                                    progressPhase = phase
                                )
                                taskManager?.updateTask(taskId, phase, cur, safeTot)
                            }
                        )
                    }

                    TranslatorSourceMode.IMAGE -> {
                        if (st.selectedImageUris.isEmpty()) {
                            taskManager?.finishTask(taskId)
                            _uiState.value = _uiState.value.copy(isTranslating = false, errorMessage = "કૃપા કરીને ઓછામાં ઓછો એક ફોટો પસંદ કરો.")
                            return@launch
                        }
                        translatorService.translateImageUris(
                            uris = st.selectedImageUris,
                            target = st.targetLanguage,
                            keepEnglishTerms = st.keepEnglishTerms,
                            onProgress = { cur, tot, phase ->
                                val safeTot = tot.coerceAtLeast(1)
                                _uiState.value = _uiState.value.copy(
                                    progressCurrent = cur,
                                    progressTotal = safeTot,
                                    progressPhase = phase
                                )
                                taskManager?.updateTask(taskId, phase, cur, safeTot)
                            }
                        )
                    }

                    TranslatorSourceMode.TEXT -> {
                        translatorService.translateRawText(
                            rawText = st.rawTextInput,
                            target = st.targetLanguage,
                            keepEnglishTerms = st.keepEnglishTerms,
                            onProgress = { cur, tot, phase ->
                                val safeTot = tot.coerceAtLeast(1)
                                _uiState.value = _uiState.value.copy(
                                    progressCurrent = cur,
                                    progressTotal = safeTot,
                                    progressPhase = phase
                                )
                                taskManager?.updateTask(taskId, phase, cur, safeTot)
                            }
                        )
                    }
                }

                res.onSuccess { record ->
                    TranslatorLocalStore.upsert(app, record)
                    val refreshed = TranslatorLocalStore.loadAll(app)
                    val doneMsg = "${record.pages.size} પૃષ્ઠ/ભાગનું સચોટ ${st.targetLanguage.nativeName} ભાષાંતર પૂર્ણ!"
                    _uiState.value = _uiState.value.copy(
                        isTranslating = false,
                        activeResult = record,
                        history = refreshed,
                        statusMessage = doneMsg
                    )
                    taskManager?.finishTask(
                        id = taskId,
                        completionTitle = "ભાષાંતર પૂર્ણ",
                        completionMessage = doneMsg
                    )
                }.onFailure { err ->
                    val errMsg = err.localizedMessage ?: "ભાષાંતર નિષ્ફળ ગયું. ફરી પ્રયાસ કરો."
                    _uiState.value = _uiState.value.copy(
                        isTranslating = false,
                        errorMessage = errMsg
                    )
                    taskManager?.finishTask(
                        id = taskId,
                        completionTitle = "ભાષાંતર નિષ્ફળ",
                        completionMessage = errMsg,
                        isError = true
                    )
                }
            } catch (c: CancellationException) {
                taskManager?.finishTask(taskId)
                _uiState.value = _uiState.value.copy(isTranslating = false, statusMessage = "ભાષાંતર રદ કરવામાં આવ્યું.")
                throw c
            } catch (e: Exception) {
                val errMsg = e.localizedMessage ?: "ભાષાંતર દરમિયાન ભૂલ આવી."
                _uiState.value = _uiState.value.copy(isTranslating = false, errorMessage = errMsg)
                taskManager?.finishTask(taskId, "ભાષાંતર નિષ્ફળ", errMsg, isError = true)
            }
        }
    }

    fun cancelTranslation() {
        activeJob?.cancel()
        activeJob = null
        taskManager?.finishTask("doc_translator_active")
        _uiState.value = _uiState.value.copy(isTranslating = false)
    }

    fun openHistoryRecord(record: DocumentTranslationRecord) {
        _uiState.value = _uiState.value.copy(activeResult = record, errorMessage = null)
    }

    fun clearActiveResult() {
        _uiState.value = _uiState.value.copy(activeResult = null)
    }

    fun deleteHistoryRecord(id: String) {
        viewModelScope.launch {
            TranslatorLocalStore.delete(app, id)
            val refreshed = TranslatorLocalStore.loadAll(app)
            val active = _uiState.value.activeResult
            _uiState.value = _uiState.value.copy(
                history = refreshed,
                activeResult = if (active?.id == id) null else active,
                statusMessage = "ભાષાંતર ડિલીટ થયું."
            )
        }
    }

    fun exportActivePdf(targetUri: Uri, bilingual: Boolean) {
        val record = _uiState.value.activeResult ?: return
        val taskId = "doc_translator_pdf_${record.id}"
        appScope.launch {
            _uiState.value = _uiState.value.copy(isExportingPdf = true)
            taskManager?.startTask(
                id = taskId,
                type = AppBackgroundTaskType.PDF_EXPORT,
                title = "ભાષાંતર PDF સેવ",
                detail = if (bilingual) "Bilingual PDF બની રહી છે..." else "Translated PDF બની રહી છે...",
                routeKey = "doc_translator"
            )
            TranslatedPdfExporter.exportTranslatedPdf(app, record, bilingual, targetUri)
                .onSuccess {
                    val msg = if (bilingual) "Bilingual PDF સાચવાઈ ગઈ!" else "Translated PDF સાચવાઈ ગઈ!"
                    _uiState.value = _uiState.value.copy(
                        isExportingPdf = false,
                        statusMessage = msg
                    )
                    taskManager?.finishTask(taskId, "PDF સેવ થઈ", msg)
                }
                .onFailure { err ->
                    val errMsg = err.localizedMessage ?: "PDF સેવ થઈ શકી નહીં."
                    _uiState.value = _uiState.value.copy(
                        isExportingPdf = false,
                        errorMessage = errMsg
                    )
                    taskManager?.finishTask(taskId, "PDF ભૂલ", errMsg, isError = true)
                }
        }
    }

    fun saveGlossaryToFlashcards(record: DocumentTranslationRecord) {
        if (record.glossary.isEmpty()) return
        appScope.launch {
            runCatching {
                val deckTitle = "AI Translator Glossary"
                val existing = repository.getAllDecksSync().find { it.title.equals(deckTitle, ignoreCase = true) }
                val deckId = existing?.id ?: repository.upsertDeck(
                    FlashcardDeckEntity(
                        title = deckTitle,
                        description = "PDF/Photo ભાષાંતરમાંથી બનાવેલ UPSC/GPSC શબ્દાવલી",
                        boxColorHex = "#142640",
                        cardColorHex = "#0F6A62",
                        categoryType = "IMPORTED"
                    )
                )
                val today = DateTimeUtils.currentEpochDay()
                val cards = record.glossary.map { item ->
                    FlashcardEntity(
                        deckId = deckId,
                        frontText = item.term,
                        backText = item.translation,
                        notes = item.contextNote.ifBlank { "સ્રોત: ${record.title}" },
                        cardType = "CONCEPT_BASED",
                        leitnerBox = 1,
                        nextReviewEpochDay = today
                    )
                }
                repository.insertBulkCards(cards)
                cards.size
            }.onSuccess { count ->
                _uiState.value = _uiState.value.copy(
                    statusMessage = "$count શબ્દો 'AI Translator Glossary' ફ્લેશકાર્ડ ડેકમાં ઉમેરાયા!"
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(errorMessage = err.localizedMessage)
            }
        }
    }
}
