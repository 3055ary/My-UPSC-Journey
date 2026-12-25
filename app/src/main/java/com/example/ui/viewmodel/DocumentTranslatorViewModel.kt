package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.UpscApplication
import com.example.data.background.AppBackgroundTaskType
import com.example.data.db.FlashcardDeckEntity
import com.example.data.db.FlashcardEntity
import com.example.data.repository.AppRepository
import com.example.data.translator.DocumentTranslationRecord
import com.example.data.translator.DocumentTranslatorService
import com.example.data.translator.TranslatedPdfExporter
import com.example.data.translator.TranslatedPdfValidator
import com.example.data.translator.TRANSLATED_PDF_GENERATOR_VERSION
import com.example.data.translator.TranslationTargetLanguage
import com.example.data.translator.TranslatorLocalStore
import com.example.data.translator.TranslatorSourceMode
import com.example.ui.components.DateTimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_SELECTED_IMAGES = 30

data class DocumentTranslatorUiState(
    val sourceMode: TranslatorSourceMode = TranslatorSourceMode.PDF,
    val targetLanguage: TranslationTargetLanguage = TranslationTargetLanguage.GU,
    val keepEnglishTerms: Boolean = true,
    val forceVisionOcr: Boolean = false,
    val autoCreatePdf: Boolean = true,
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
        // File read, not a UI update: keep it off the main thread so constructing this
        // ViewModel (which happens on the first frame) never blocks the first paint.
        launchSafe(Dispatchers.IO) {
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

    fun setAutoCreatePdf(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoCreatePdf = enabled)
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
        launchSafe {
            val (name, count) = withContext(Dispatchers.IO) {
                runCatching {
                    val n = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "document.pdf"
                    // Use lightweight PdfRenderer pageCount (zero full-PDF RAM allocation).
                    val pagesFromRenderer = runCatching {
                        app.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                            PdfRenderer(pfd).use { r -> r.pageCount }
                        }
                    }.getOrNull()
                    val pages = pagesFromRenderer?.takeIf { it > 0 } ?: run {
                        val tmp = File.createTempFile("pdf_count_", ".pdf", app.cacheDir)
                        try {
                            app.contentResolver.openInputStream(uri)?.use { inp ->
                                tmp.outputStream().use { out -> inp.copyTo(out) }
                            }
                            com.tom_roush.pdfbox.pdmodel.PDDocument.load(tmp).use { doc -> doc.numberOfPages }
                        } finally {
                            runCatching { tmp.delete() }
                        }
                    }
                    n to pages.coerceAtLeast(1)
                }.getOrDefault("document.pdf" to 1)
            }
            _uiState.value = _uiState.value.copy(
                sourceMode = TranslatorSourceMode.PDF,
                selectedPdfUri = uri,
                selectedPdfName = name,
                selectedPdfPageCount = count,
                endPageText = count.toString(),
                errorMessage = null
            )
        }
    }

    fun clearSelectedPdf() {
        _uiState.value = _uiState.value.copy(selectedPdfUri = null, selectedPdfName = "", selectedPdfPageCount = 1)
    }

    fun addImageUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        launchSafe {
            val remaining = (MAX_SELECTED_IMAGES - _uiState.value.selectedImageUris.size).coerceAtLeast(0)
            if (remaining == 0) {
                _uiState.value = _uiState.value.copy(errorMessage = "એક બેચમાં મહત્તમ $MAX_SELECTED_IMAGES ફોટા પસંદ કરી શકાય છે.")
                return@launchSafe
            }
            val toAdd = uris.take(remaining)
            // Decode ONLY tiny preview thumbnails for UI to prevent OutOfMemory crashes.
            // Full-resolution bitmaps are loaded & recycled one at a time inside DocumentTranslatorService.
            val thumbs = withContext(Dispatchers.IO) {
                toAdd.mapNotNull { decodeThumbnail(it, maxDim = 280) }
            }
            if (thumbs.isEmpty()) {
                _uiState.value = _uiState.value.copy(errorMessage = "પસંદ કરેલા ફોટા લોડ થઈ શક્યા નહીં.")
                return@launchSafe
            }
            val mergedUris = (_uiState.value.selectedImageUris + toAdd.take(thumbs.size)).take(MAX_SELECTED_IMAGES)
            val mergedBmps = (_uiState.value.selectedImageBitmaps + thumbs).take(MAX_SELECTED_IMAGES)
            _uiState.value = _uiState.value.copy(
                sourceMode = TranslatorSourceMode.IMAGE,
                selectedImageUris = mergedUris,
                selectedImageBitmaps = mergedBmps,
                errorMessage = null
            )
        }
    }

    private fun decodeThumbnail(uri: Uri, maxDim: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.getOrNull()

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
                errorMessage = null,
                statusMessage = null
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

            // Persist every completed page immediately so no progress is lost on Stop/crash.
            val persistCheckpoint: suspend (DocumentTranslationRecord) -> Unit = { partial ->
                TranslatorLocalStore.upsert(app, partial)
                val refreshed = TranslatorLocalStore.loadAll(app)
                _uiState.value = _uiState.value.copy(history = refreshed)
            }
            val liveStatusUpdate: (String) -> Unit = { subPhase ->
                val cur = _uiState.value
                _uiState.value = cur.copy(progressPhase = subPhase)
                taskManager?.updateTask(taskId, subPhase, cur.progressCurrent, cur.progressTotal.coerceAtLeast(1))
            }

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
                            },
                            onLiveStatus = liveStatusUpdate,
                            onPartialRecord = persistCheckpoint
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
                            },
                            onLiveStatus = liveStatusUpdate,
                            onPartialRecord = persistCheckpoint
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
                            },
                            onLiveStatus = liveStatusUpdate,
                            onPartialRecord = persistCheckpoint
                        )
                    }
                }

                res.onSuccess { rawRecord ->
                    var finalRecord = rawRecord
                    var pdfNote = ""
                    if (st.autoCreatePdf) {
                        _uiState.value = _uiState.value.copy(progressPhase = "ભાષાંતર PDF અને તેની ચકાસણી થઈ રહી છે...")
                        taskManager?.updateTask(taskId, "ભાષાંતર PDF અને તેની ચકાસણી થઈ રહી છે...", st.progressTotal.coerceAtLeast(1), st.progressTotal.coerceAtLeast(1))
                        val pdfRes = withContext(Dispatchers.IO) {
                            TranslatedPdfExporter.exportTranslatedPdfToFile(
                                context = app,
                                record = rawRecord,
                                includeBilingual = false,
                                validateOutput = false
                            ).map { file ->
                                val report = TranslatedPdfValidator.validateGeneratedPdf(
                                    context = app,
                                    file = file,
                                    record = rawRecord,
                                    requireVisualValidation = true
                                )
                                if (!report.isValid) {
                                    runCatching { file.delete() }
                                    error("PDF ચકાસણી નિષ્ફળ: ${report.summary()}")
                                }
                                file to report
                            }
                        }
                        pdfRes.onSuccess { (file, report) ->
                            finalRecord = rawRecord.copy(
                                savedPdfPath = file.absolutePath,
                                pdfGeneratorVersion = TRANSLATED_PDF_GENERATOR_VERSION,
                                validationWarnings = rawRecord.validationWarnings + report.warnings + report.fontWarnings
                            )
                            pdfNote = if (report.hasWarnings) {
                                " • PDF તૈયાર છે; દૃશ્ય/font નોંધ જુઓ!"
                            } else {
                                " • PDF તૈયાર અને ચકાસાયેલ!"
                            }
                        }.onFailure { err ->
                            val message = err.localizedMessage ?: "PDF બનાવી અથવા ચકાસી શકાઈ નથી."
                            _uiState.value = _uiState.value.copy(isTranslating = false, errorMessage = message)
                            taskManager?.finishTask(
                                id = taskId,
                                completionTitle = "PDF ચકાસણી નિષ્ફળ",
                                completionMessage = message,
                                isError = true
                            )
                            return@launch
                        }
                    }

                    TranslatorLocalStore.upsert(app, finalRecord)
                    val refreshed = TranslatorLocalStore.loadAll(app)
                    val okPages = (finalRecord.pages.size - finalRecord.failedPages.size).coerceAtLeast(0)
                    val doneMsg = if (finalRecord.failedPages.isEmpty()) {
                        "${finalRecord.pages.size} પૃષ્ઠ/ભાગનું સચોટ ${st.targetLanguage.nativeName} ભાષાંતર પૂર્ણ!$pdfNote"
                    } else {
                        "$okPages/${finalRecord.pages.size} પૃષ્ઠ ભાષાંતર થયા (બાકી: ${finalRecord.failedPages.joinToString(",")})$pdfNote"
                    }
                    _uiState.value = _uiState.value.copy(
                        isTranslating = false,
                        activeResult = finalRecord,
                        history = refreshed,
                        statusMessage = doneMsg
                    )
                    taskManager?.finishTask(
                        id = taskId,
                        completionTitle = if (finalRecord.failedPages.isEmpty()) "ભાષાંતર પૂર્ણ" else "ભાષાંતર આંશિક પૂર્ણ",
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
                val refreshed = TranslatorLocalStore.loadAll(app)
                _uiState.value = _uiState.value.copy(
                    isTranslating = false,
                    history = refreshed,
                    statusMessage = "ભાષાંતર રદ થયું. પૂર્ણ થયેલા પૃષ્ઠો History માં સાચવેલા છે."
                )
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
        launchSafe {
            val target = _uiState.value.history.find { it.id == id }
            if (target != null && target.savedPdfPath.isNotBlank()) {
                runCatching { File(target.savedPdfPath).delete() }
            }
            runCatching { File(app.filesDir, "translated_pdfs/${id}_bilingual.pdf").delete() }
            runCatching { File(app.filesDir, "translated_pdfs/${id}_translated.pdf").delete() }
            runCatching { File(app.filesDir, "translated_assets/$id").deleteRecursively() }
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

    fun openOrSharePdf(record: DocumentTranslationRecord, bilingual: Boolean, share: Boolean) {
        appScope.launch {
            _uiState.value = _uiState.value.copy(isExportingPdf = true, errorMessage = null)
            val fileRes = withContext(Dispatchers.IO) {
                val existing = if (!bilingual && record.pdfGeneratorVersion >= TRANSLATED_PDF_GENERATOR_VERSION && record.savedPdfPath.isNotBlank()) {
                    File(record.savedPdfPath).takeIf { it.exists() && it.length() > 0L }
                } else null
                if (existing != null) {
                    Result.success(existing)
                } else {
                    TranslatedPdfExporter.exportTranslatedPdfToFile(
                        context = app,
                        record = record,
                        includeBilingual = bilingual,
                        validateOutput = false
                    ).map { created ->
                        val report = TranslatedPdfValidator.validateGeneratedPdf(
                            context = app,
                            file = created,
                            record = record,
                            requireVisualValidation = true
                        )
                        if (!report.isValid) {
                            runCatching { created.delete() }
                            error("PDF ચકાસણી નિષ્ફળ: ${report.summary()}")
                        }
                        if (!bilingual) {
                            val updated = record.copy(
                                savedPdfPath = created.absolutePath,
                                pdfGeneratorVersion = TRANSLATED_PDF_GENERATOR_VERSION,
                                validationWarnings = record.validationWarnings + report.warnings + report.fontWarnings
                            )
                            TranslatorLocalStore.upsert(app, updated)
                        }
                        created
                    }
                }
            }
            fileRes.onSuccess { pdfFile ->
                val refreshed = TranslatorLocalStore.loadAll(app)
                val persistedRecord = refreshed.find { it.id == record.id } ?: record
                val updatedActive = if (_uiState.value.activeResult?.id == record.id && !bilingual) {
                    persistedRecord.copy(
                        savedPdfPath = pdfFile.absolutePath,
                        pdfGeneratorVersion = TRANSLATED_PDF_GENERATOR_VERSION
                    )
                } else {
                    _uiState.value.activeResult
                }
                _uiState.value = _uiState.value.copy(
                    isExportingPdf = false,
                    history = refreshed,
                    activeResult = updatedActive,
                    statusMessage = if (share) "PDF શેર કરવા માટે તૈયાર!" else "PDF ખોલી રહ્યા છીએ..."
                )
                val launchRes = if (share) {
                    TranslatedPdfExporter.sharePdfFile(app, pdfFile, record.title)
                } else {
                    TranslatedPdfExporter.openPdfFile(app, pdfFile)
                }
                launchRes.onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        errorMessage = err.localizedMessage ?: "PDF ખોલવા માટે કોઈ PDF Viewer એપ મળી નથી."
                    )
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isExportingPdf = false,
                    errorMessage = err.localizedMessage ?: "PDF બનાવી શકાઈ નહીં."
                )
            }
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
            val res = withContext(Dispatchers.IO) {
                val temp = File.createTempFile("translated_export_", ".pdf", app.cacheDir)
                try {
                    TranslatedPdfExporter.exportTranslatedPdfToFile(
                        context = app,
                        record = record,
                        includeBilingual = bilingual,
                        targetFile = temp,
                        validateOutput = false
                    ).map { file ->
                        val report = TranslatedPdfValidator.validateGeneratedPdf(
                            context = app,
                            file = file,
                            record = record,
                            requireVisualValidation = true
                        )
                        if (!report.isValid) error("PDF ચકાસણી નિષ્ફળ: ${report.summary()}")
                        val output = app.contentResolver.openOutputStream(targetUri)
                            ?: error("PDF ફાઇલ લખવા માટે આઉટપુટ સ્ટ્રીમ ખોલી શકાઈ નહીં.")
                        output.use { out -> file.inputStream().use { input -> input.copyTo(out) } }
                        report
                    }
                } finally {
                    runCatching { temp.delete() }
                }
            }
            res.onSuccess { report ->
                val baseMsg = if (bilingual) "Bilingual PDF સાચવાઈ અને ચકાસાઈ ગઈ!" else "Translated PDF સાચવાઈ અને ચકાસાઈ ગઈ!"
                val msg = baseMsg + if (report.hasWarnings) " (દૃશ્ય/font નોંધ જુઓ)" else ""
                _uiState.value = _uiState.value.copy(
                    isExportingPdf = false,
                    statusMessage = msg
                )
                taskManager?.finishTask(taskId, "PDF સેવ થઈ", msg)
            }.onFailure { err ->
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
