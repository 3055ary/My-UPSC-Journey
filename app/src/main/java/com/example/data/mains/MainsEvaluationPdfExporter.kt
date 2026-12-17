package com.example.data.mains

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Exports either "PDF of Evaluated Copy" or "Combined PDF of Evaluated Copy + Model Answer"
 * directly to a user-selected SAF URI with full Gujarati/Hindi/English script support.
 */
object MainsEvaluationPdfExporter {
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 36f
    private const val CONTENT_W = (PAGE_W - MARGIN * 2).toInt()

    suspend fun exportEvaluationReportPdf(
        context: Context,
        records: List<MainsEvaluationRecord>,
        includeModelAnswer: Boolean,
        targetUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(records.isNotEmpty()) { "PDF બનાવવા માટે કોઈ મૂલ્યાંકન ઉપલબ્ધ નથી." }

            val pdf = PdfDocument()
            try {
                var pageNumber = 1
                val first = records.first()
                val primaryLang = first.resolvedLanguageCode()
                val tf = MainsAnnotatedSheetRenderer.resolveTypeface(
                    context,
                    records.joinToString(" ") { it.questionText + " " + it.summaryVerdict },
                    primaryLang
                )
                val boldTf = Typeface.create(tf, Typeface.BOLD)
                val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6B7280")
                    textSize = 9f
                    typeface = tf
                }

                // 1. Cover / Evaluation Report Summary Page
                val coverInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber++).create()
                val coverPage = pdf.startPage(coverInfo)
                drawCoverPage(coverPage.canvas, records, includeModelAnswer, tf, boldTf, footerPaint, pageNumber - 1)
                pdf.finishPage(coverPage)

