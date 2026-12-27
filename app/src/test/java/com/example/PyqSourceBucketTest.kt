package com.example

import com.example.data.db.NO_SOURCE_BUCKET
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.paperSourceBucket
import com.example.ui.screens.analysisBarRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "સ્રોત પ્રમાણે પ્રશ્નો" must chart the source a question actually shows — and the drawn rows
 * must add up to the header total (the reported screen showed 2970 questions while the
 * percentages were taken from 3940, so nothing matched).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PyqSourceBucketTest {

    private fun q(
        paper: String = "",
        sourcePdfName: String = "",
        sourceBook: String = "",
        sourceChapter: String = "",
        examName: String = "STI",
        questionText: String = "ગુજરાતના લોકજીવનમાં ઈંઢોણીનો ઉપયોગ કેવો છે?",
        explanation: String = "ઈંઢોણી સિંચાઈ માટે વપરાય છે."
    ) = PyqQuestionEntity(
        id = 1L,
        questionText = questionText,
        optionA = "અ",
        optionB = "બ",
        optionC = "ક",
        optionD = "ડ",
        contentHash = "h1",
        examName = examName,
        paper = paper,
        sourcePdfName = sourcePdfName,
        sourceBook = sourceBook,
        sourceChapter = sourceChapter,
        explanation = explanation
    )

    @Test
    fun writtenSourceWins() {
        val bucket = paperSourceBucket(q(sourceBook = "NCERT ભૂગોળ", paper = "STI 2026 • સામાન્ય"))
        assertEquals("NCERT ભૂગોળ", bucket)
        assertEquals("NCERT ભૂગોળ • પ્રકરણ 4", paperSourceBucket(
            q(sourceBook = "NCERT ભૂગોળ", sourceChapter = "પ્રકરણ 4")
        ))
    }

    @Test
    fun importedFileNameIsNeverASource() {
        // The file name is not shown as a question's સોર્સ anywhere, so charting it invented a
        // source for questions whose source is empty.
        val bucket = paperSourceBucket(q(sourcePdfName = "DY.SO. ADV-08.pdf"))
        assertEquals(NO_SOURCE_BUCKET, bucket)
        assertFalse(bucket.contains("DY.SO."))
    }

    @Test
    fun paperLabelIsUsedWhenNoWrittenSource() {
        assertEquals("DY.SO. ADV-08", paperSourceBucket(q(paper = "STI 2026 • DY.SO. ADV-08")))
        // A plain પેપર value that is not just the exam name still counts.
        assertEquals("GPSC 05-2026", paperSourceBucket(q(paper = "GPSC 05-2026", examName = "GPSC")))
    }

    @Test
    fun csatPerQuestionSuffixIsCollapsed() {
        val bucket = paperSourceBucket(
            q(paper = "સામાન્ય • UPSC CSAT 2024 | UPSC CSAT 11 YEARS SOLVED Hindi | Q. 4")
        )
        assertEquals("UPSC CSAT 2024", bucket)
    }

    @Test
    fun examNameAloneIsNotASource() {
        assertEquals(NO_SOURCE_BUCKET, paperSourceBucket(q(paper = "STI", examName = "STI")))
    }

    @Test
    fun emptyEverythingIsTheNoSourceBucket() {
        assertEquals(NO_SOURCE_BUCKET, paperSourceBucket(q()))
        assertTrue(NO_SOURCE_BUCKET.contains("સોર્સ"))
    }

    @Test
    fun drawnRowsAddUpToTheScopeTotal() {
        val rows = listOf("A" to 1970, "B" to 200, "C" to 200, "D" to 200, "E" to 200, "F" to 200, "G" to 970)
        val drawn = analysisBarRows(rows, limit = 6, remainderLabel = "બીજી PDF/બુક")
        assertEquals(7, drawn.size)
        assertEquals("બીજી PDF/બુક", drawn.last().first)
        assertEquals(970, drawn.last().second)
        assertEquals(rows.sumOf { it.second }, drawn.sumOf { it.second })
    }

    @Test
    fun noRemainderRowWhenEverythingFits() {
        val rows = listOf("A" to 5, "B" to 3)
        assertEquals(rows, analysisBarRows(rows, limit = 6))
        assertEquals(rows, analysisBarRows(rows))
        assertTrue(analysisBarRows(emptyList(), limit = 6).isEmpty())
    }

    @Test
    fun remainderOnlyWhenSomethingIsHidden() {
        val rows = listOf("A" to 5, "B" to 3, "C" to 0)
        // Nothing hidden behind the limit has a count → no noise row.
        assertEquals(3, analysisBarRows(rows, limit = 3).size)
        assertEquals(
            listOf("A" to 5, "બીજા" to 3),
            analysisBarRows(rows, limit = 1)
        )
    }
}
