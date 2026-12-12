package com.example.data.importengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.data.ai.AiConnectivityAndErrorUtils
import com.example.data.ai.GeminiGeneratorService
import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.translator.DocumentTranslatorEngine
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
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GeneratorTaskUnit(
    val unitIndex: Int,
    val sourceName: String,
    val pageNumber: Int,
    val sourceType: String, // TEXT, TXT, PDF, IMAGE
    val localPath: String = "",
    val textChunk: String = ""
)

data class GeneratorUnitOutput(
    val drafts: List<GeneratedItemDraft>,
    val extractedSourceContext: String
)

class AiGeneratorEngine(
    private val context: Context,
    private val geminiService: GeminiGeneratorService = GeminiGeneratorService()
) {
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
        private const val SOURCES_SUBDIR = "generator_sources"
        private const val TMP_SUBDIR = "generator_tmp"

        fun sourcesDir(context: Context): File =
            File(context.filesDir, SOURCES_SUBDIR).apply { if (!exists()) mkdirs() }

        fun tempDir(context: Context): File =
            File(context.cacheDir, TMP_SUBDIR).apply { if (!exists()) mkdirs() }

        fun cleanupTempFiles(context: Context) {
            runCatching {
                val dir = File(context.cacheDir, TMP_SUBDIR)
                if (dir.exists()) dir.deleteRecursively()
            }
        }
    }

    suspend fun inspectAndStageSources(uris: List<Uri>): List<GeneratorSourceDescriptor> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            val name = MediaStorageAndBitmapUtils.resolveDisplayName(context, uri)
            val sizeBytes = resolveFileSize(uri)
            val isPdf = MediaStorageAndBitmapUtils.isPdfUri(context, uri, name)
            val isTxt = !isPdf && MediaStorageAndBitmapUtils.isTextUri(context, uri, name)

            when {
                isPdf -> {
                    val localPdf = copyUriToSourcesFile(uri, name, "pdf") ?: return@mapNotNull null
                    val pages = countPdfPages(localPdf)
                    val sample = extractSelectableTextFromPdfFile(localPdf, 1).orEmpty()
                    val langHint = if (sample.length >= 20) UnifiedImportEngine.detectScriptLanguage(sample) else "AUTO"
                    GeneratorSourceDescriptor(
                        id = UUID.randomUUID().toString().take(8),
                        uriString = uri.toString(),
                        fileName = name,
                        fileType = "PDF",
                        totalPages = pages,
                        fileSizeBytes = localPdf.length().takeIf { it > 0L } ?: sizeBytes,
                        detectedLanguageHint = langHint,
                        localPath = localPdf.absolutePath
                    )
                }
                isTxt -> {
                    val localTxt = copyUriToSourcesFile(uri, name, "txt") ?: return@mapNotNull null
                    val rawText = runCatching { localTxt.readText(Charsets.UTF_8) }.getOrDefault("")
                    val chunks = MediaStorageAndBitmapUtils.splitTextIntoLogicalPages(rawText, 3000)
                    val langHint = if (rawText.length >= 15) UnifiedImportEngine.detectScriptLanguage(rawText) else "AUTO"
                    GeneratorSourceDescriptor(
                        id = UUID.randomUUID().toString().take(8),
                        uriString = uri.toString(),
                        fileName = name,
                        fileType = "TXT",
                        totalPages = chunks.size.coerceAtLeast(1),
                        fileSizeBytes = localTxt.length().takeIf { it > 0L } ?: sizeBytes,
                        detectedLanguageHint = langHint,
                        localPath = localTxt.absolutePath
                    )
                }
                else -> {
                    val localImg = copyScaledImageToSourcesFile(uri, name) ?: return@mapNotNull null
                    GeneratorSourceDescriptor(
                        id = UUID.randomUUID().toString().take(8),
                        uriString = uri.toString(),
                        fileName = name,
                        fileType = "IMAGE",
                        totalPages = 1,
                        fileSizeBytes = localImg.length().takeIf { it > 0L } ?: sizeBytes,
                        detectedLanguageHint = "AUTO",
                        localPath = localImg.absolutePath
                    )
                }
            }
        }
    }

    suspend fun stageCameraCaptureFile(file: File): GeneratorSourceDescriptor? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        val dest = File(sourcesDir(context), "cam_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(5)}.jpg")
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 2048, 2048)
        val bmp = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return@withContext null
        FileOutputStream(dest).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos) }
        bmp.recycle()
        GeneratorSourceDescriptor(
            id = UUID.randomUUID().toString().take(8),
            uriString = Uri.fromFile(dest).toString(),
            fileName = dest.name,
            fileType = "IMAGE",
            totalPages = 1,
            fileSizeBytes = dest.length(),
            detectedLanguageHint = "AUTO",
            localPath = dest.absolutePath
        )
    }

    fun buildTaskUnits(
        directText: String,
        stagedSources: List<GeneratorSourceDescriptor>,
        pageRangeSpec: String
    ): List<GeneratorTaskUnit> {
        val units = mutableListOf<GeneratorTaskUnit>()
        var idx = 1
        val cleanedDirect = directText.trim()
        if (cleanedDirect.isNotBlank()) {
            val chunks = MediaStorageAndBitmapUtils.splitTextIntoLogicalPages(cleanedDirect, 3200)
            chunks.forEachIndexed { chunkIdx, chunk ->
                units.add(
                    GeneratorTaskUnit(
                        unitIndex = idx++,
                        sourceName = "Direct Text",
                        pageNumber = chunkIdx + 1,
                        sourceType = "TEXT",
                        textChunk = chunk
                    )
                )
            }
        }

        if (stagedSources.size == 1 && (stagedSources.first().fileType == "PDF" || stagedSources.first().fileType == "TXT")) {
            val src = stagedSources.first()
            val pages = DocumentTranslatorEngine.parsePageRange(pageRangeSpec, src.totalPages)
            pages.forEach { p ->
                val chunk = if (src.fileType == "TXT") {
                    val full = runCatching { File(src.localPath).readText(Charsets.UTF_8) }.getOrDefault("")
                    MediaStorageAndBitmapUtils.splitTextIntoLogicalPages(full, 3000).getOrElse(p - 1) { full }
                } else ""
                units.add(
                    GeneratorTaskUnit(
                        unitIndex = idx++,
                        sourceName = src.fileName,
                        pageNumber = p,
                        sourceType = src.fileType,
                        localPath = src.localPath,
                        textChunk = chunk
                    )
                )
            }
        } else {
            stagedSources.forEach { src ->
                val txtChunks = if (src.fileType == "TXT") {
                    val full = runCatching { File(src.localPath).readText(Charsets.UTF_8) }.getOrDefault("")
                    MediaStorageAndBitmapUtils.splitTextIntoLogicalPages(full, 3000)
                } else emptyList()

                for (p in 1..src.totalPages.coerceAtLeast(1)) {
                    units.add(
                        GeneratorTaskUnit(
                            unitIndex = idx++,
                            sourceName = src.fileName,
                            pageNumber = p,
                            sourceType = src.fileType,
                            localPath = src.localPath,
                            textChunk = if (src.fileType == "TXT") txtChunks.getOrElse(p - 1) { "" } else ""
                        )
                    )
                }
            }
        }
        return units
    }

    suspend fun generateForUnit(
        unit: GeneratorTaskUnit,
        countForUnit: Int,
        type: GeneratorType,
        difficulty: GeneratorDifficulty,
        outputLang: GeneratorOutputLang,
        tier: GeneratorTier,
        extractionMode: ExtractionMode,
        selectedSubjectId: Long?,
        selectedTopicName: String,
        selectedMicrothemeId: Long?,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): GeneratorUnitOutput = withContext(Dispatchers.IO) {
        AiConnectivityAndErrorUtils.ensureOnlineOrThrow(context)

        if (unit.sourceType == "TEXT" || unit.sourceType == "TXT") {
            val textBody = unit.textChunk.trim()
            if (textBody.isBlank()) {
                throw IllegalStateException("${unit.sourceName} (ભાગ ${unit.pageNumber}) માં કોઈ લખાણ મળ્યું નથી.")
            }
            val drafts = geminiService.generateFromText(
                sourceText = textBody,
                sourceName = unit.sourceName,
                pageNumber = unit.pageNumber,
                type = type,
                count = countForUnit,
                difficulty = difficulty,
                outputLang = outputLang,
                tier = tier,
                extractionMode = extractionMode,
                selectedSubjectId = selectedSubjectId,
                selectedTopicName = selectedTopicName,
                selectedMicrothemeId = selectedMicrothemeId,
                subjects = subjects,
                microthemes = microthemes
            )
            return@withContext GeneratorUnitOutput(drafts, textBody.take(3500))
        }

        val sourceFile = unit.localPath.takeIf { it.isNotBlank() }?.let(::File)?.takeIf { it.exists() }
            ?: throw IllegalStateException("${unit.sourceName} ફાઇલ ડિવાઇસ પર ઉપલબ્ધ નથી.")

        var tempRenderFile: File? = null
        try {
            val workingImagePath: String
            val selectablePdfText: String
            if (unit.sourceType == "PDF") {
                selectablePdfText = extractSelectableTextFromPdfFile(sourceFile, unit.pageNumber).orEmpty()
                tempRenderFile = renderPdfPageToTempImage(sourceFile, unit.pageNumber - 1)
                workingImagePath = tempRenderFile?.absolutePath.orEmpty()
            } else {
                selectablePdfText = ""
                workingImagePath = sourceFile.absolutePath
            }

            when (extractionMode) {
                ExtractionMode.WITHOUT_OCR -> {
                    val bmp = loadBoundedBitmap(workingImagePath, 1600)
                        ?: throw IllegalStateException("પેજ ઇમેજ લોડ કરી શકાઈ નહીં (${unit.sourceName} p.${unit.pageNumber})")
                    try {
                        val drafts = geminiService.generateFromImage(
                            bitmap = bmp,
                            sourceName = unit.sourceName,
                            pageNumber = unit.pageNumber,
                            type = type,
                            count = countForUnit,
                            difficulty = difficulty,
                            outputLang = outputLang,
                            tier = tier,
                            extractionMode = extractionMode,
                            selectedSubjectId = selectedSubjectId,
                            selectedTopicName = selectedTopicName,
                            selectedMicrothemeId = selectedMicrothemeId,
                            subjects = subjects,
                            microthemes = microthemes
                        )
                        GeneratorUnitOutput(drafts, selectablePdfText.ifBlank { "${unit.sourceName} p.${unit.pageNumber}" })
                    } finally {
                        bmp.recycle()
                    }
                }

                ExtractionMode.OCR -> {
                    val ocrText = runMlKitOcr(workingImagePath)
                    if (ocrText.isBlank()) {
                        val reviewDraft = GeneratedItemDraft(
                            tempId = "unclear_${unit.unitIndex}_${UUID.randomUUID().toString().take(6)}",
                            generatorType = type.code,
                            isMcq = type.isMcq,
                            frontText = "[અસ્પષ્ટ] ${unit.sourceName} – પૃષ્ઠ ${unit.pageNumber}",
                            backText = "OCR દ્વારા આ પૃષ્ઠ પરથી સ્પષ્ટ લખાણ ઓળખી શકાયું નથી. કૃપા કરીને 'Direct AI Vision (OCR વગર)' મોડથી ફરી પ્રયાસ કરો.",
                            difficulty = difficulty.code,
                            outputLanguage = outputLang.code,
                            subjectId = selectedSubjectId,
                            topicName = selectedTopicName,
                            microthemeId = selectedMicrothemeId,
                            sourceFileName = unit.sourceName,
                            sourcePageNumber = unit.pageNumber,
                            extractionMode = extractionMode.name,
                            generationTier = tier.code,
                            confidenceLevel = "LOW",
                            unclearText = "Empty OCR output",
                            needsReview = true
                        )
                        GeneratorUnitOutput(listOf(reviewDraft), "[અસ્પષ્ટ]")
                    } else {
                        val drafts = geminiService.generateFromText(
                            sourceText = ocrText,
                            sourceName = unit.sourceName,
                            pageNumber = unit.pageNumber,
                            type = type,
                            count = countForUnit,
                            difficulty = difficulty,
                            outputLang = outputLang,
                            tier = tier,
                            extractionMode = extractionMode,
                            selectedSubjectId = selectedSubjectId,
                            selectedTopicName = selectedTopicName,
                            selectedMicrothemeId = selectedMicrothemeId,
                            subjects = subjects,
                            microthemes = microthemes
                        )
                        GeneratorUnitOutput(drafts, ocrText.take(3500))
                    }
                }

                ExtractionMode.AUTO -> {
                    val hasCleanPdfText = unit.sourceType == "PDF" &&
                        selectablePdfText.length >= 80 &&
                        !UnifiedImportEngine.looksGarbledDevanagari(selectablePdfText)

                    if (hasCleanPdfText) {
                        val drafts = geminiService.generateFromText(
                            sourceText = selectablePdfText,
                            sourceName = unit.sourceName,
                            pageNumber = unit.pageNumber,
                            type = type,
                            count = countForUnit,
                            difficulty = difficulty,
                            outputLang = outputLang,
                            tier = tier,
                            extractionMode = extractionMode,
                            selectedSubjectId = selectedSubjectId,
                            selectedTopicName = selectedTopicName,
                            selectedMicrothemeId = selectedMicrothemeId,
                            subjects = subjects,
                            microthemes = microthemes
                        )
                        GeneratorUnitOutput(drafts, selectablePdfText.take(3500))
                    } else {
                        val bmp = loadBoundedBitmap(workingImagePath, 1600)
                        if (bmp != null) {
                            try {
                                val drafts = geminiService.generateFromImage(
                                    bitmap = bmp,
                                    sourceName = unit.sourceName,
                                    pageNumber = unit.pageNumber,
                                    type = type,
                                    count = countForUnit,
                                    difficulty = difficulty,
                                    outputLang = outputLang,
                                    tier = tier,
                                    extractionMode = extractionMode,
                                    selectedSubjectId = selectedSubjectId,
                                    selectedTopicName = selectedTopicName,
                                    selectedMicrothemeId = selectedMicrothemeId,
                                    subjects = subjects,
                                    microthemes = microthemes
                                )
                                GeneratorUnitOutput(drafts, selectablePdfText.ifBlank { "${unit.sourceName} p.${unit.pageNumber}" })
                            } finally {
                                bmp.recycle()
                            }
                        } else {
                            val ocrText = runMlKitOcr(workingImagePath)
                            if (ocrText.isBlank()) {
                                throw IllegalStateException("${unit.sourceName} પૃષ્ઠ ${unit.pageNumber} વાંચી શકાયું નથી.")
                            }
                            val drafts = geminiService.generateFromText(
                                sourceText = ocrText,
                                sourceName = unit.sourceName,
                                pageNumber = unit.pageNumber,
                                type = type,
                                count = countForUnit,
                                difficulty = difficulty,
                                outputLang = outputLang,
                                tier = tier,
                                extractionMode = extractionMode,
                                selectedSubjectId = selectedSubjectId,
                                selectedTopicName = selectedTopicName,
                                selectedMicrothemeId = selectedMicrothemeId,
                                subjects = subjects,
                                microthemes = microthemes
                            )
                            GeneratorUnitOutput(drafts, ocrText.take(3500))
                        }
                    }
                }
            }
        } finally {
            tempRenderFile?.delete()
        }
    }

    suspend fun regenerateSingleItem(
        existing: GeneratedItemDraft,
        sourceContext: String,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): GeneratedItemDraft? = withContext(Dispatchers.IO) {
        AiConnectivityAndErrorUtils.ensureOnlineOrThrow(context)
        geminiService.regenerateSingleItem(
            existing = existing,
            sourceContext = sourceContext,
            subjects = subjects,
            microthemes = microthemes
        )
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

    private fun copyUriToSourcesFile(uri: Uri, name: String, ext: String): File? {
        return runCatching {
            val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(36)
            val dest = File(sourcesDir(context), "${System.currentTimeMillis()}_${safe.ifBlank { "src.$ext" }}")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: return null
            dest
        }.getOrNull()
    }

    private fun copyScaledImageToSourcesFile(uri: Uri, name: String): File? {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            val sample = calculateInSampleSize(opts.outWidth, opts.outHeight, 2048, 2048)
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return null
            val safe = name.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(28)
            val dest = File(sourcesDir(context), "${System.currentTimeMillis()}_${safe.ifBlank { "img" }}.jpg")
            FileOutputStream(dest).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos) }
            bmp.recycle()
            dest
        }.getOrNull()
    }

    private fun countPdfPages(pdfFile: File): Int {
        runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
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

    private fun renderPdfPageToTempImage(pdfFile: File, pageIndex: Int): File? {
        return runCatching {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@use null
                    val page = renderer.openPage(pageIndex)
                    val targetW = (page.width * 2).coerceIn(900, 1800)
                    val ratio = targetW.toFloat() / page.width.coerceAtLeast(1).toFloat()
                    val targetH = (page.height * ratio).toInt().coerceAtLeast(100)
                    val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                    Canvas(bitmap).drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()

                    val outFile = File(tempDir(context), "gen_p${pageIndex + 1}_${UUID.randomUUID().toString().take(5)}.jpg")
                    FileOutputStream(outFile).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                    }
                    bitmap.recycle()
                    outFile
                }
            }
        }.getOrNull()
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
