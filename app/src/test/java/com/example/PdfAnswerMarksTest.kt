package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.pyqimport.PdfAnswerMarks
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Answer-key marks (highlight + hand-drawn ink annotations) must be readable
 * and mapped onto the page's own text so Exact Extract can fill correctOption
 * from a ticked/highlighted option sheet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PdfAnswerMarksTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** One Helvetica line at pdf (50, 500), optionally with a highlight over it and/or an ink tick beside it. */
    private fun buildAnswerKeyPdf(withHighlight: Boolean, withInk: Boolean): File {
        PDFBoxResourceLoader.init(context)
        val file = File(context.cacheDir, "answer_key_${withHighlight}_$withInk.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle(400f, 600f))
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 14f)
                cs.newLineAtOffset(50f, 500f)
                cs.showText("The correct answer is option C")
                cs.endText()
            }
            val annots = COSArray()
            if (withHighlight) {
                val highlight = COSDictionary()
                highlight.setName(COSName.SUBTYPE, "Highlight")
                highlight.setItem(COSName.RECT, cosNumbers(48f, 496f, 340f, 516f))
                // PDF quad order: first edge (x1,y1)-(x2,y2), second edge (x3,y3)-(x4,y4).
                highlight.setItem(
                    COSName.QUADPOINTS,
                    cosNumbers(48f, 496f, 340f, 496f, 48f, 516f, 340f, 516f)
                )
                annots.add(highlight)
            }
            if (withInk) {
                val ink = COSDictionary()
                ink.setName(COSName.SUBTYPE, "Ink")
                ink.setItem(COSName.RECT, cosNumbers(345f, 495f, 365f, 525f))
                val stroke = COSArray()
                floatArrayOf(345f, 500f, 355f, 515f, 345f, 525f, 365f, 497f).forEach { v ->
                    stroke.add(COSFloat(v))
                }
                val inkList = COSArray()
                inkList.add(stroke)
                ink.setItem(COSName.INKLIST, inkList)
                annots.add(ink)
            }
            if (annots.size() > 0) page.cosObject.setItem(COSName.ANNOTS, annots)
            doc.save(file)
        }
        return file
    }

    private fun cosNumbers(vararg values: Float): COSArray {
        val array = COSArray()
        values.forEach { array.add(COSFloat(it)) }
        return array
    }

    @Test
    fun highlightIsMappedOntoCoveredPageText() {
        val pdf = buildAnswerKeyPdf(withHighlight = true, withInk = false)
        PDDocument.load(pdf).use { doc ->
            val marks = PdfAnswerMarks.readMarks(doc, 1)
            assertEquals("one highlight mark expected", 1, marks.size)
            assertEquals("HIGHLIGHT", marks[0].kind)
            assertTrue(
                "covered text must include the marked option line, got: ${marks[0].text}",
                marks[0].text.contains("option C")
            )
        }
    }

    @Test
    fun inkTickIsMappedOntoNearestPageLine() {
        val pdf = buildAnswerKeyPdf(withHighlight = false, withInk = true)
        PDDocument.load(pdf).use { doc ->
            val marks = PdfAnswerMarks.readMarks(doc, 1)
            assertEquals("one ink mark expected", 1, marks.size)
            assertEquals("INK", marks[0].kind)
            assertTrue(
                "tick must map onto the line it sits beside, got: ${marks[0].text}",
                marks[0].text.contains("option C")
            )
        }
    }

    @Test
    fun promptBlockIsBuiltOnlyWhenMarksExist() {
        val marked = buildAnswerKeyPdf(withHighlight = true, withInk = true)
        PDDocument.load(marked).use { doc ->
            val block = PdfAnswerMarks.formatForPrompt(doc, 1)
            assertTrue("block header missing", block.contains("[ANSWER MARKS ON THIS PAGE"))
            assertTrue("highlighted line missing from block", block.contains("option C"))
            assertTrue("instruction to fill correctOption missing", block.contains("correctOption"))
        }

        val plain = buildAnswerKeyPdf(withHighlight = false, withInk = false)
        PDDocument.load(plain).use { doc ->
            assertEquals(
                "pages without marks must not get a marks block",
                "",
                PdfAnswerMarks.formatForPrompt(doc, 1)
            )
        }
    }

    @Test
    fun startupGateOpensImmediatelyUnderRobolectric() {
        // The app gate must never block Robolectric tests: UpscApplication flips
        // ready=true synchronously under the "robolectric" fingerprint.
        val app = ApplicationProvider.getApplicationContext<UpscApplication>()
        assertTrue(
            "startup gate must be open under Robolectric",
            app.startupStatus.value.ready
        )
    }
}
