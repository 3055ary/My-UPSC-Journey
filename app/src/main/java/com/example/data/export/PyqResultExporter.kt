package com.example.data.export

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.db.PracticeSessionEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.UserQuestionResponseEntity
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ExportedResultSummary(
    val title: String,
    val totalQuestions: Int,
    val attempted: Int,
    val correct: Int,
    val incorrect: Int,
    val unattempted: Int,
    val marksObtained: Double,
    val maxMarks: Double,
    val accuracyPercent: Double,
    val durationSeconds: Long,
    val subjectBreakdown: List<Triple<String, Int, Int>>, // Subject, Correct, Total
    val weakAreas: List<String>,
    val questionLines: List<String>
)

object PyqResultExporter {
    private const val EXPORT_DIR = "exports"

    private fun ensureExportDir(context: Context): File {
        val dir = File(context.filesDir, EXPORT_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun buildSummaryFromPractice(
        title: String,
        questions: List<PyqQuestionEntity>,
        selectedOptions: Map<Long, String>,
        durationSeconds: Long,
        subjects: List<SubjectEntity>,
        negativeMarkingEnabled: Boolean = true
    ): ExportedResultSummary {
        var attempted = 0
        var correct = 0
        var incorrect = 0
        val subjMap = subjects.associateBy { it.id }
        val subjStats = mutableMapOf<String, Pair<Int, Int>>() // name -> (correct, total)
        val lines = mutableListOf<String>()

        questions.forEachIndexed { idx, q ->
            val sel = selectedOptions[q.id].orEmpty()
            val sName = subjMap[q.subjectId]?.name ?: "General"
            val prev = subjStats[sName] ?: (0 to 0)
            var isRight = false
            if (sel.isNotBlank()) {
                attempted++
                if (q.correctOption.isNotBlank()) {
                    if (sel.equals(q.correctOption, ignoreCase = true)) {
                        correct++
                        isRight = true
                    } else {
                        incorrect++
                    }
                }
            }
            subjStats[sName] = (prev.first + if (isRight) 1 else 0) to (prev.second + 1)
            val statusStr = when {
                sel.isBlank() -> "Skip"
                q.correctOption.isBlank() -> "Sel: $sel (Unverified)"
                isRight -> "Correct ($sel)"
                else -> "Wrong ($sel != ${q.correctOption})"
            }
            val previewText = q.questionText.ifBlank { "[ફોટો પ્રશ્ન]" }.take(65).replace('\n', ' ')
            lines.add("Q${idx + 1}: $previewText -> $statusStr")
        }

        val breakdown = subjStats.map { (name, pair) -> Triple(name, pair.first, pair.second) }
            .sortedByDescending { it.third }
        val weak = breakdown.filter { it.third > 0 && (it.second.toDouble() / it.third) < 0.5 }
            .map { "${it.first} (${it.second}/${it.third})" }

        val marks = if (negativeMarkingEnabled) {
            (correct * 2.0) - (incorrect * (2.0 / 3.0))
        } else {
            correct * 2.0
        }
        val maxMarks = questions.size * 2.0
        val acc = if (attempted > 0) (correct.toDouble() / attempted) * 100.0 else 0.0

        return ExportedResultSummary(
            title = title,
            totalQuestions = questions.size,
            attempted = attempted,
            correct = correct,
            incorrect = incorrect,
            unattempted = (questions.size - attempted).coerceAtLeast(0),
            marksObtained = marks,
            maxMarks = maxMarks,
            accuracyPercent = acc,
            durationSeconds = durationSeconds,
            subjectBreakdown = breakdown,
            weakAreas = weak,
            questionLines = lines
        )
    }

    fun exportResultPdf(context: Context, summary: ExportedResultSummary): File {
        val outFile = File(ensureExportDir(context), "pyq_result_${System.currentTimeMillis()}.pdf")
        val doc = PdfDocument()
        try {
            val pageW = 595
            val pageH = 842
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
            var canvas = page.canvas

            val bgPaint = Paint().apply { color = Color.parseColor("#271746") }
            val cardPaint = Paint().apply { color = Color.parseColor("#38245F") }
            val accentPaint = Paint().apply { color = Color.parseColor("#9255F5") }
            val headerPaint = Paint().apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val titlePaint = Paint().apply {
                color = Color.parseColor("#D5C6EE")
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                isAntiAlias = true
            }
            val bodyPaint = Paint().apply {
                color = Color.WHITE
                textSize = 11.5f
                isAntiAlias = true
            }
            val mutedPaint = Paint().apply {
                color = Color.parseColor("#B58AFF")
                textSize = 11f
                isAntiAlias = true
            }

            fun drawPageBg(c: Canvas) {
                c.drawRect(0f, 0f, pageW.toFloat(), pageH.toFloat(), bgPaint)
            }

            drawPageBg(canvas)
            var y = 44f
            canvas.drawRoundRect(RectF(28f, 24f, pageW - 28f, 110f), 18f, 18f, cardPaint)
            canvas.drawText("MY UPSC JOURNEY – PYQ TEST RESULT", 44f, 54f, headerPaint)
            val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
            canvas.drawText("${summary.title}  |  $dateStr", 44f, 82f, mutedPaint)

            y = 132f
            canvas.drawRoundRect(RectF(28f, y, pageW - 28f, y + 90f), 16f, 16f, cardPaint)
            canvas.drawText(
                String.format(Locale.US, "Score: %.2f / %.1f   |   Accuracy: %.1f%%", summary.marksObtained, summary.maxMarks, summary.accuracyPercent),
                44f, y + 32f, headerPaint.apply { textSize = 16f }
            )
            canvas.drawText(
                "Total: ${summary.totalQuestions}   Correct: ${summary.correct}   Wrong: ${summary.incorrect}   Skipped: ${summary.unattempted}   Time: ${summary.durationSeconds / 60}m ${summary.durationSeconds % 60}s",
                44f, y + 62f, bodyPaint
            )

            y += 116f
            canvas.drawText("Subject-wise Analysis", 32f, y, titlePaint)
            y += 20f
            summary.subjectBreakdown.forEach { (subj, corr, tot) ->
                canvas.drawText("• $subj: $corr / $tot correct", 40f, y, bodyPaint)
                y += 18f
            }

            if (summary.weakAreas.isNotEmpty()) {
                y += 10f
                canvas.drawText("Weak Areas (<50%): ${summary.weakAreas.joinToString(", ")}", 32f, y, mutedPaint)
                y += 22f
            } else {
                y += 10f
            }

            canvas.drawLine(28f, y, pageW - 28f, y, accentPaint)
            y += 22f
            canvas.drawText("Question-wise Summary", 32f, y, titlePaint)
            y += 20f

            summary.questionLines.forEach { qLine ->
                if (y > pageH - 45f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    canvas = page.canvas
                    drawPageBg(canvas)
                    y = 44f
                }
                canvas.drawText(qLine.take(86), 34f, y, bodyPaint)
                y += 17f
            }

            doc.finishPage(page)
            FileOutputStream(outFile).use { fos -> doc.writeTo(fos) }
            return outFile
        } catch (_: Throwable) {
            // Fallback using PDFBox when native android.graphics.pdf.PdfDocument is unavailable (e.g. headless JVM/Robolectric)
            return exportResultPdfWithPdfBox(context, outFile, summary)
        } finally {
            runCatching { doc.close() }
        }
    }

    private fun exportResultPdfWithPdfBox(context: Context, outFile: File, summary: ExportedResultSummary): File {
        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
        fun asciiSafe(s: String): String = s.map { ch ->
            if (ch.code in 32..126) ch else ' '
        }.joinToString("").replace(Regex("\\s+"), " ").trim()

        PDDocument().use { pdf ->
            val page = PDPage(PDRectangle.A4)
            pdf.addPage(page)
            PDPageContentStream(pdf, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                cs.newLineAtOffset(40f, 780f)
                cs.showText(asciiSafe("MY UPSC JOURNEY - PYQ TEST RESULT: ${summary.title}"))
                cs.setFont(PDType1Font.HELVETICA, 11f)
                cs.newLineAtOffset(0f, -24f)
                cs.showText(
                    asciiSafe(
                        String.format(
                            Locale.US,
                            "Score: %.2f / %.1f | Accuracy: %.1f%% | Correct: %d | Wrong: %d | Skip: %d",
                            summary.marksObtained, summary.maxMarks, summary.accuracyPercent,
                            summary.correct, summary.incorrect, summary.unattempted
                        )
                    )
                )
                summary.subjectBreakdown.take(10).forEach { (subj, corr, tot) ->
                    cs.newLineAtOffset(0f, -18f)
                    cs.showText(asciiSafe("- $subj: $corr / $tot correct"))
                }
                summary.questionLines.take(25).forEach { line ->
                    cs.newLineAtOffset(0f, -16f)
                    cs.showText(asciiSafe(line.take(82)))
                }
                cs.endText()
            }
            pdf.save(outFile)
        }
        return outFile
    }

    fun exportResultImage(context: Context, summary: ExportedResultSummary): File {
        val w = 1080
        val h = 1380
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint().apply { color = Color.parseColor("#271746") }
        val cardPaint = Paint().apply { color = Color.parseColor("#38245F") }
        val pillPaint = Paint().apply { color = Color.parseColor("#7438D1") }
        val lavenderCardPaint = Paint().apply { color = Color.parseColor("#EEE9FF") }

        val whiteTitle = Paint().apply {
            color = Color.WHITE
            textSize = 44f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.parseColor("#D5C6EE")
            textSize = 28f
            isAntiAlias = true
        }
        val darkPurpleHeading = Paint().apply {
            color = Color.parseColor("#38245F")
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val darkPurpleBody = Paint().apply {
            color = Color.parseColor("#5A3D8A")
            textSize = 27f
            isAntiAlias = true
        }

        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        // Header banner
        canvas.drawRoundRect(RectF(48f, 52f, w - 48f, 240f), 32f, 32f, cardPaint)
        canvas.drawText("MY UPSC JOURNEY", 84f, 122f, whiteTitle)
        canvas.drawText(summary.title.take(38), 84f, 174f, subPaint)
        canvas.drawRoundRect(RectF(w - 310f, 84f, w - 76f, 148f), 32f, 32f, pillPaint)
        canvas.drawText(
            String.format(Locale.US, "%.1f%% ACC", summary.accuracyPercent),
            w - 282f, 127f, whiteTitle.apply { textSize = 30f }
        )

        // Main score card (Lavender)
        canvas.drawRoundRect(RectF(48f, 276f, w - 48f, 520f), 32f, 32f, lavenderCardPaint)
        canvas.drawText(
            String.format(Locale.US, "Score: %.2f / %.1f", summary.marksObtained, summary.maxMarks),
            84f, 354f, darkPurpleHeading
        )
        canvas.drawText(
            "Correct: ${summary.correct}   •   Wrong: ${summary.incorrect}   •   Skipped: ${summary.unattempted}",
            84f, 418f, darkPurpleBody
        )
        canvas.drawText(
            "Total Questions: ${summary.totalQuestions}   •   Duration: ${summary.durationSeconds / 60}m ${summary.durationSeconds % 60}s",
            84f, 470f, darkPurpleBody
        )

        // Subject breakdown card
        canvas.drawRoundRect(RectF(48f, 556f, w - 48f, 1080f), 32f, 32f, cardPaint)
        canvas.drawText("Subject-wise Analysis", 84f, 626f, whiteTitle.apply { textSize = 34f })
        var y = 690f
        summary.subjectBreakdown.take(8).forEach { (subj, corr, tot) ->
            canvas.drawText("• $subj : $corr / $tot", 90f, y, subPaint)
            y += 46f
        }

        // Weak areas card
        canvas.drawRoundRect(RectF(48f, 1116f, w - 48f, 1320f), 32f, 32f, cardPaint)
        canvas.drawText("Weak Areas (<50%)", 84f, 1184f, whiteTitle.apply { textSize = 32f })
        val weakText = if (summary.weakAreas.isEmpty()) "Great! No weak subject under 50%." else summary.weakAreas.joinToString(" • ")
        canvas.drawText(weakText.take(64), 84f, 1244f, subPaint)

        val outFile = File(ensureExportDir(context), "pyq_result_${System.currentTimeMillis()}.png")
        FileOutputStream(outFile).use { fos -> bmp.compress(Bitmap.CompressFormat.PNG, 95, fos) }
        bmp.recycle()
        return outFile
    }

    fun buildShareIntent(context: Context, file: File, mimeType: String, title: String): Intent {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
