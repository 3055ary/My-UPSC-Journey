package com.example.data.mains

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Android Canvas renderer producing crisp red-pen annotated answer sheets
 * and pastel Answer Analysis infographic sheets matching the Evaluation Report UI and PDF export.
 */
object MainsAnnotatedSheetRenderer {

    private const val SHEET_W = 1080
    private const val SHEET_H = 1440

    private val INK_RED = Color.parseColor("#C62828")
    private val INK_GREEN = Color.parseColor("#1E7A46")
    private val INK_AMBER = Color.parseColor("#B45309")
    private val INK_DARK = Color.parseColor("#1E242B")
    private val INK_MUTED = Color.parseColor("#5C6470")
    private val PILL_NAVY = Color.parseColor("#111827")

    data class LocalizedAnalysisLabels(
        val title: String,
        val strengths: String,
        val weaknesses: String,
        val valueAddition: String,
        val detailedAnalysis: String,
        val suggestions: String,
        val wordLimit: String,
        val exceeded: String,
        val optimal: String,
        val underLimit: String,
        val presentation: String,
        val relevance: String,
        val checklistIntro: String,
        val checklistHeadings: String,
        val checklistData: String,
        val checklistExamples: String,
        val checklistConclusion: String,
        val finalVerdict: String
    )

    fun labelsForLanguage(languageCode: String): LocalizedAnalysisLabels = when (languageCode.uppercase()) {
        "GU" -> LocalizedAnalysisLabels(
            title = "ઉત્તર વિશ્લેષણ",
            strengths = "સકારાત્મક પાસાં",
            weaknesses = "ખામીઓ",
            valueAddition = "સુધારા અને ઉમેરણ",
            detailedAnalysis = "વિસ્તૃત વિશ્લેષણ",
            suggestions = "સૂચનો",
            wordLimit = "શબ્દ મર્યાદા",
            exceeded = "મર્યાદાથી વધુ",
            optimal = "સંતુલિત",
            underLimit = "મર્યાદાથી ઓછા",
            presentation = "રજૂઆત અને માળખું",
            relevance = "પ્રશ્નની સુસંગતતા",
            checklistIntro = "સ્પષ્ટ પ્રસ્તાવના",
            checklistHeadings = "પેટા-શીર્ષકો / મુદ્દા",
            checklistData = "ડેટા / કલમ / સમિતિ",
            checklistExamples = "ઉદાહરણ / આકૃતિ",
            checklistConclusion = "સકારાત્મક નિષ્કર્ષ",
            finalVerdict = "અંતિમ સારાંશ"
        )
        "HI" -> LocalizedAnalysisLabels(
            title = "उत्तर विश्लेषण",
            strengths = "सकारात्मक पक्ष",
            weaknesses = "कमियाँ",
            valueAddition = "मूल्य संवर्धन",
            detailedAnalysis = "विस्तृत विश्लेषण",
            suggestions = "सुझाव",
            wordLimit = "शब्द सीमा",
            exceeded = "सीमा से अधिक",
            optimal = "संतुलित",
            underLimit = "सीमा से कम",
            presentation = "प्रस्तुति और संरचना",
            relevance = "प्रश्न की प्रासंगिकता",
            checklistIntro = "स्पष्ट परिचय",
            checklistHeadings = "उपशीर्षक / बिंदु",
            checklistData = "डेटा / अनुच्छेद / समिति",
            checklistExamples = "उदाहरण / आरेख",
            checklistConclusion = "संतुलित निष्कर्ष",
            finalVerdict = "अंतिम सारांश"
        )
        else -> LocalizedAnalysisLabels(
            title = "ANSWER ANALYSIS",
            strengths = "Strengths",
            weaknesses = "Weaknesses",
            valueAddition = "Value Addition",
            detailedAnalysis = "Detailed Analysis",
            suggestions = "Suggestions",
            wordLimit = "Word Limit",
            exceeded = "Exceeded",
            optimal = "Optimal",
            underLimit = "Under Limit",
            presentation = "Structure & Flow",
            relevance = "Relevance",
            checklistIntro = "Clear Introduction",
            checklistHeadings = "Subheadings / Bullets",
            checklistData = "Data / Articles / Committees",
            checklistExamples = "Examples / Diagrams",
            checklistConclusion = "Balanced Conclusion",
            finalVerdict = "Final Suggestion"
        )
    }

