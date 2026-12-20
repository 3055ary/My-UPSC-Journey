package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.translator.DocumentTranslationRecord
import com.example.data.translator.SourcePdfVisualExtractor
import com.example.data.translator.TRANSLATED_PDF_GENERATOR_VERSION
import com.example.data.translator.TranslatedPdfExporter
import com.example.data.translator.TranslatedPdfValidator
import com.example.data.translator.TranslatedPageBlock
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Real Android PdfDocument/PdfRenderer validation; not a Robolectric substitute. */
@RunWith(AndroidJUnit4::class)
class TranslatedPdfDeviceValidationTest {

    @Test
    fun exportedPdfWithPaintedMapIsRenderedAndValidatedOnDevice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(context.applicationContext)
        val outputDir = File(context.filesDir, "pdf_device_validation/map").apply { deleteRecursively(); mkdirs() }
        try {
            val sourceFile = File(outputDir, "source_with_map.pdf")
            createSourcePdfWithMap(sourceFile)

            val recordId = "device_pdf_validation"
            val assets = PDDocument.load(sourceFile).use { document ->
                SourcePdfVisualExtractor.extract(context, document, 1, recordId)
            }
            val block = TranslatedPageBlock(
                pageNumber = 1,
                sourceText = "World War I began in 1914.\nMap 1914",
                translatedText = "પ્રથમ વિશ્વયુદ્ધ 1914 માં શરૂ થયું.\nનકશો 1914",
                sourceWidth = 595f,
                sourceHeight = 842f,
                printedPageNumber = "1"
            )
            val record = DocumentTranslationRecord(
                id = recordId,
                title = "Device PDF validation",
                sourceType = "PDF",
                pages = listOf(block),
                pageVisualAssets = assets,
                pageVisualPaths = assets.firstOrNull()?.let { mapOf(1 to it.path) }.orEmpty(),
                expectedPageNumbers = listOf(1),
                pdfGeneratorVersion = TRANSLATED_PDF_GENERATOR_VERSION
            )
            val exported = File(outputDir, "translated_with_map.pdf")
            TranslatedPdfExporter.exportTranslatedPdfToFile(
                context = context,
                record = record,
                targetFile = exported,
                validateOutput = false
            ).getOrThrow()
            val report = TranslatedPdfValidator.validateGeneratedPdf(
                context = context,
                file = exported,
                record = record,
                requireVisualValidation = true
            )
            writeReport(outputDir, report, assets.size)
            renderPages(exported, outputDir)

            assertTrue(
                "The painted map was not extracted as a meaningful visual: $assets",
                assets.any { !it.backgroundCandidate && !it.decorative }
            )
            assertTrue(report.summary(), report.isValid)
        } catch (error: Throwable) {
            File(outputDir, "failure.txt").writeText(error.stackTraceToString())
            throw error
        }
    }

    @Test
    fun multiPageTableKeepsRowsAndDoesNotLeaveHeaderOnlyPages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        PDFBoxResourceLoader.init(context.applicationContext)
        val outputDir = File(context.filesDir, "pdf_device_validation/table").apply { deleteRecursively(); mkdirs() }
        try {
            val table = buildString {
                append("| Event | Description |\n| --- | --- |\n")
                for (row in 1..30) {
                    val marker = "ROW${row.toString().padStart(2, '0')}"
                    val description = "Detailed historical context and source details for $marker. ".repeat(5)
                    append("| $marker | $description |\n")
                }
            }
            val block = TranslatedPageBlock(
                pageNumber = 1,
                sourceText = "",
                translatedText = table,
                sourceWidth = 595f,
                sourceHeight = 842f,
                printedPageNumber = "1"
            )
            val record = DocumentTranslationRecord(
                id = "device_table_validation",
                title = "Device table validation",
                sourceType = "PDF",
                pages = listOf(block),
                expectedPageNumbers = listOf(1),
                pdfGeneratorVersion = TRANSLATED_PDF_GENERATOR_VERSION
            )
            val exported = File(outputDir, "translated_table.pdf")
            TranslatedPdfExporter.exportTranslatedPdfToFile(
                context = context,
                record = record,
                targetFile = exported,
                validateOutput = false
            ).getOrThrow()
            val report = TranslatedPdfValidator.validateGeneratedPdf(
                context = context,
                file = exported,
                record = record,
                requireVisualValidation = true
            )
            writeReport(outputDir, report, assetCount = 0, fileName = "table_report.json")
            renderPages(exported, outputDir, prefix = "table_page")

            val extractedPages = PDDocument.load(exported).use { document ->
                (1..document.numberOfPages).map { pageNumber ->
                    PDFTextStripper().apply {
                        startPage = pageNumber
                        endPage = pageNumber
                        sortByPosition = true
                    }.getText(document).orEmpty()
                }
            }
            val allText = extractedPages.joinToString("\n")
            for (row in 1..30) {
                val marker = "ROW${row.toString().padStart(2, '0')}"
                assertTrue("Missing table row $marker", allText.contains(marker))
            }
            val headerOnlyPages = extractedPages.filter {
                it.contains("Event") && !it.contains("ROW")
            }
            assertTrue("Header-only table pages: $headerOnlyPages", headerOnlyPages.isEmpty())
            assertTrue("Blank pages: ${report.blankPages}", report.blankPages.isEmpty())
            assertTrue("Sparse pages: ${report.sparsePages}", report.sparsePages.isEmpty())
            assertTrue(report.summary(), report.isValid)
        } catch (error: Throwable) {
            File(outputDir, "table_failure.txt").writeText(error.stackTraceToString())
            throw error
        }
    }

    private fun createSourcePdfWithMap(file: File) {
        val document = PdfDocument()
        val bitmap = Bitmap.createBitmap(360, 190, Bitmap.Config.ARGB_8888)
        try {
            val mapCanvas = Canvas(bitmap)
            mapCanvas.drawColor(Color.rgb(232, 244, 255))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 90, 160)
                strokeWidth = 5f
                style = Paint.Style.STROKE
            }
            mapCanvas.drawRect(18f, 18f, 342f, 172f, paint)
            mapCanvas.drawLine(35f, 145f, 320f, 45f, paint)
            mapCanvas.drawLine(45f, 45f, 315f, 145f, paint)
            val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 50, 90)
                textSize = 25f
                textAlign = Paint.Align.CENTER
            }
            mapCanvas.drawText("MAP 1914", bitmap.width / 2f, 105f, label)

            val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
            val page = document.startPage(pageInfo)
            page.canvas.drawColor(Color.WHITE)
            val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 24f
            }
            page.canvas.drawText("World War I — map fixture", 55f, 75f, title)
            page.canvas.drawBitmap(bitmap, null, RectF(70f, 150f, 525f, 340f), null)
            val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 18f
            }
            page.canvas.drawText("World War I began in 1914.", 55f, 410f, body)
            page.canvas.drawText("Map 1914", 55f, 445f, body)
            document.finishPage(page)
            file.outputStream().use { document.writeTo(it) }
        } finally {
            document.close()
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun writeReport(
        outputDir: File,
        report: com.example.data.translator.TranslatedPdfQualityReport,
        assetCount: Int,
        fileName: String = "report.json"
    ) {
        val json = JSONObject()
            .put("pageCount", report.pageCount)
            .put("extractedCharacters", report.extractedCharacters)
            .put("isValid", report.isValid)
            .put("summary", report.summary())
            .put("visualAssetCount", assetCount)
            .put("generatorVersion", TRANSLATED_PDF_GENERATOR_VERSION)
            .put("blankPages", JSONArray(report.blankPages))
            .put("sparsePages", JSONArray(report.sparsePages))
            .put("missingNumericMarkers", JSONArray(report.missingNumericMarkers))
            .put("errors", JSONArray(report.errors))
            .put("warnings", JSONArray(report.warnings + report.fontWarnings))
        File(outputDir, fileName).writeText(json.toString(2))
    }

    private fun renderPages(file: File, outputDir: File, prefix: String = "page") {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (index in 0 until renderer.pageCount) {
                    val page = renderer.openPage(index)
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    try {
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val pixels = IntArray(bitmap.width * bitmap.height)
                        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                        val nonWhitePixels = pixels.count { it != Color.WHITE }
                        assertTrue("Rendered page ${index + 1} is blank", nonWhitePixels > 0)
                        File(outputDir, "${prefix}_${index + 1}.png").outputStream().use {
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                    } finally {
                        if (!bitmap.isRecycled) bitmap.recycle()
                        page.close()
                    }
                }
            }
        }
    }
}
