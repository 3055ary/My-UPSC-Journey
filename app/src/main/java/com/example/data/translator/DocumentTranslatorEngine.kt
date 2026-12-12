package com.example.data.translator

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.db.TerminologyEntryEntity
import com.example.data.db.TranslatedPageEntity
import com.example.data.importengine.UnifiedImportEngine
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class DocumentTranslatorEngine(
    private val context: Context,
    private val geminiService: GeminiTranslatorService = GeminiTranslatorService()
) {
    private val jsonCodec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private class ColumnAwareStripper : PDFTextStripper() {
        private val items = mutableListOf<Triple<Float, Float, String>>()

        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
            if (textPositions == null) return
            for (tp in textPositions) {
                items.add(Triple(tp.xDirAdj, tp.yDirAdj, tp.unicode))
            }
        }

        fun extractOrdered(pageWidth: Float): String {
            if (items.isEmpty()) return ""
            val mid = pageWidth * 0.49f
            val leftItems = items.filter { it.first < mid }
            val rightItems = items.filter { it.first >= mid }
            val isTwoColumn = leftItems.size > 40 && rightItems.size > 40
            val columns = if (isTwoColumn) listOf(leftItems, rightItems) else listOf(items)
            val sb = StringBuilder()
            for (col in columns) {
                val lines = col.groupBy { (it.second / 4f).toInt() }.toSortedMap()
                for ((_, chars) in lines) {
                    val line = chars.sortedBy { it.first }.joinToString("") { it.third }.trim()
                    if (line.isNotBlank()) sb.appendLine(line)
                }
            }
            return sb.toString().trim()
        }
    }

    companion object {
        private const val ORIGINALS_SUBDIR = "translated_docs/originals"
        private const val TRANSLATED_SUBDIR = "translated_docs/outputs"
        private const val TMP_CACHE_SUBDIR = "translator_tmp"

        fun originalsDir(context: Context): File =
            File(context.filesDir, ORIGINALS_SUBDIR).apply { if (!exists()) mkdirs() }

        fun outputsDir(context: Context): File =
            File(context.filesDir, TRANSLATED_SUBDIR).apply { if (!exists()) mkdirs() }

        fun tempProcessingDir(context: Context): File =
            File(context.cacheDir, TMP_CACHE_SUBDIR).apply { if (!exists()) mkdirs() }

        fun cleanupTemporaryProcessingFiles(context: Context) {
            runCatching {
                val dir = File(context.cacheDir, TMP_CACHE_SUBDIR)
                if (dir.exists()) dir.deleteRecursively()
            }
        }

        fun parsePageRange(rangeSpec: String, totalPages: Int): List<Int> {
            val safeTotal = totalPages.coerceAtLeast(1)
            val clean = rangeSpec.trim()
            if (clean.isBlank() || clean.equals("All", ignoreCase = true) || clean == "*") {
                return (1..safeTotal).toList()
            }
            val result = sortedSetOf<Int>()
            clean.split(",").forEach { part ->
                val token = part.trim()
                if ("-" in token) {
                    val bounds = token.split("-")
                    val s = bounds.getOrNull(0)?.trim()?.toIntOrNull()
                    val e = bounds.getOrNull(1)?.trim()?.toIntOrNull()
                    if (s != null && e != null) {
                        for (p in minOf(s, e)..maxOf(s, e)) {
                            if (p in 1..safeTotal) result.add(p)
                        }
                    }
                } else {
                    token.toIntOrNull()?.let { p ->
                        if (p in 1..safeTotal) result.add(p)
                    }
                }
            }
            return if (result.isEmpty()) (1..safeTotal).toList() else result.toList()
        }
    }

    suspend fun inspectAndStageSources(uris: List<Uri>): List<TranslatorSourceDescriptor> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            val name = resolveDisplayName(uri)
            val sizeBytes = resolveFileSize(uri)
            val isPdf = isPdfUri(uri, name)
            val isTxt = !isPdf && com.example.data.importengine.MediaStorageAndBitmapUtils.isTextUri(context, uri, name)
            when {
                isPdf -> {
                    val localPdf = copyUriToOriginalsFile(uri, name, "pdf")
                    val pages = if (localPdf != null) countPdfPages(localPdf) else 1
                    val firstPageSample = if (localPdf != null) extractSelectableTextFromPdfFile(localPdf, 1).orEmpty() else ""
                    val langHint = if (firstPageSample.length >= 25) UnifiedImportEngine.detectScriptLanguage(firstPageSample) else "AUTO"
                    TranslatorSourceDescriptor(
                        id = UUID.randomUUID().toString().take(8),
                        uriString = uri.toString(),
                        fileName = name,
                        fileType = "PDF",
                        totalPages = pages,
                        fileSizeBytes = localPdf?.length() ?: sizeBytes,
                        detectedLanguageHint = langHint,
                        localOriginalPath = localPdf?.absolutePath.orEmpty()
                    )
                }
                isTxt -> {
                    val localTxt = copyUriToOriginalsFile(uri, name, "txt") ?: return@mapNotNull null
                    val rawText = runCatching { localTxt.readText(Charsets.UTF_8) }.getOrDefault("")
                    val chunks = com.example.data.importengine.MediaStorageAndBitmapUtils.splitTextIntoLogicalPages(rawText)
                    val langHint = if (rawText.length >= 15) UnifiedImportEngine.detectScriptLanguage(rawText) else "AUTO"
                    TranslatorSourceDescriptor(
                        id = UUID.randomUUID().toString().take(8),
                        uriString = uri.toString(),
                        fileName = name,
                        fileType = "TXT",
                        totalPages = chunks.size.coerceAtLeast(1),
                        fileSizeBytes = localTxt.length().takeIf { it > 0L } ?: sizeBytes,
                        detectedLanguageHint = langHint,
                        localOriginalPath = localTxt.absolutePath
                    )
                }
                else -> {
                    val localImg = copyScaledImageToOriginalsFile(uri, name) ?: return@mapNotNull null
                    TranslatorSourceDescriptor(
                        id = UUID.randomUUID().toString().take(8),
                        uriString = uri.toString(),
                        fileName = name,
                        fileType = "IMAGE",
                        totalPages = 1,
                        fileSizeBytes = localImg.length().takeIf { it > 0L } ?: sizeBytes,
                        detectedLanguageHint = "AUTO",
                        localOriginalPath = localImg.absolutePath
                    )
                }
            }
        }
    }

    suspend fun stageCameraCaptureFile(file: File): TranslatorSourceDescriptor? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val dest = File(originalsDir(context), "cam_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}.jpg")
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 2048, 2048)
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext null
        FileOutputStream(dest).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos) }
        bmp.recycle()
        TranslatorSourceDescriptor(
            id = UUID.randomUUID().toString().take(8),
            uriString = Uri.fromFile(dest).toString(),
            fileName = dest.name,
            fileType = "IMAGE",
            totalPages = 1,
            fileSizeBytes = dest.length(),
            detectedLanguageHint = "AUTO",
            localOriginalPath = dest.absolutePath
        )
    }

    suspend fun translateSinglePage(
        documentId: Long,
        source: TranslatorSourceDescriptor,
        pageNumber: Int,
        mode: TranslatorExtractionMode,
        inputLang: TranslatorInputLang,
        outputLang: TranslatorOutputLang,
        subjectCategory: String,
        dictionary: List<TerminologyEntryEntity>,
        keepEnglishParentheses: Boolean
    ): TranslatedPageEntity = withContext(Dispatchers.IO) {
        com.example.data.ai.AiConnectivityAndErrorUtils.ensureOnlineOrThrow(context)

        val originalFile = source.localOriginalPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
        val pagePreviewImagePath: String
        var selectablePdfText = ""
        var txtChunkText = ""

        when (source.fileType) {
            "PDF" -> {
                pagePreviewImagePath = if (originalFile != null) {
                    renderPdfPageToOriginalsImage(originalFile, pageNumber - 1, source.fileName)
                } else {
                    ""
                }
                selectablePdfText = if (originalFile != null) {
                    extractSelectableTextFromPdfFile(originalFile, pageNumber).orEmpty()
                } else {
                    ""
                }
            }
            "TXT" -> {
                pagePreviewImagePath = ""
                val fullTxt = if (originalFile != null) runCatching { originalFile.readText(Charsets.UTF_8) }.getOrDefault("") else ""
                val chunks = com.example.data.importengine.MediaStorageAndBitmapUtils.splitTextIntoLogicalPages(fullTxt)
                txtChunkText = chunks.getOrElse(pageNumber - 1) { fullTxt }
            }
            else -> {
                pagePreviewImagePath = source.localOriginalPath
            }
        }

        // Write a bounded temporary copy inside cacheDir/translator_tmp/ when doing AI work, then delete it
        val tmpAiFile = createTempAiWorkingBitmapFile(pagePreviewImagePath, pageNumber)

        try {
            var methodUsed = "AUTO"
            val output: GeminiPageTranslationOutput = if (source.fileType == "TXT") {
                methodUsed = "TEXT_EXTRACT"
                if (txtChunkText.isBlank()) {
                    throw IllegalStateException("પૃષ્ઠ $pageNumber પર ટેક્સ્ટ ફાઇલ ખાલી છે.")
                }
                geminiService.translateStructuredText(
                    sourceText = txtChunkText,
                    pageNumber = pageNumber,
                    sourceName = source.fileName,
                    inputLang = inputLang,
                    outputLang = outputLang,
                    subjectCategory = subjectCategory,
                    dictionary = dictionary,
                    keepEnglishParentheses = keepEnglishParentheses
                )
            } else when (mode) {
                TranslatorExtractionMode.WITHOUT_OCR -> {
                    methodUsed = "DIRECT_VISION"
                    val bmp = loadBoundedBitmap(tmpAiFile?.absolutePath ?: pagePreviewImagePath, 1600)
                        ?: throw IllegalStateException("પેજ ઇમેજ લોડ કરી શકાઈ નહીં (પૃષ્ઠ $pageNumber)")
                    try {
                        geminiService.translatePageFromBitmap(
                            bitmap = bmp,
                            pageNumber = pageNumber,
                            sourceName = source.fileName,
                            inputLang = inputLang,
                            outputLang = outputLang,
                            subjectCategory = subjectCategory,
                            dictionary = dictionary,
                            keepEnglishParentheses = keepEnglishParentheses
                        )
                    } finally {
                        bmp.recycle()
                    }
                }

                TranslatorExtractionMode.OCR -> {
                    methodUsed = "OCR"
                    val ocrText = runMlKitOcr(pagePreviewImagePath)
                    if (ocrText.isBlank()) {
                        GeminiPageTranslationOutput(
                            detectedLanguage = inputLang.code,
                            fullOriginalText = "[અસ્પષ્ટ]",
                            fullTranslatedText = "[અસ્પષ્ટ] પૃષ્ઠ $pageNumber પર OCR દ્વારા સ્પષ્ટ લખાણ ઓળખી શકાયું નથી. કૃપા કરીને Direct AI Vision (OCR વગર) અજમાવો.",
                            blocks = listOf(
                                TranslatedPageBlock(
                                    blockType = "PARAGRAPH",
                                    originalText = "[અસ્પષ્ટ]",
                                    translatedText = "[અસ્પષ્ટ] OCR દ્વારા લખાણ મળ્યું નથી.",
                                    isUnclear = true
                                )
                            ),
                            visualLabels = emptyList(),
                            unclearSegments = listOf("OCR empty output on page $pageNumber"),
                            hasVisualElements = false
                        )
                    } else {
                        geminiService.translateStructuredText(
                            sourceText = ocrText,
                            pageNumber = pageNumber,
                            sourceName = source.fileName,
                            inputLang = inputLang,
                            outputLang = outputLang,
                            subjectCategory = subjectCategory,
                            dictionary = dictionary,
                            keepEnglishParentheses = keepEnglishParentheses
                        )
                    }
                }

                TranslatorExtractionMode.AUTO -> {
                    val hasCleanPdfText = source.fileType == "PDF" &&
                        selectablePdfText.length >= 60 &&
                        !UnifiedImportEngine.looksGarbledDevanagari(selectablePdfText)

                    if (hasCleanPdfText) {
                        methodUsed = "TEXT_EXTRACT"
                        geminiService.translateStructuredText(
                            sourceText = selectablePdfText,
                            pageNumber = pageNumber,
                            sourceName = source.fileName,
                            inputLang = inputLang,
                            outputLang = outputLang,
                            subjectCategory = subjectCategory,
                            dictionary = dictionary,
                            keepEnglishParentheses = keepEnglishParentheses
                        )
                    } else {
                        methodUsed = "DIRECT_VISION"
                        val bmp = loadBoundedBitmap(tmpAiFile?.absolutePath ?: pagePreviewImagePath, 1600)
                        if (bmp != null) {
                            try {
                                geminiService.translatePageFromBitmap(
                                    bitmap = bmp,
                                    pageNumber = pageNumber,
                                    sourceName = source.fileName,
                                    inputLang = inputLang,
                                    outputLang = outputLang,
                                    subjectCategory = subjectCategory,
                                    dictionary = dictionary,
                                    keepEnglishParentheses = keepEnglishParentheses
                                )
                            } finally {
                                bmp.recycle()
                            }
                        } else {
                            methodUsed = "OCR"
                            val ocrText = runMlKitOcr(pagePreviewImagePath)
                            geminiService.translateStructuredText(
                                sourceText = ocrText.ifBlank { "[અસ્પષ્ટ]" },
                                pageNumber = pageNumber,
                                sourceName = source.fileName,
                                inputLang = inputLang,
                                outputLang = outputLang,
                                subjectCategory = subjectCategory,
                                dictionary = dictionary,
                                keepEnglishParentheses = keepEnglishParentheses
                            )
                        }
                    }
                }
            }

            val formattedTranslated = TranslatorVerificationEngine.applyDictionaryFormatting(
                originalText = output.fullOriginalText,
                translatedText = output.fullTranslatedText,
                dictionary = dictionary.filter {
                    it.subjectCategory.equals(subjectCategory, ignoreCase = true) || it.subjectCategory == "General"
                }
            )

            val verification = TranslatorVerificationEngine.verifyPage(
                originalText = output.fullOriginalText,
                translatedText = formattedTranslated,
                blocks = output.blocks,
                unclearSegments = output.unclearSegments,
                dictionary = dictionary,
                subjectCategory = subjectCategory,
                layoutAdjusted = false
            )

            TranslatedPageEntity(
                documentId = documentId,
                pageNumber = pageNumber,
                originalImagePath = pagePreviewImagePath,
                originalText = output.fullOriginalText,
                translatedText = formattedTranslated,
                detectedLanguage = output.detectedLanguage,
                extractionMethodUsed = methodUsed,
                layoutAdjusted = false,
                hasVisualElements = output.hasVisualElements,
                visualLabelsJson = jsonCodec.encodeToString(output.visualLabels),
                blocksJson = jsonCodec.encodeToString(output.blocks),
                unclearSegmentsJson = jsonCodec.encodeToString(output.unclearSegments),
                qualityStatus = verification.status.name,
                verificationNotes = verification.notesSummary
            )
        } finally {
            tmpAiFile?.delete()
        }
    }

    suspend fun retranslateSingleBlock(
        originalBlockText: String,
        surroundingContext: String,
        outputLang: TranslatorOutputLang,
        subjectCategory: String,
        dictionary: List<TerminologyEntryEntity>,
        keepEnglishParentheses: Boolean
    ): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        com.example.data.ai.AiConnectivityAndErrorUtils.ensureOnlineOrThrow(context)
        geminiService.retranslateSingleBlock(
            originalBlockText = originalBlockText,
            surroundingContext = surroundingContext,
            outputLang = outputLang,
            subjectCategory = subjectCategory,
            dictionary = dictionary,
            keepEnglishParentheses = keepEnglishParentheses
        )
    }

    private fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "file") return File(uri.path.orEmpty()).name
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "doc_${System.currentTimeMillis()}"
    }

    private fun resolveFileSize(uri: Uri): Long {
        if (uri.scheme == "file") return File(uri.path.orEmpty()).length()
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst() && idx >= 0) return cursor.getLong(idx)
            }
        }
        return 0L
    }

    private fun isPdfUri(uri: Uri, displayName: String): Boolean {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return mime.contains("pdf", ignoreCase = true) || displayName.lowercase().endsWith(".pdf")
    }

    private fun copyUriToOriginalsFile(uri: Uri, name: String, ext: String): File? {
        return runCatching {
            val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(36)
            val dest = File(originalsDir(context), "${System.currentTimeMillis()}_${safe.ifBlank { "doc.$ext" }}")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            dest
        }.getOrNull()
    }

    private fun copyScaledImageToOriginalsFile(uri: Uri, name: String): File? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 2048, 2048)
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return null
            val safe = name.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(28)
            val dest = File(originalsDir(context), "${System.currentTimeMillis()}_${safe.ifBlank { "img" }}.jpg")
            FileOutputStream(dest).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos) }
            bmp.recycle()
            dest
        }.getOrNull()
    }

    private fun countPdfPages(pdfFile: File): Int {
        runCatching {
            android.os.ParcelFileDescriptor.open(pdfFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { return it.pageCount }
            }
        }
        return runCatching {
            PDDocument.load(pdfFile).use { it.numberOfPages }
        }.getOrNull() ?: 1
    }

    private fun extractSelectableTextFromPdfFile(pdfFile: File, pageNum: Int): String? = runCatching {
        PDDocument.load(pdfFile).use { doc ->
            if (pageNum < 1 || pageNum > doc.numberOfPages) return@use ""
            val width = doc.getPage(pageNum - 1).mediaBox?.width ?: 612f
            val stripper = ColumnAwareStripper().apply {
                startPage = pageNum
                endPage = pageNum
                sortByPosition = true
            }
            stripper.getText(doc)
            stripper.extractOrdered(width)
        }
    }.getOrNull()

    private fun renderPdfPageToOriginalsImage(pdfFile: File, pageIndex: Int, nameTag: String): String {
        return runCatching {
            android.os.ParcelFileDescriptor.open(pdfFile, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@use ""
                    val page = renderer.openPage(pageIndex)
                    val targetW = (page.width * 2).coerceIn(900, 1800)
                    val ratio = targetW.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    val targetH = (page.height * ratio).toInt().coerceAtLeast(100)
                    val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()

                    val safeTag = nameTag.replace(Regex("[^A-Za-z0-9]"), "_").take(20)
                    val outFile = File(originalsDir(context), "${safeTag}_p${pageIndex + 1}_${UUID.randomUUID().toString().take(5)}.jpg")
                    FileOutputStream(outFile).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                    }
                    bitmap.recycle()
                    outFile.absolutePath
                }
            }
        }.getOrNull().orEmpty()
    }

    private fun createTempAiWorkingBitmapFile(sourceImagePath: String, pageNumber: Int): File? {
        if (sourceImagePath.isBlank()) return null
        val bmp = loadBoundedBitmap(sourceImagePath, 1600) ?: return null
        val tmpFile = File(tempProcessingDir(context), "ai_tmp_p${pageNumber}_${UUID.randomUUID().toString().take(6)}.jpg")
        FileOutputStream(tmpFile).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos) }
        bmp.recycle()
        return tmpFile
    }

    private fun loadBoundedBitmap(path: String, maxDim: Int): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, maxDim, maxDim)
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    suspend fun runMlKitOcr(localPath: String): String = withContext(Dispatchers.IO) {
        val bmp = loadBoundedBitmap(localPath, 1900) ?: return@withContext ""
        val recognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        try {
            val fullText = recognizeBitmap(recognizer, bmp)
            if (bmp.width > 900) {
                val left = Bitmap.createBitmap(bmp, 0, 0, bmp.width / 2, bmp.height)
                val right = Bitmap.createBitmap(bmp, bmp.width / 2, 0, bmp.width - (bmp.width / 2), bmp.height)
                val lText = recognizeBitmap(recognizer, left)
                val rText = recognizeBitmap(recognizer, right)
                left.recycle()
                right.recycle()
                if (lText.length > 50 && rText.length > 50) "$lText\n\n$rText" else fullText
            } else fullText
        } catch (c: CancellationException) {
            throw c
        } finally {
            bmp.recycle()
            recognizer.close()
        }
    }

    private suspend fun recognizeBitmap(
        recognizer: com.google.mlkit.vision.text.TextRecognizer,
        bitmap: Bitmap
    ): String = suspendCancellableCoroutine { cont ->
        val img = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(img)
            .addOnSuccessListener { res -> if (cont.isActive) cont.resume(res.text) }
            .addOnFailureListener { err -> if (cont.isActive) cont.resumeWithException(err) }
    }
}