    fun resolveTypeface(
        context: Context,
        textSample: String,
        languageCode: String = "",
        bold: Boolean = false
    ): Typeface {
        val prefersGu = languageCode.equals("GU", true) || textSample.any { it.code in 0x0A80..0x0AFF }
        val prefersHi = languageCode.equals("HI", true) || textSample.any { it.code in 0x0900..0x097F }
        val resId = when {
            prefersGu && bold -> R.font.noto_sans_gujarati_bold
            prefersGu -> R.font.noto_sans_gujarati
            prefersHi && bold -> R.font.noto_sans_devanagari_bold
            prefersHi -> R.font.noto_sans_devanagari
            bold -> R.font.inter
            else -> R.font.inter
        }
        return runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: Typeface.DEFAULT
    }

    private fun annotationInkColor(type: String): Int = when (type.uppercase()) {
        "STRENGTH" -> INK_GREEN
        "FACT_CHECK" -> INK_AMBER
        else -> INK_RED
    }

    /**
     * Composites a handwritten sheet photo onto a crisp white page with left & right red-ink
     * examiner margin callouts, connector brackets, and a dark `Page X` pill badge.
     */
    fun renderAnnotatedPageBitmap(
        context: Context,
        sourcePage: Bitmap,
        pageNumber: Int,
        annotations: List<PageAnnotation>,
        languageCode: String
    ): Bitmap {
        val out = Bitmap.createBitmap(SHEET_W, SHEET_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val sampleText = annotations.joinToString(" ") { "${it.label} ${it.comment}" }
        val tf = resolveTypeface(context, sampleText, languageCode)
        val boldTf = Typeface.create(tf, Typeface.BOLD)

        val pageAnns = annotations.filter { it.pageNumber == pageNumber }
        val hasLeft = pageAnns.any { it.side.equals("LEFT", ignoreCase = true) }
        val hasRight = pageAnns.any { !it.side.equals("LEFT", ignoreCase = true) }

        val leftMarginW = if (hasLeft) 252f else 64f
        val rightMarginW = if (hasRight) 252f else 64f
        val topPad = 82f
        val bottomPad = 48f

        val availW = SHEET_W - leftMarginW - rightMarginW
        val availH = SHEET_H - topPad - bottomPad

        // Fit handwritten page preserving aspect ratio
        val srcW = max(1, sourcePage.width).toFloat()
        val srcH = max(1, sourcePage.height).toFloat()
        val scale = min(availW / srcW, availH / srcH)
        val drawW = srcW * scale
        val drawH = srcH * scale
        val photoLeft = leftMarginW + (availW - drawW) / 2f
        val photoTop = topPad + (availH - drawH) / 2f
        val photoRect = RectF(photoLeft, photoTop, photoLeft + drawW, photoTop + drawH)

        // Subtle photo frame shadow & border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5E7EB")
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        canvas.drawBitmap(sourcePage, null, photoRect, Paint(Paint.FILTER_BITMAP_FLAG))
        canvas.drawRect(photoRect, borderPaint)

        // Top-left dark "Page X" pill badge
        val pillLabel = "Page $pageNumber"
        val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = boldTf
        }
        val pillTextW = pillTextPaint.measureText(pillLabel)
        val pillRect = RectF(26f, 22f, 26f + pillTextW + 38f, 64f)
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PILL_NAVY }
        canvas.drawRoundRect(pillRect, 22f, 22f, pillPaint)
        canvas.drawText(pillLabel, pillRect.left + 19f, pillRect.top + 29f, pillTextPaint)

