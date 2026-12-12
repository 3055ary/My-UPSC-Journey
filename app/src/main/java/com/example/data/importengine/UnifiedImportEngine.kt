package com.example.data.importengine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.Log
import com.example.data.ai.GeminiImportService
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.pdf.PyqPdfImporter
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
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "UnifiedImportEngine"

class UnifiedImportEngine(
    private val context: Context,
    private val geminiService: GeminiImportService = GeminiImportService()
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
            return sb.toString()
        }
    }

    suspend fun buildDescriptors(uris: List<Uri>): List<ImportSourceDescriptor> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            val name = MediaStorageAndBitmapUtils.resolveDisplayName(context, uri)
            val isPdf = MediaStorageAndBitmapUtils.isPdfUri(context, uri, name)
            if (isPdf) {
                val count = MediaStorageAndBitmapUtils.getPdfPageCount(context, uri)
                ImportSourceDescriptor(
                    id = UUID.randomUUID().toString().take(8),
                    uriString = uri.toString(),
                    displayName = name,
                    isPdf = true,
                    pageCount = count
                )
            } else {
                val localPath = MediaStorageAndBitmapUtils.copyImageUriToLocalFile(context, uri, "src")
                    ?: return@mapNotNull null
                ImportSourceDescriptor(
                    id = UUID.randomUUID().toString().take(8),
                    uriString = uri.toString(),
                    displayName = name,
                    isPdf = false,
                    pageCount = 1,
                    localMediaPath = localPath
                )
            }
        }
    }

    suspend fun processSingleSourcePageForPyq(
        descriptor: ImportSourceDescriptor,
        pageNumber: Int,
        mode: ExtractionMode,
        inputLang: InputLanguage,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>,
        existingHashes: Set<String>
    ): List<UnifiedPyqDraft> = withContext(Dispatchers.IO) {
        val localPageImagePath: String
        var selectablePdfText = ""

        if (descriptor.isPdf) {
            val uri = Uri.parse(descriptor.uriString)
            localPageImagePath = renderSinglePdfPage(uri, pageNumber - 1, descriptor.displayName).orEmpty()
            selectablePdfText = extractSelectableTextFromPdfPage(uri, pageNumber).orEmpty()
        } else {
            localPageImagePath = descriptor.localMediaPath
        }

        val drafts = when (mode) {
            ExtractionMode.WITHOUT_OCR -> {
                val bmp = MediaStorageAndBitmapUtils.loadBitmapForAi(localPageImagePath)
                    ?: error("પેજ ઇમેજ લોડ કરી શકાઈ નહીં (${descriptor.displayName} p.$pageNumber)")
                try {
                    geminiService.extractPyqsFromPageImage(
                        bitmap = bmp,
                        pageNumber = pageNumber,
                        sourceName = descriptor.displayName,
                        mode = ExtractionMode.WITHOUT_OCR,
                        inputLang = inputLang,
                        outputLang = outputLang,
                        subjects = subjects,
                        microthemes = microthemes,
                        previewImagePath = localPageImagePath
                    )
                } finally {
                    bmp.recycle()
                }
            }

            ExtractionMode.OCR -> {
                val ocrText = runMlKitOcrOnImagePath(localPageImagePath)
                if (ocrText.isBlank()) {
                    return@withContext listOf(
                        createUnclearPyqFallback(descriptor.displayName, pageNumber, localPageImagePath, ExtractionMode.OCR, inputLang, outputLang)
                    )
                }
                val parsedLocal = parsePyqsLocallyFromText(
                    rawText = ocrText,
                    pageNumber = pageNumber,
                    sourceName = descriptor.displayName,
                    mode = ExtractionMode.OCR,
                    outputLang = outputLang,
                    subjects = subjects,
                    microthemes = microthemes,
                    previewImagePath = localPageImagePath
                )
                if (parsedLocal.isNotEmpty() && outputLang == OutputLanguage.ORIGINAL) {
                    parsedLocal
                } else {
                    try {
                        geminiService.extractPyqsFromOcrText(
                            rawSourceText = ocrText,
                            pageNumber = pageNumber,
                            sourceName = descriptor.displayName,
                            mode = ExtractionMode.OCR,
                            inputLang = inputLang,
                            outputLang = outputLang,
                            subjects = subjects,
                            microthemes = microthemes,
                            previewImagePath = localPageImagePath
                        ).ifEmpty { parsedLocal }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        Log.w(TAG, "AI structuring fallback to local OCR parser", e)
                        if (parsedLocal.isNotEmpty()) parsedLocal else throw e
                    }
                }
            }

            ExtractionMode.AUTO -> {
                val cleanSelectable = descriptor.isPdf &&
                    selectablePdfText.length >= 60 &&
                    !looksGarbledDevanagari(selectablePdfText)

                if (cleanSelectable) {
                    val localDrafts = parsePyqsLocallyFromText(
                        rawText = selectablePdfText,
                        pageNumber = pageNumber,
                        sourceName = descriptor.displayName,
                        mode = ExtractionMode.AUTO,
                        outputLang = outputLang,
                        subjects = subjects,
                        microthemes = microthemes,
                        previewImagePath = localPageImagePath
                    )
                    if (localDrafts.isNotEmpty() && outputLang == OutputLanguage.ORIGINAL) {
                        localDrafts
                    } else {
                        try {
                            geminiService.extractPyqsFromOcrText(
                                rawSourceText = selectablePdfText,
                                pageNumber = pageNumber,
                                sourceName = descriptor.displayName,
                                mode = ExtractionMode.AUTO,
                                inputLang = inputLang,
                                outputLang = outputLang,
                                subjects = subjects,
                                microthemes = microthemes,
                                previewImagePath = localPageImagePath
                            ).ifEmpty { localDrafts }
                        } catch (c: CancellationException) {
                            throw c
                        } catch (e: Exception) {
                            if (localDrafts.isNotEmpty()) localDrafts else throw e
                        }
                    }
                } else {
                    // Scanned PDF or photo -> use Direct AI Vision; fallback to ML Kit OCR if AI is offline/unreachable
                    val bmp = MediaStorageAndBitmapUtils.loadBitmapForAi(localPageImagePath)
                    if (bmp != null) {
                        try {
                            geminiService.extractPyqsFromPageImage(
                                bitmap = bmp,
                                pageNumber = pageNumber,
                                sourceName = descriptor.displayName,
                                mode = ExtractionMode.AUTO,
                                inputLang = inputLang,
                                outputLang = outputLang,
                                subjects = subjects,
                                microthemes = microthemes,
                                previewImagePath = localPageImagePath
                            )
                        } catch (c: CancellationException) {
                            throw c
                        } catch (e: Exception) {
                            Log.w(TAG, "AUTO Vision unavailable, falling back to ML Kit OCR", e)
                            val ocrText = runMlKitOcrOnImagePath(localPageImagePath)
                            if (ocrText.isNotBlank()) {
                                parsePyqsLocallyFromText(
                                    rawText = ocrText,
                                    pageNumber = pageNumber,
                                    sourceName = descriptor.displayName,
                                    mode = ExtractionMode.OCR,
                                    outputLang = outputLang,
                                    subjects = subjects,
                                    microthemes = microthemes,
                                    previewImagePath = localPageImagePath
                                )
                            } else throw e
                        } finally {
                            bmp.recycle()
                        }
                    } else {
                        emptyList()
                    }
                }
            }
        }

        // Duplicate marking
        drafts.map { d ->
            val hash = computeHash(d.questionText, d.optionA, d.optionB)
            val isDup = hash in existingHashes
            if (isDup) {
                d.copy(
                    isDuplicate = true,
                    duplicateReason = "આ પ્રશ્ન પહેલેથી PYQ બેંકમાં મોજૂદ છે",
                    selected = false
                )
            } else d
        }
    }

    suspend fun processSingleSourcePageForFlashcards(
        descriptor: ImportSourceDescriptor,
        pageNumber: Int,
        mode: ExtractionMode,
        preferredTypes: List<FlashcardCardType>,
        inputLang: InputLanguage,
        outputLang: OutputLanguage,
        subjects: List<SubjectEntity>,
        microthemes: List<MicrothemeEntity>
    ): List<UnifiedFlashcardDraft> = withContext(Dispatchers.IO) {
        val localPageImagePath: String
        var selectablePdfText = ""

        if (descriptor.isPdf) {
            val uri = Uri.parse(descriptor.uriString)
            localPageImagePath = renderSinglePdfPage(uri, pageNumber - 1, descriptor.displayName).orEmpty()
            selectablePdfText = extractSelectableTextFromPdfPage(uri, pageNumber).orEmpty()
        } else {
            localPageImagePath = descriptor.localMediaPath
        }

        when (mode) {
            ExtractionMode.WITHOUT_OCR -> {
                val bmp = MediaStorageAndBitmapUtils.loadBitmapForAi(localPageImagePath)
                    ?: error("પેજ ઇમેજ લોડ કરી શકાઈ નહીં")
                try {
                    geminiService.extractFlashcardsFromPageImage(
                        bitmap = bmp,
                        pageNumber = pageNumber,
                        sourceName = descriptor.displayName,
                        preferredTypes = preferredTypes,
                        inputLang = inputLang,
                        outputLang = outputLang,
                        subjects = subjects,
                        microthemes = microthemes,
                        previewImagePath = localPageImagePath
                    )
                } finally {
                    bmp.recycle()
                }
            }

            ExtractionMode.OCR -> {
                val ocrText = runMlKitOcrOnImagePath(localPageImagePath)
                if (ocrText.isBlank()) {
                    return@withContext listOf(
                        createUnclearFlashcardFallback(descriptor.displayName, pageNumber, localPageImagePath, ExtractionMode.OCR, inputLang, outputLang)
                    )
                }
                val localCards = parseStudyNotesToFlashcardsLocal(
                    rawText = ocrText,
                    pageNumber = pageNumber,
                    sourceName = descriptor.displayName,
                    mode = ExtractionMode.OCR,
                    preferredType = preferredTypes.firstOrNull() ?: FlashcardCardType.IMPORTANT_FACTS,
                    outputLang = outputLang,
                    subjects = subjects,
                    microthemes = microthemes,
                    previewImagePath = localPageImagePath
                )
                try {
                    geminiService.extractFlashcardsFromText(
                        rawSourceText = ocrText,
                        pageNumber = pageNumber,
                        sourceName = descriptor.displayName,
                        mode = ExtractionMode.OCR,
                        preferredTypes = preferredTypes,
                        inputLang = inputLang,
                        outputLang = outputLang,
                        subjects = subjects,
                        microthemes = microthemes,
                        previewImagePath = localPageImagePath
                    ).ifEmpty { localCards }
                } catch (c: CancellationException) {
                    throw c
                } catch (e: Exception) {
                    if (localCards.isNotEmpty()) localCards else throw e
                }
            }

            ExtractionMode.AUTO -> {
                val cleanSelectable = descriptor.isPdf &&
                    selectablePdfText.length >= 60 &&
                    !looksGarbledDevanagari(selectablePdfText)

                if (cleanSelectable) {
                    val localCards = parseStudyNotesToFlashcardsLocal(
                        rawText = selectablePdfText,
                        pageNumber = pageNumber,
                        sourceName = descriptor.displayName,
                        mode = ExtractionMode.AUTO,
                        preferredType = preferredTypes.firstOrNull() ?: FlashcardCardType.IMPORTANT_FACTS,
                        outputLang = outputLang,
                        subjects = subjects,
                        microthemes = microthemes,
                        previewImagePath = localPageImagePath
                    )
                    try {
                        geminiService.extractFlashcardsFromText(
                            rawSourceText = selectablePdfText,
                            pageNumber = pageNumber,
                            sourceName = descriptor.displayName,
                            mode = ExtractionMode.AUTO,
                            preferredTypes = preferredTypes,
                            inputLang = inputLang,
                            outputLang = outputLang,
                            subjects = subjects,
                            microthemes = microthemes,
                            previewImagePath = localPageImagePath
                        ).ifEmpty { localCards }
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        if (localCards.isNotEmpty()) localCards else throw e
                    }
                } else {
                    val bmp = MediaStorageAndBitmapUtils.loadBitmapForAi(localPageImagePath)
                        ?: error("પેજ ઇમેજ લોડ કરી શકાઈ નહીં")
                    try {
                        geminiService.extractFlashcardsFromPageImage(
                            bitmap = bmp,
                            pageNumber = pageNumber,
                            sourceName = descriptor.displayName,
                            preferredTypes = preferredTypes,
                            inputLang = inputLang,
                            outputLang = outputLang,
                            subjects = subjects,
                            microthemes = microthemes,
                            previewImagePath = localPageImagePath
                        )
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        Log.w(TAG, "AUTO Vision unavailable for flashcards, falling back to ML Kit OCR", e)
                        val ocrText = runMlKitOcrOnImagePath(localPageImagePath)
                        if (ocrText.isNotBlank()) {
                            parseStudyNotesToFlashcardsLocal(
                                rawText = ocrText,
                                pageNumber = pageNumber,
                                sourceName = descriptor.displayName,
                                mode = ExtractionMode.OCR,
                                preferredType = preferredTypes.firstOrNull() ?: FlashcardCardType.IMPORTANT_FACTS,
                                outputLang = outputLang,
                                subjects = subjects,
                                microthemes = microthemes,
                                previewImagePath = localPageImagePath
                            )
                        } else throw e
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }
    }

    private suspend fun renderSinglePdfPage(uri: Uri, pageIndex: Int, displayName: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        MediaStorageAndBitmapUtils.renderPdfPageToLocalFile(context, renderer, pageIndex, displayName)
                    }
                }
            }.getOrNull()
        }

    private suspend fun extractSelectableTextFromPdfPage(uri: Uri, pageNum: Int): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    PDDocument.load(stream).use { doc ->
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
                }
            }.getOrNull()
        }

    suspend fun runMlKitOcrOnImagePath(localPath: String): String = withContext(Dispatchers.IO) {
        val bmp = MediaStorageAndBitmapUtils.loadBitmapForPreview(localPath, 2000) ?: return@withContext ""
        val recognizer = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        try {
            val fullText = recognizeBitmap(recognizer, bmp)
            // Also check left + right split for 2-column question papers
            if (bmp.width > 900) {
                val left = Bitmap.createBitmap(bmp, 0, 0, bmp.width / 2, bmp.height)
                val right = Bitmap.createBitmap(bmp, bmp.width / 2, 0, bmp.width - (bmp.width / 2), bmp.height)
                val lText = recognizeBitmap(recognizer, left)
                val rText = recognizeBitmap(recognizer, right)
                left.recycle()
                right.recycle()
                if (lText.length > 50 && rText.length > 50) "$lText\n$rText" else fullText
            } else fullText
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

    private fun createUnclearPyqFallback(
        sourceName: String,
        pageNumber: Int,
        imagePath: String,
        mode: ExtractionMode,
        inputLang: InputLanguage,
        outputLang: OutputLanguage
    ) = UnifiedPyqDraft(
        tempId = "unclear_${pageNumber}_${UUID.randomUUID().toString().take(5)}",
        questionText = "[અસ્પષ્ટ] પેજ #$pageNumber પર સ્પષ્ટ લખાણ ઓળખી શકાયું નથી.",
        originalText = "[અસ્પષ્ટ]",
        sourcePdfName = sourceName,
        sourcePageNumber = pageNumber,
        originalLanguage = inputLang.code,
        outputLanguage = outputLang.code,
        extractionMode = mode.name,
        confidenceLevel = "LOW",
        unclearSegments = listOf("પેજ #$pageNumber લખાણ અસ્પષ્ટ"),
        previewImagePath = imagePath,
        attachedImagePaths = if (imagePath.isNotBlank()) listOf(imagePath) else emptyList(),
        verificationStatus = "NEEDS_REVIEW",
        needsReview = true
    )

    private fun createUnclearFlashcardFallback(
        sourceName: String,
        pageNumber: Int,
        imagePath: String,
        mode: ExtractionMode,
        inputLang: InputLanguage,
        outputLang: OutputLanguage
    ) = UnifiedFlashcardDraft(
        tempId = "fc_unclear_${pageNumber}_${UUID.randomUUID().toString().take(5)}",
        cardType = FlashcardCardType.IMPORTANT_FACTS.code,
        frontText = "[અસ્પષ્ટ] પેજ #$pageNumber સંદર્ભ",
        backText = "[અસ્પષ્ટ] કૃપા કરીને Direct AI Vision અથવા Edit નો ઉપયોગ કરો.",
        originalText = "[અસ્પષ્ટ]",
        sourceLanguage = inputLang.code,
        outputLanguage = outputLang.code,
        sourceFileName = sourceName,
        sourcePageNumber = pageNumber,
        extractionMode = mode.name,
        confidenceLevel = "LOW",
        unclearText = "પેજ #$pageNumber અસ્પષ્ટ",
        isVerifiedBySource = false,
        previewImagePath = imagePath,
        attachedImagePaths = if (imagePath.isNotBlank()) listOf(imagePath) else emptyList(),
        needsReview = true
    )

    companion object {
        fun detectScriptLanguage(text: String): String {
            var gujarati = 0
            var devanagari = 0
            var latin = 0
            text.forEach { ch ->
                when (ch.code) {
                    in 0x0A80..0x0AFF -> gujarati++
                    in 0x0900..0x097F -> devanagari++
                    in 'A'.code..'Z'.code, in 'a'.code..'z'.code -> latin++
                }
            }
            return when {
                gujarati >= devanagari && gujarati >= latin && gujarati > 3 -> "GU"
                devanagari >= gujarati && devanagari >= latin && devanagari > 3 -> "HI"
                latin > 5 -> "EN"
                else -> "OTHER"
            }
        }

        fun looksGarbledDevanagari(text: String): Boolean {
            val badCombos = Regex("्[ािीुूेैोौ]|[क-ह]्\\s").findAll(text).count()
            return badCombos >= 4
        }

        fun computeHash(questionText: String, optionA: String, optionB: String): String {
            val normalized = (questionText + "|" + optionA + "|" + optionB)
                .lowercase()
                .replace(Regex("\\s+"), " ")
                .trim()
            val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }.take(24)
        }

        fun parsePyqsLocallyFromText(
            rawText: String,
            pageNumber: Int,
            sourceName: String,
            mode: ExtractionMode,
            outputLang: OutputLanguage,
            subjects: List<SubjectEntity>,
            microthemes: List<MicrothemeEntity>,
            previewImagePath: String = ""
        ): List<UnifiedPyqDraft> {
            val cleaned = rawText.replace("\r", "")
            val qStartRegex = Regex("(?m)^\\s*(?:Q\\.?\\s*)?(\\d{1,3})[\\.)]\\s+(?=[^\\d])")
            val matches = qStartRegex.findAll(cleaned).toList()
            val detectedLang = detectScriptLanguage(cleaned)
            val yearMatch = Regex("\\b(201[3-9]|202[0-6])\\b").find(cleaned)
            val defaultYear = yearMatch?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val out = mutableListOf<UnifiedPyqDraft>()

            for (i in matches.indices) {
                val start = matches[i].range.first
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else cleaned.length
                val block = cleaned.substring(start, end).trim()
                val qNum = matches[i].groupValues[1]

                val optARegex = Regex("(?:\\([aA]\\)|[aA]\\))\\s*([^\\n]+(?:\\n(?!(?:\\([bBcCdD]\\)|[bBcCdD]\\)|उत्तर\\.|Ans\\.|જવાબ)).*)*)")
                val optBRegex = Regex("(?:\\([bB]\\)|[bB]\\))\\s*([^\\n]+(?:\\n(?!(?:\\([cCdD]\\)|[cCdD]\\)|उत्तर\\.|Ans\\.|જવાબ)).*)*)")
                val optCRegex = Regex("(?:\\([cC]\\)|[cC]\\))\\s*([^\\n]+(?:\\n(?!(?:\\([dD]\\)|[dD]\\)|उत्तर\\.|Ans\\.|જવાબ)).*)*)")
                val optDRegex = Regex("(?:\\([dD]\\)|[dD]\\))\\s*([^\\n]+(?:\\n(?!उत्तर\\.|Ans\\.|Answer|જવાબ).*)?)")

                val firstOptIdx = optARegex.find(block)?.range?.first ?: continue
                val stem = block.substring(0, firstOptIdx)
                    .replace(Regex("^(?:Q\\.?\\s*)?\\d{1,3}[\\.)]\\s*"), "")
                    .trim()

                val optA = optARegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
                val optB = optBRegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
                val optC = optCRegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()
                val optD = optDRegex.find(block)?.groupValues?.get(1)?.replace("\n", " ")?.trim().orEmpty()

                val ansMatch = Regex("(?:उत्तर\\.?|Ans\\.?|Answer|જવાબ)\\s*[:\\.]?\\s*\\(?([a-dA-D])\\)?").find(block)
                val officialAns = ansMatch?.groupValues?.get(1)?.uppercase().orEmpty()
                val explanation = if (ansMatch != null) block.substring(ansMatch.range.last + 1).trim().take(1200) else ""

                val subjectId = guessSubjectId(stem, subjects)
                val micros = GeminiImportService.matchMicrothemesForText(stem, subjectId, microthemes)
                val needsReview = optA.isBlank() || optB.isBlank() || optC.isBlank() || optD.isBlank() || officialAns.isBlank()

                out.add(
                    UnifiedPyqDraft(
                        tempId = "loc_${pageNumber}_${i}_${UUID.randomUUID().toString().take(4)}",
                        examYear = defaultYear,
                        questionNumber = qNum,
                        subjectId = subjectId,
                        suggestedMicrothemeIds = micros,
                        questionText = stem,
                        optionA = optA,
                        optionB = optB,
                        optionC = optC,
                        optionD = optD,
                        officialAnswerOption = officialAns,
                        explanation = explanation,
                        sourcePdfName = sourceName,
                        sourcePageNumber = pageNumber,
                        originalLanguage = detectedLang,
                        outputLanguage = outputLang.code,
                        originalText = block,
                        extractionMode = mode.name,
                        confidenceLevel = if (optA.isNotBlank() && optD.isNotBlank()) "HIGH" else "MEDIUM",
                        previewImagePath = previewImagePath,
                        verificationStatus = when {
                            optA.isBlank() || optB.isBlank() -> "NEEDS_REVIEW"
                            officialAns.isBlank() -> "NOT_VERIFIED"
                            else -> "VERIFIED"
                        },
                        needsReview = needsReview
                    )
                )
            }
            return out
        }

        fun parseStudyNotesToFlashcardsLocal(
            rawText: String,
            pageNumber: Int,
            sourceName: String,
            mode: ExtractionMode,
            preferredType: FlashcardCardType,
            outputLang: OutputLanguage,
            subjects: List<SubjectEntity>,
            microthemes: List<MicrothemeEntity>,
            previewImagePath: String = ""
        ): List<UnifiedFlashcardDraft> {
            val lang = detectScriptLanguage(rawText)
            val lines = rawText.replace("\r", "").lines().map { it.trim() }.filter { it.length >= 12 }
            if (lines.isEmpty()) return emptyList()

            val results = mutableListOf<UnifiedFlashcardDraft>()
            var idx = 0
            while (idx < lines.size && results.size < 8) {
                val line = lines[idx]
                val colonSplit = line.split(Regex(":|—|–|-"), limit = 2)
                val front: String
                val back: String
                if (colonSplit.size == 2 && colonSplit[0].trim().length in 3..90 && colonSplit[1].trim().length >= 6) {
                    front = colonSplit[0].trim()
                    back = colonSplit[1].trim()
                    idx++
                } else {
                    front = "${preferredType.labelGu} (Page $pageNumber #${results.size + 1})"
                    back = lines.drop(idx).take(2).joinToString("\n")
                    idx += 2
                }
                val subjId = guessSubjectId("$front $back", subjects)
                val microId = GeminiImportService.matchMicrothemesForText("$front $back", subjId, microthemes).firstOrNull()
                results.add(
                    UnifiedFlashcardDraft(
                        tempId = "locfc_${pageNumber}_${results.size}_${UUID.randomUUID().toString().take(4)}",
                        cardType = preferredType.code,
                        frontText = front,
                        backText = back,
                        shortRevisionText = back.take(110),
                        originalText = "$front: $back",
                        sourceLanguage = lang,
                        outputLanguage = outputLang.code,
                        sourceFileName = sourceName,
                        sourcePageNumber = pageNumber,
                        extractionMode = mode.name,
                        confidenceLevel = "MEDIUM",
                        subjectId = subjId,
                        microthemeId = microId,
                        isVerifiedBySource = true,
                        previewImagePath = previewImagePath,
                        needsReview = false
                    )
                )
            }
            return results
        }

        private fun guessSubjectId(text: String, subjects: List<SubjectEntity>): Long? {
            val lower = text.lowercase()
            val matchName = when {
                lower.contains("संविधान") || lower.contains("સંવિધાન") || lower.contains("બંધારણ") || lower.contains("parliament") || lower.contains("constitution") || lower.contains("article") -> "Polity"
                lower.contains("बैंक") || lower.contains("અર્થતંત્ર") || lower.contains("rbi") || lower.contains("gdp") || lower.contains("fiscal") || lower.contains("inflation") -> "Economics"
                lower.contains("नदी") || lower.contains("નદી") || lower.contains("ભૂગોળ") || lower.contains("river") || lower.contains("monsoon") -> "Geography"
                lower.contains("પर्यावरण") || lower.contains("પર્યાવરણ") || lower.contains("environment") || lower.contains("species") || lower.contains("national park") -> "Environment"
                lower.contains("ઇતિહાસ") || lower.contains("गाँधी") || lower.contains("ગાંધી") || lower.contains("congress") || lower.contains("history") -> "Modern History"
                lower.contains("વિજ્ઞાન") || lower.contains("isro") || lower.contains("technology") || lower.contains("vaccine") -> "Science & Technology"
                lower.contains("કલા") || lower.contains("સંસ્કૃતિ") || lower.contains("temple") || lower.contains("buddhist") -> "Art & Culture"
                else -> null
            } ?: return null
            return subjects.find { it.name.equals(matchName, ignoreCase = true) }?.id
        }
    }
}