                // 2. For each question: Annotated Copy Pages + Answer Analysis Infographic (+ optional Model Answer)
                records.forEachIndexed { qIdx, record ->
                    val pagePaths = MainsScoringMath.decodeStringList(record.localPagePathsJson)
                    val loadedPages = MainsVisionOcrService.loadPersistedPageBitmaps(pagePaths)
                    val pageAnns = MainsScoringMath.decodePageAnnotations(record.pageAnnotationsJson)

                    if (loadedPages.isNotEmpty()) {
                        loadedPages.forEachIndexed { pIdx, rawBmp ->
                            val annotatedBmp = MainsAnnotatedSheetRenderer.renderAnnotatedPageBitmap(
                                context = context,
                                sourcePage = rawBmp,
                                pageNumber = pIdx + 1,
                                annotations = pageAnns,
                                languageCode = record.resolvedLanguageCode()
                            )
                            val pInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber++).create()
                            val p = pdf.startPage(pInfo)
                            p.canvas.drawColor(Color.WHITE)
                            drawBitmapCentered(p.canvas, annotatedBmp, 18f, 34f)
                            p.canvas.drawText(
                                "Q${qIdx + 1} • Answer Sheet Page ${pIdx + 1} of ${loadedPages.size}",
                                MARGIN,
                                24f,
                                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = Color.parseColor("#374151")
                                    textSize = 10f
                                    typeface = boldTf
                                }
                            )
                            p.canvas.drawText(
                                "My UPSC Journey • Evaluated Copy • Page ${pageNumber - 1}",
                                MARGIN,
                                PAGE_H - 16f,
                                footerPaint
                            )
                            pdf.finishPage(p)
                            annotatedBmp.recycle()
                            rawBmp.recycle()
                        }
                    } else if (record.answerText.isNotBlank()) {
                        val typedSheetBmp = MainsAnnotatedSheetRenderer.renderTypedAnswerSheetBitmap(context, record)
                        val pInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber++).create()
                        val p = pdf.startPage(pInfo)
                        p.canvas.drawColor(Color.WHITE)
                        drawBitmapCentered(p.canvas, typedSheetBmp, 18f, 34f)
                        p.canvas.drawText(
                            "My UPSC Journey • Evaluated Copy • Page ${pageNumber - 1}",
                            MARGIN,
                            PAGE_H - 16f,
                            footerPaint
                        )
                        pdf.finishPage(p)
                        typedSheetBmp.recycle()
                    }

                    // Answer Analysis Infographic Page
                    val analysisBmp = MainsAnnotatedSheetRenderer.renderAnswerAnalysisBitmap(context, record)
                    val aInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber++).create()
                    val aPage = pdf.startPage(aInfo)
                    aPage.canvas.drawColor(Color.WHITE)
                    drawBitmapCentered(aPage.canvas, analysisBmp, 18f, 28f)
                    aPage.canvas.drawText(
                        "My UPSC Journey • Answer Analysis • Page ${pageNumber - 1}",
                        MARGIN,
                        PAGE_H - 16f,
                        footerPaint
                    )
                    pdf.finishPage(aPage)
                    analysisBmp.recycle()

                    // Topper-Benchmark Evaluation Summary Page
                    val topperSummary = MainsScoringMath.decodeAnalysisSummary(
                        raw = record.analysisJson,
                        fallback = MainsScoringMath.buildDefaultAnalysisSummary(record)
                    )
                    val topperLinesText = buildString {
                        val paperEnum = MainsPaperType.entries.find { it.code.equals(record.paperType, true) } ?: MainsPaperType.GS2
                        val (fLow, fHigh, fTime) = MainsScoringMath.topperBenchmarkBand(record.maxMarks, paperEnum)
                        val tLow = if (topperSummary.topperScoreLow > 0.0) topperSummary.topperScoreLow else fLow
                        val tHigh = if (topperSummary.topperScoreHigh >= tLow && topperSummary.topperScoreHigh > 0.0) topperSummary.topperScoreHigh else fHigh
                        val tMin = if (topperSummary.recommendedTimeMinutes > 0) topperSummary.recommendedTimeMinutes else fTime
                        val dWord = topperSummary.directiveWord.ifBlank { MainsScoringMath.detectDirectiveWord(record.questionText) }

                        append("UPSC TOPPER BENCHMARK REVIEW — Q${qIdx + 1}\n")
                        append("Your Score: ${MainsScoringMath.formatMark(record.scaledMarks)} / ${MainsScoringMath.formatMark(record.maxMarks)}   •   Topper Band: ${MainsScoringMath.formatMark(tLow)}–${MainsScoringMath.formatMark(tHigh)}   •   Ideal Time: ${tMin} min\n")
                        append("Directive Word: $dWord ${if (topperSummary.directiveCompliance.isNotBlank()) "(${topperSummary.directiveCompliance})" else ""}\n")
                        if (topperSummary.directiveFeedback.isNotBlank()) append("${topperSummary.directiveFeedback}\n")
                        if (topperSummary.topperGapNote.isNotBlank()) append("${topperSummary.topperGapNote}\n")
                        append("──────────────────────────────────────────\n\n")

                        val sList = topperSummary.strengthsHighlights.ifEmpty { record.strengths }
                        if (sList.isNotEmpty()) {
                            append("STRENGTHS (શું વિશેષતા છે):\n")
                            sList.forEach { append("• $it\n") }
                            append("\n")
                        }
                        val gList = topperSummary.weaknessesHighlights.ifEmpty { record.gaps }
                        if (gList.isNotEmpty()) {
                            append("FLAWS & MISSING (શું ખામી છે):\n")
                            gList.forEach { append("• $it\n") }
                            if (record.demandMissed.isNotEmpty()) {
                                append("• Missing Demands: ${record.demandMissed.joinToString(" | ")}\n")
                            }
                            append("\n")
                        }
                        val uList = topperSummary.suggestions.ifEmpty { record.topImprovements }
                        if (uList.isNotEmpty()) {
                            append("IMPROVEMENTS NEEDED (શું સુધારા કરવાની જરૂર છે):\n")
                            uList.forEachIndexed { idx, u -> append("${idx + 1}. $u\n") }
                            append("\n")
                        }
                        if (topperSummary.beforeAfterUpgrades.isNotEmpty()) {
                            append("BEFORE → TOPPER UPGRADE:\n")
                            topperSummary.beforeAfterUpgrades.forEach { append("• $it\n") }
                            append("\n")
                        }
                        if (topperSummary.diagramSuggestion.isNotBlank()) {
                            append("DIAGRAM / FLOWCHART IDEA:\n${topperSummary.diagramSuggestion}\n")
                        }
                    }
                    if (topperLinesText.isNotBlank()) {
                        val tTf = MainsAnnotatedSheetRenderer.resolveTypeface(context, topperLinesText, record.resolvedLanguageCode())
                        val tPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.parseColor("#111827")
                            textSize = 10.6f
                            typeface = tTf
                        }
                        val tLayout = StaticLayout.Builder
                            .obtain(topperLinesText, 0, topperLinesText.length, tPaint, CONTENT_W)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(3.2f, 1.15f)
                            .build()
                        val maxContentH = PAGE_H - MARGIN * 2 - 24f
                        var curLine = 0
                        while (curLine < tLayout.lineCount) {
                            val tInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber++).create()
                            val tPage = pdf.startPage(tInfo)
                            tPage.canvas.drawColor(Color.WHITE)
                            val startTop = tLayout.getLineTop(curLine)
                            var endLine = curLine
                            while (endLine < tLayout.lineCount) {
                                if (tLayout.getLineBottom(endLine) - startTop > maxContentH && endLine > curLine) break
                                endLine++
                            }
                            tPage.canvas.save()
                            tPage.canvas.translate(MARGIN, MARGIN - startTop)
                            tPage.canvas.clipRect(0f, startTop.toFloat(), CONTENT_W.toFloat(), tLayout.getLineBottom(endLine - 1).toFloat())
                            tLayout.draw(tPage.canvas)
                            tPage.canvas.restore()
                            tPage.canvas.drawText(
                                "My UPSC Journey • Topper Benchmark Review • Page ${pageNumber - 1}",
                                MARGIN,
                                PAGE_H - 16f,
                                footerPaint
                            )
                            pdf.finishPage(tPage)
                            curLine = endLine
                        }
                    }

                    // Optional Model Answer Pages
                    if (includeModelAnswer && record.modelAnswer.isNotBlank()) {
                        val mText = buildString {
                            append("TOPPER-GRADE MODEL ANSWER — Q${qIdx + 1}\n")
                            append("${record.questionText}\n")
                            append("${record.resolvedPaperDisplay()} • ${MainsScoringMath.formatMark(record.maxMarks)} Marks • Limit: ${record.wordLimit} words\n")
                            append("──────────────────────────────────────────\n\n")
                            append(
                                record.modelAnswer
                                    .replace("**", "")
                                    .replace("#### ", "")
                                    .replace("### ", "")
                                    .replace("## ", "")
                                    .replace("# ", "")
                            )
                        }
                        val mTf = MainsAnnotatedSheetRenderer.resolveTypeface(context, mText, record.resolvedLanguageCode())
                        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.parseColor("#111827")
                            textSize = 11f
                            typeface = mTf
                        }
                        val layout = StaticLayout.Builder
                            .obtain(mText, 0, mText.length, bodyPaint, CONTENT_W)
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setLineSpacing(3.5f, 1.15f)
                            .build()

                        val maxContentH = PAGE_H - MARGIN * 2 - 24f
                        var curLine = 0
                        while (curLine < layout.lineCount) {
                            val mInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber++).create()
                            val mPage = pdf.startPage(mInfo)
                            mPage.canvas.drawColor(Color.WHITE)
                            val startTop = layout.getLineTop(curLine)
                            var endLine = curLine
                            while (endLine < layout.lineCount) {
                                if (layout.getLineBottom(endLine) - startTop > maxContentH && endLine > curLine) break
                                endLine++
                            }
                            mPage.canvas.save()
                            mPage.canvas.translate(MARGIN, MARGIN - startTop)
                            mPage.canvas.clipRect(
                                0f,
                                startTop.toFloat(),
                                CONTENT_W.toFloat(),
                                layout.getLineBottom(endLine - 1).toFloat()
                            )
                            layout.draw(mPage.canvas)
                            mPage.canvas.restore()
                            mPage.canvas.drawText(
                                "My UPSC Journey • Model Answer • Page ${pageNumber - 1}",
                                MARGIN,
                                PAGE_H - 16f,
                                footerPaint
                            )
                            pdf.finishPage(mPage)
                            curLine = endLine
                        }
                    }
                }

                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    pdf.writeTo(out)
                } ?: throw IllegalStateException("PDF ફાઇલ લખવા માટે આઉટપુટ સ્ટ્રીમ ખૂલી શકી નહીં.")
            } finally {
                pdf.close()
            }
        }
    }

    private fun drawCoverPage(
        canvas: android.graphics.Canvas,
        records: List<MainsEvaluationRecord>,
        includeModelAnswer: Boolean,
        regularTf: Typeface,
        boldTf: Typeface,
        footerPaint: Paint,
        pageNo: Int
    ) {
        canvas.drawColor(Color.parseColor("#FAF6EE"))

        // Header card
        val headerRect = RectF(MARGIN, 36f, PAGE_W - MARGIN, 126f)
        canvas.drawRoundRect(headerRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(headerRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5DAC5")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        })
        canvas.drawText(
            "Evaluation Report",
            PAGE_W / 2f,
            78f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1F2421")
                textSize = 24f
                typeface = boldTf
                textAlign = Paint.Align.CENTER
            }
        )
        val subtitle = "${records.size} Question${if (records.size == 1) "" else "s"} Evaluated" +
            if (includeModelAnswer) "  •  Includes Model Answer" else "  •  Evaluated Copy"
        canvas.drawText(
            subtitle,
            PAGE_W / 2f,
            104f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B6559")
                textSize = 11.5f
                typeface = regularTf
                textAlign = Paint.Align.CENTER
            }
        )

        val totalObtained = records.sumOf { it.scaledMarks }
        val totalMax = records.sumOf { it.maxMarks }

        // Total Score Box
        val scoreRect = RectF(MARGIN, 142f, PAGE_W - MARGIN, 232f)
        canvas.drawRoundRect(scoreRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(scoreRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5DAC5")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        })
        canvas.drawText(
            "SCORE OBTAINED",
            PAGE_W / 2f,
            168f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B6559")
                textSize = 10f
                typeface = boldTf
                textAlign = Paint.Align.CENTER
            }
        )
        canvas.drawText(
            "${MainsScoringMath.formatMark(totalObtained)} / ${MainsScoringMath.formatMark(totalMax)}",
            PAGE_W / 2f,
            210f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#7C4A1D")
                textSize = 30f
                typeface = boldTf
                textAlign = Paint.Align.CENTER
            }
        )

        // Per-question breakdown cards
        var curY = 250f
        records.forEachIndexed { idx, rec ->
            if (curY > PAGE_H - 130f) return@forEachIndexed
            val qPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1F2421")
                textSize = 11f
                typeface = boldTf
            }
            val qText = "${idx + 1}. \"${rec.questionText.take(180)}\""
            val qLayout = StaticLayout.Builder
                .obtain(qText, 0, qText.length, qPaint, CONTENT_W - 28)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(3)
                .build()

            val cardH = 128f + qLayout.height
            if (curY + cardH > PAGE_H - 50f) return@forEachIndexed

            val cardRect = RectF(MARGIN, curY, PAGE_W - MARGIN, curY + cardH)
            canvas.drawRoundRect(cardRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            canvas.drawRoundRect(cardRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E5DAC5")
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            })

            canvas.save()
            canvas.translate(MARGIN + 14f, curY + 14f)
            qLayout.draw(canvas)
            canvas.restore()

            val fallbackBd = MainsScoringMath.compute4PartBreakdown(
                maxMarks = rec.maxMarks,
                intro = MainsScoringMath.decodeSection(rec.introJson),
                body = MainsScoringMath.decodeSection(rec.bodyJson),
                conclusion = MainsScoringMath.decodeSection(rec.conclusionJson),
                structurePct = rec.structureScore,
                scoreOutOf100 = rec.scoreOutOf100
            )
            val bd = MainsScoringMath.decodeBreakdown4Part(rec.breakdownJson, fallbackBd)
            val rows = listOf(
                "Introduction & Context" to "${MainsScoringMath.formatMark(bd.introScore)} / ${MainsScoringMath.formatMark(bd.introMax)}",
                "Core Body Content" to "${MainsScoringMath.formatMark(bd.bodyScore)} / ${MainsScoringMath.formatMark(bd.bodyMax)}",
                "Structure & Presentation" to "${MainsScoringMath.formatMark(bd.structureScore)} / ${MainsScoringMath.formatMark(bd.structureMax)}",
                "Way Forward & Conclusion" to "${MainsScoringMath.formatMark(bd.conclusionScore)} / ${MainsScoringMath.formatMark(bd.conclusionMax)}"
            )
            var ry = curY + qLayout.height + 34f
            rows.forEach { (label, valText) ->
                canvas.drawText(
                    label,
                    MARGIN + 16f,
                    ry,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#374151")
                        textSize = 10f
                        typeface = regularTf
                    }
                )
                canvas.drawText(
                    valText,
                    PAGE_W - MARGIN - 16f,
                    ry,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#0D736B")
                        textSize = 10f
                        typeface = boldTf
                        textAlign = Paint.Align.RIGHT
                    }
                )
                ry += 18f
            }

            val metaLine = "${rec.resolvedPaperDisplay()}  •  Written: ${rec.resolvedWordCount()} words (Limit: ${rec.wordLimit})  •  Score: ${MainsScoringMath.formatMark(rec.scaledMarks)}/${MainsScoringMath.formatMark(rec.maxMarks)}"
            canvas.drawText(
                metaLine,
                MARGIN + 16f,
                curY + cardH - 12f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#6B6559")
                    textSize = 9f
                    typeface = regularTf
                }
            )
            curY += cardH + 12f
        }

        canvas.drawText(
            "AI estimate, not an official UPSC/GPSC score  •  My UPSC Journey  •  Page $pageNo",
            MARGIN,
            PAGE_H - 16f,
            footerPaint
        )
    }

    private fun drawBitmapCentered(
        canvas: android.graphics.Canvas,
        bitmap: android.graphics.Bitmap,
        sidePad: Float,
        topPad: Float
    ) {
        val availW = PAGE_W - sidePad * 2
        val availH = PAGE_H - topPad - 28f
        val scale = minOf(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val dw = (bitmap.width * scale).roundToInt()
        val dh = (bitmap.height * scale).roundToInt()
        val left = ((PAGE_W - dw) / 2f)
        val top = topPad + (availH - dh) / 2f
        val dest = RectF(left, top, left + dw, top + dh)
        canvas.drawBitmap(bitmap, null, dest, Paint(Paint.FILTER_BITMAP_FLAG))
    }
}