        // Draw left & right margin annotations with vertical collision avoidance
        val leftAnns = pageAnns.filter { it.side.equals("LEFT", ignoreCase = true) }.sortedBy { it.yStartPct }
        val rightAnns = pageAnns.filter { !it.side.equals("LEFT", ignoreCase = true) }.sortedBy { it.yStartPct }

        drawMarginColumn(
            canvas = canvas,
            anns = leftAnns,
            isLeftSide = true,
            columnLeft = 18f,
            columnWidth = (photoRect.left - 44f).coerceAtLeast(160f).roundToInt(),
            photoRect = photoRect,
            regularTf = tf,
            boldTf = boldTf
        )
        drawMarginColumn(
            canvas = canvas,
            anns = rightAnns,
            isLeftSide = false,
            columnLeft = photoRect.right + 26f,
            columnWidth = (SHEET_W - photoRect.right - 44f).coerceAtLeast(160f).roundToInt(),
            photoRect = photoRect,
            regularTf = tf,
            boldTf = boldTf
        )

        return out
    }

    private fun drawMarginColumn(
        canvas: Canvas,
        anns: List<PageAnnotation>,
        isLeftSide: Boolean,
        columnLeft: Float,
        columnWidth: Int,
        photoRect: RectF,
        regularTf: Typeface,
        boldTf: Typeface
    ) {
        if (anns.isEmpty() || columnWidth < 110) return

        var cursorBottomY = photoRect.top
        val maxY = SHEET_H - 36f

        anns.forEach { ann ->
            val ink = annotationInkColor(ann.type)
            val anchorYStart = photoRect.top + photoRect.height() * ann.yStartPct.coerceIn(0.04f, 0.88f)
            val anchorYEnd = photoRect.top + photoRect.height() * ann.yEndPct.coerceIn(ann.yStartPct + 0.04f, 0.96f)

            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                textSize = 18f
                typeface = boldTf
            }
            val commentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                textSize = 17f
                typeface = regularTf
            }

            val prefix = when (ann.type.uppercase()) {
                "STRENGTH" -> "✓ "
                "FACT_CHECK" -> "⚠ "
                "WEAKNESS" -> "✗ "
                else -> "→ "
            }
            val labelText = (prefix + ann.label.ifBlank { "Note" }).trim()
            val labelLayout = StaticLayout.Builder
                .obtain(labelText, 0, labelText.length, labelPaint, columnWidth - 16)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.05f)
                .build()

            val commentLayout = StaticLayout.Builder
                .obtain(ann.comment, 0, ann.comment.length, commentPaint, columnWidth - 16)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.12f)
                .build()

            val boxHeight = labelLayout.height + commentLayout.height + 22f
            val boxTop = max(anchorYStart - 6f, cursorBottomY + 14f)
                .coerceAtMost((maxY - boxHeight).coerceAtLeast(photoRect.top))
            val boxBottom = boxTop + boxHeight

            // Soft tinted callout backdrop
            val bgColor = when (ann.type.uppercase()) {
                "STRENGTH" -> Color.argb(26, 30, 122, 70)
                "FACT_CHECK" -> Color.argb(28, 180, 83, 9)
                else -> Color.argb(22, 198, 40, 40)
            }
            val boxRect = RectF(columnLeft, boxTop, columnLeft + columnWidth, boxBottom)
            canvas.drawRoundRect(boxRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor })

            // Red-pen bracket along the sheet edge & leader line to callout box
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ink
                strokeWidth = 2.6f
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            val edgeX = if (isLeftSide) photoRect.left - 3f else photoRect.right + 3f
            val bracketX = if (isLeftSide) photoRect.left - 12f else photoRect.right + 12f
            val boxEdgeX = if (isLeftSide) boxRect.right else boxRect.left
            val midAnchorY = ((anchorYStart + anchorYEnd) / 2f).coerceIn(photoRect.top + 8f, photoRect.bottom - 8f)
            val midBoxY = (boxTop + boxBottom) / 2f

            val bracketPath = Path().apply {
                moveTo(edgeX, anchorYStart)
                lineTo(bracketX, anchorYStart)
                lineTo(bracketX, anchorYEnd.coerceAtMost(photoRect.bottom - 4f))
                lineTo(edgeX, anchorYEnd.coerceAtMost(photoRect.bottom - 4f))
            }
            canvas.drawPath(bracketPath, linePaint)
            canvas.drawLine(bracketX, midAnchorY, boxEdgeX, midBoxY, linePaint)
            canvas.drawCircle(edgeX, anchorYStart, 4f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink })

            // Draw label + comment
            canvas.save()
            canvas.translate(boxRect.left + 8f, boxRect.top + 8f)
            labelLayout.draw(canvas)
            canvas.translate(0f, labelLayout.height + 4f)
            commentLayout.draw(canvas)
            canvas.restore()

            cursorBottomY = boxBottom
        }
    }

    /**
     * For typed answers (no uploaded photo), renders a crisp ruled answer sheet with red-ink
     * inline margin comments so Evaluated Copy viewer & PDF export stay rich and consistent.
     */
    fun renderTypedAnswerSheetBitmap(
        context: Context,
        record: MainsEvaluationRecord
    ): Bitmap {
        val out = Bitmap.createBitmap(SHEET_W, SHEET_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val tf = resolveTypeface(context, record.answerText + record.summaryVerdict, record.resolvedLanguageCode())
        val boldTf = Typeface.create(tf, Typeface.BOLD)

        // Subtle ruled lines
        val rulePaint = Paint().apply {
            color = Color.parseColor("#EEF2F7")
            strokeWidth = 1.5f
        }
        var y = 130f
        while (y < SHEET_H - 60f) {
            canvas.drawLine(64f, y, SHEET_W - 310f, y, rulePaint)
            y += 42f
        }
        // Left margin red vertical double rule
        val marginPaint = Paint().apply {
            color = Color.parseColor("#F3C2C2")
            strokeWidth = 2f
        }
        canvas.drawLine(56f, 88f, 56f, SHEET_H - 48f, marginPaint)

        // Header pill
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PILL_NAVY }
        val pillRect = RectF(28f, 24f, 220f, 66f)
        canvas.drawRoundRect(pillRect, 22f, 22f, pillPaint)
        canvas.drawText(
            "Typed Answer",
            48f,
            52f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 22f
                typeface = boldTf
            }
        )

        // Body text
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_DARK
            textSize = 22f
            typeface = tf
        }
        val bodyContent = record.answerText.ifBlank { "—" }.take(2600)
        val bodyWidth = SHEET_W - 390
        val bodyLayout = StaticLayout.Builder
            .obtain(bodyContent, 0, bodyContent.length, textPaint, bodyWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1.15f)
            .build()

        canvas.save()
        canvas.translate(72f, 100f)
        canvas.clipRect(0, 0, bodyWidth, SHEET_H - 150)
        bodyLayout.draw(canvas)
        canvas.restore()

        // Convert inline annotations into clean right-margin red-ink notes
        val inlineAnns = MainsScoringMath.decodeAnnotations(record.annotationsJson)
        val mapped = inlineAnns.take(5).mapIndexed { idx, ann ->
            val yStart = (0.08f + idx * 0.17f).coerceAtMost(0.80f)
            PageAnnotation(
                pageNumber = 1,
                side = "RIGHT",
                yStartPct = yStart,
                yEndPct = (yStart + 0.10f).coerceAtMost(0.94f),
                type = ann.type,
                label = when (ann.type.uppercase()) {
                    "STRENGTH" -> "Good"
                    "FACT_CHECK" -> "Verify"
                    "WEAKNESS" -> "Gap"
                    else -> "Improve"
                },
                comment = ann.comment
            )
        }
        val fakeRect = RectF(64f, 96f, SHEET_W - 300f, SHEET_H - 60f)
        drawMarginColumn(
            canvas = canvas,
            anns = mapped,
            isLeftSide = false,
            columnLeft = fakeRect.right + 20f,
            columnWidth = 260,
            photoRect = fakeRect,
            regularTf = tf,
            boldTf = boldTf
        )

        return out
    }

    /**
     * Renders the pastel ANSWER ANALYSIS infographic poster matching the reference screenshot
     * so PDF exports and full-screen zoom look clean, structured, and readable in Gujarati/Hindi/English.
     */
    fun renderAnswerAnalysisBitmap(
        context: Context,
        record: MainsEvaluationRecord
    ): Bitmap {
        val out = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val langCode = record.resolvedLanguageCode()
        val labels = labelsForLanguage(langCode)
        val summary = MainsScoringMath.decodeAnalysisSummary(
            record.analysisJson,
            MainsScoringMath.buildDefaultAnalysisSummary(record)
        )
        val tf = resolveTypeface(context, record.questionText + record.summaryVerdict + labels.title, langCode)
        val boldTf = Typeface.create(tf, Typeface.BOLD)

        // Outer soft frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5E7EB")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(RectF(24f, 24f, 1056f, 1416f), 28f, 28f, framePaint)

        // Title
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_DARK
            textSize = 36f
            typeface = boldTf
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(labels.title, 540f, 92f, titlePaint)

        // Question line
        val qPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_MUTED
            textSize = 21f
            typeface = tf
        }
        val qShort = record.questionText.take(150)
        val qLayout = StaticLayout.Builder
            .obtain(qShort, 0, qShort.length, qPaint, 790)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(70f, 114f)
        qLayout.draw(canvas)
        canvas.restore()

        // Circular Red Score Stamp (Top-right like reference)
        val stampCx = 948f
        val stampCy = 112f
        canvas.drawCircle(
            stampCx, stampCy, 66f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF2F2") }
        )
        canvas.drawCircle(
            stampCx, stampCy, 66f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_RED
                style = Paint.Style.STROKE
                strokeWidth = 4f
            }
        )
        canvas.drawText(
            MainsScoringMath.formatMark(record.scaledMarks),
            stampCx,
            stampCy + 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_RED
                textSize = 32f
                typeface = boldTf
                textAlign = Paint.Align.CENTER
            }
        )
        canvas.drawLine(stampCx - 38f, stampCy + 14f, stampCx + 38f, stampCy + 14f, Paint().apply {
            color = INK_RED
            strokeWidth = 2.5f
        })
        canvas.drawText(
            MainsScoringMath.formatMark(record.maxMarks),
            stampCx,
            stampCy + 42f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_RED
                textSize = 22f
                typeface = boldTf
                textAlign = Paint.Align.CENTER
            }
        )

        // 3 Pastel Summary Boxes Row
        val rowTop = 210f
        val rowBottom = 560f
        val boxGap = 18f
        val boxW = (1080f - 104f - boxGap * 2) / 3f

        drawPastelBulletBox(
            canvas, RectF(52f, rowTop, 52f + boxW, rowBottom),
            bg = Color.parseColor("#EAF8EF"),
            accent = INK_GREEN,
            header = labels.strengths,
            items = summary.strengthsHighlights.ifEmpty { record.strengths.take(3) },
            bulletSymbol = "✓",
            regularTf = tf,
            boldTf = boldTf
        )
        drawPastelBulletBox(
            canvas, RectF(52f + boxW + boxGap, rowTop, 52f + boxW * 2 + boxGap, rowBottom),
            bg = Color.parseColor("#FDECEF"),
            accent = INK_RED,
            header = labels.weaknesses,
            items = summary.weaknessesHighlights.ifEmpty { record.gaps.take(3) },
            bulletSymbol = "✗",
            regularTf = tf,
            boldTf = boldTf
        )
        drawPastelBulletBox(
            canvas, RectF(52f + (boxW + boxGap) * 2, rowTop, 1028f, rowBottom),
            bg = Color.parseColor("#EBF4FE"),
            accent = Color.parseColor("#1D4ED8"),
            header = labels.valueAddition,
            items = summary.valueAdditions.ifEmpty { record.keywordsMissing.take(3) },
            bulletSymbol = "+",
            regularTf = tf,
            boldTf = boldTf
        )

        // Middle 2-Column Area: Detailed Analysis (left) & Suggestions (right)
        val midTop = 592f
        val midBottom = 1190f
        val leftRect = RectF(52f, midTop, 620f, midBottom)
        val rightRect = RectF(642f, midTop, 1028f, midBottom)

        val panelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val panelStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        canvas.drawRoundRect(leftRect, 20f, 20f, panelBg)
        canvas.drawRoundRect(leftRect, 20f, 20f, panelStroke)
        canvas.drawRoundRect(rightRect, 20f, 20f, panelBg)
        canvas.drawRoundRect(rightRect, 20f, 20f, panelStroke)

        canvas.drawText(
            labels.detailedAnalysis,
            leftRect.left + 26f,
            leftRect.top + 48f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_DARK
                textSize = 25f
                typeface = boldTf
            }
        )

        // Slider bars: Word Limit, Structure & Flow, Relevance
        val wordCount = record.resolvedWordCount()
        val wordRatio = (wordCount.toFloat() / max(1, record.wordLimit).toFloat()).coerceIn(0f, 1.3f) / 1.3f
        val wordStatusLabel = when (summary.wordLimitStatus) {
            "EXCEEDED" -> "${labels.exceeded} ($wordCount/${record.wordLimit})"
            "UNDER" -> "${labels.underLimit} ($wordCount/${record.wordLimit})"
            else -> "${labels.optimal} ($wordCount/${record.wordLimit})"
        }
        val wordColor = when (summary.wordLimitStatus) {
            "EXCEEDED" -> INK_RED
            "UNDER" -> INK_AMBER
            else -> INK_GREEN
        }
        drawMeterRow(canvas, leftRect.left + 26f, leftRect.top + 96f, 516f, labels.wordLimit, wordStatusLabel, wordRatio, wordColor, tf, boldTf)
        drawMeterRow(canvas, leftRect.left + 26f, leftRect.top + 186f, 516f, labels.presentation, "${summary.presentationRating}%", summary.presentationRating / 100f, Color.parseColor("#0D736B"), tf, boldTf)
        drawMeterRow(canvas, leftRect.left + 26f, leftRect.top + 276f, 516f, labels.relevance, "${summary.relevanceRating}%", summary.relevanceRating / 100f, Color.parseColor("#1D4ED8"), tf, boldTf)

        // Checklist ticks
        val checks = listOf(
            labels.checklistIntro to summary.hasIntroduction,
            labels.checklistHeadings to summary.hasSubheadings,
            labels.checklistData to summary.hasDataOrArticles,
            labels.checklistExamples to summary.hasExamplesOrDiagrams,
            labels.checklistConclusion to summary.hasConclusion
        )
        var cy = leftRect.top + 388f
        checks.forEach { (itemLabel, ok) ->
            val iconColor = if (ok) INK_GREEN else INK_RED
            val symbol = if (ok) "✓" else "✗"
            canvas.drawCircle(leftRect.left + 40f, cy - 7f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (ok) Color.parseColor("#DCFCE7") else Color.parseColor("#FEE2E2")
            })
            canvas.drawText(symbol, leftRect.left + 33f, cy, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = iconColor
                textSize = 18f
                typeface = boldTf
            })
            canvas.drawText(itemLabel, leftRect.left + 68f, cy, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_DARK
                textSize = 20f
                typeface = tf
            })
            cy += 42f
        }

        // Suggestions panel (right column)
        drawPastelBulletBox(
            canvas = canvas,
            rect = rightRect,
            bg = Color.TRANSPARENT,
            accent = Color.parseColor("#0D736B"),
            header = labels.suggestions,
            items = summary.suggestions.ifEmpty { record.topImprovements.take(4) },
            bulletSymbol = "•",
            regularTf = tf,
            boldTf = boldTf,
            drawBackground = false,
            textSizePx = 19f
        )

        // Bottom Final Verdict strip
        val bottomRect = RectF(52f, 1220f, 1028f, 1384f)
        canvas.drawRoundRect(bottomRect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FAF6EE") })
        canvas.drawRoundRect(bottomRect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E5DAC5")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        })
        canvas.drawText(
            labels.finalVerdict,
            bottomRect.left + 26f,
            bottomRect.top + 42f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#9C4A12")
                textSize = 22f
                typeface = boldTf
            }
        )
        val verdictText = summary.finalVerdict.ifBlank { record.summaryVerdict.ifBlank { "Keep refining structure, depth, and conciseness." } }
        val vPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_DARK
            textSize = 19f
            typeface = tf
        }
        val vLayout = StaticLayout.Builder
            .obtain(verdictText, 0, verdictText.length, vPaint, (bottomRect.width() - 52f).roundToInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(4)
            .build()
        canvas.save()
        canvas.translate(bottomRect.left + 26f, bottomRect.top + 56f)
        vLayout.draw(canvas)
        canvas.restore()

        return out
    }

    private fun drawPastelBulletBox(
        canvas: Canvas,
        rect: RectF,
        bg: Int,
        accent: Int,
        header: String,
        items: List<String>,
        bulletSymbol: String,
        regularTf: Typeface,
        boldTf: Typeface,
        drawBackground: Boolean = true,
        textSizePx: Float = 17.5f
    ) {
        if (drawBackground) {
            canvas.drawRoundRect(rect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            canvas.drawRoundRect(rect, 20f, 20f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(65, Color.red(accent), Color.green(accent), Color.blue(accent))
                style = Paint.Style.STROKE
                strokeWidth = 2f
            })
        }
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 22f
            typeface = boldTf
        }
        canvas.drawText(header, rect.left + 20f, rect.top + 42f, headerPaint)

        val itemPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK_DARK
            textSize = textSizePx
            typeface = regularTf
        }
        var curY = rect.top + 62f
        val availW = (rect.width() - 40f).roundToInt().coerceAtLeast(100)
        items.take(5).forEach { raw ->
            if (curY > rect.bottom - 30f) return@forEach
            val lineText = "$bulletSymbol $raw"
            val layout = StaticLayout.Builder
                .obtain(lineText, 0, lineText.length, itemPaint, availW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.12f)
                .build()
            if (curY + layout.height <= rect.bottom - 14f) {
                canvas.save()
                canvas.translate(rect.left + 20f, curY)
                layout.draw(canvas)
                canvas.restore()
                curY += layout.height + 12f
            }
        }
    }

    private fun drawMeterRow(
        canvas: Canvas,
        left: Float,
        top: Float,
        width: Float,
        label: String,
        valueText: String,
        ratio: Float,
        barColor: Int,
        regularTf: Typeface,
        boldTf: Typeface
    ) {
        canvas.drawText(
            label,
            left,
            top,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK_DARK
                textSize = 20f
                typeface = boldTf
            }
        )
        canvas.drawText(
            valueText,
            left + width,
            top,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = barColor
                textSize = 18f
                typeface = regularTf
                textAlign = Paint.Align.RIGHT
            }
        )
        val trackTop = top + 16f
        val trackRect = RectF(left, trackTop, left + width, trackTop + 16f)
        canvas.drawRoundRect(trackRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") })
        val fillW = (width * ratio.coerceIn(0f, 1f)).coerceAtLeast(16f)
        canvas.drawRoundRect(
            RectF(left, trackTop, left + fillW, trackTop + 16f),
            8f,
            8f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = barColor }
        )
    }
}
