package com.example.data.mains

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Generates clean multi-page A4 PDF documents for Smart Notes (supporting Gujarati, Hindi, English)
 * and writes directly to a user-selected SAF URI without storage permissions.
 */
object SmartNotesPdfExporter {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 44f
    private const val CONTENT_WIDTH = (PAGE_WIDTH - MARGIN * 2).toInt()

    internal fun buildFormattedExportText(note: SmartNoteRecord): String {
        val sources = MainsScoringMath.decodeSmartNoteSources(note.sourcesJson)
        val cleanedBody = com.example.data.translator.TranslatedPdfExporter.cleanMarkdownForPdf(note.contentMarkdown)
        return buildString {
            append(note.title)
            append("\n")
            append("Topic: ${note.topic}  |  Language: ${note.language}\n")
            if (note.tags.isNotEmpty()) {
                append("Tags: ${note.tags.joinToString(", ")}\n")
            }
            append("────────────────────────────────────────\n\n")
            append(cleanedBody)
            if (sources.isNotEmpty()) {
                append("\n\n────────── Verified Sources ──────────\n")
                sources.forEachIndexed { i, src ->
                    append("${i + 1}. ${src.title}\n   ${src.url}\n")
                }
            }
        }
    }

    suspend fun exportNoteToUri(
        context: Context,
        note: SmartNoteRecord,
        targetUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val fullBody = buildFormattedExportText(note)
            val bodyTypeface = MainsAnnotatedSheetRenderer.resolveTypeface(context, fullBody, note.language)

            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111827")
                textSize = 11.5f
                typeface = bodyTypeface
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#6B7280")
                textSize = 9.5f
            }

            val layout = StaticLayout.Builder
                .obtain(fullBody, 0, fullBody.length, bodyPaint, CONTENT_WIDTH)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(4f, 1.15f)
                .build()

            val pdf = PdfDocument()
            try {
                val maxContentHeight = PAGE_HEIGHT - MARGIN * 2 - 24f
                var currentLine = 0
                var pageNumber = 1

                while (currentLine < layout.lineCount) {
                    val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                    val page = pdf.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)

                    val startTop = layout.getLineTop(currentLine)
                    var endLine = currentLine
                    while (endLine < layout.lineCount) {
                        val bottom = layout.getLineBottom(endLine)
                        if (bottom - startTop > maxContentHeight && endLine > currentLine) break
                        endLine++
                    }

                    canvas.save()
                    canvas.translate(MARGIN, MARGIN - startTop)
                    canvas.clipRect(0f, startTop.toFloat(), CONTENT_WIDTH.toFloat(), layout.getLineBottom(endLine - 1).toFloat())
                    layout.draw(canvas)
                    canvas.restore()

                    canvas.drawText("My UPSC Journey • Page $pageNumber", MARGIN, PAGE_HEIGHT - 22f, footerPaint)
                    pdf.finishPage(page)

                    currentLine = endLine
                    pageNumber++
                }

                context.contentResolver.openOutputStream(targetUri)?.use { out ->
                    pdf.writeTo(out)
                } ?: throw IllegalStateException("PDF ફાઇલ લખવા માટે આઉટપુટ સ્ટ્રીમ ખૂલી શકી નહીં.")
            } finally {
                pdf.close()
            }
        }
    }
}
