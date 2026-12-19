package com.example

import com.example.data.db.PyqQuestionEntity
import com.example.data.pyqimport.OfflineBulkTextCleaner
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.PyqOptionAndNoiseSanitizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PyqOptionAndNoiseSanitizerTest {

    @Test
    fun repairsExactScreenshotQuestion174IntoFourCleanOptionsWithoutWatermarks() {
        val original = PyqQuestionEntity(
            id = 8L,
            questionText = """
                (174)
                174. प्राचीन भारत के संदर्भ में, निम्नलिखित कथनों पर विचार कीजिए:
                1. स्तूप की संकल्पना मूलतः बौद्ध संकल्पना है।
                2. स्तूप आमतौर पर अवशेषों का निक्षेपागार होता था।
                3. बौद्ध परं परा में स्तूप एक संकल्प अर्पित या स्मारक संरचना होती थी।
                उपर्युक्त में से कितने कथन सही हैं ?
            """.trimIndent(),
            optionA = "केवल एक          (b) केवल दो 61)\nStudy IAS with Dharmendra Jakhar\nKnowledge India Publication (Ki)",
            optionB = "",
            optionC = "सभी तीन          (d) कोई भी नहीं",
            optionD = "",
            correctOption = "B",
            examYear = 2023,
            contentHash = "hash-174"
        )

        val (repaired, stats) = PyqOptionAndNoiseSanitizer.repairEntity(original)
        assertTrue(stats.optionsSplit)
        assertTrue(stats.watermarkCleaned)
        assertTrue(stats.duplicateQuestionNumberCleaned)

        assertEquals("केवल एक", repaired.optionA)
        assertEquals("केवल दो", repaired.optionB)
        assertEquals("सभी तीन", repaired.optionC)
        assertEquals("कोई भी नहीं", repaired.optionD)
        assertEquals("B", repaired.correctOption)
        assertEquals(8L, repaired.id)
        assertEquals("hash-174", repaired.contentHash)
        assertFalse(repaired.optionA.contains("Study IAS"))
        assertFalse(repaired.optionB.contains("61)"))
        assertFalse(repaired.optionB.contains("Knowledge India"))
        assertFalse(repaired.questionText.startsWith("(174)"))
        assertTrue(repaired.questionText.startsWith("174. प्राचीन भारत"))
        assertTrue(repaired.originalText.startsWith("(174)"))
    }

    @Test
    fun stripsSingleLineGluedWatermarksAndPageMarker() {
        val res = PyqOptionAndNoiseSanitizer.sanitize(
            questionText = "Consider the following statements:",
            optionA = "(A) Only one     (b) Only two 61) Study IAS with Dharmendra Jakhar Knowledge India Publication (Ki)",
            optionB = "",
            optionC = "(C) All three    (d) None of these",
            optionD = ""
        )
        assertEquals("Only one", res.optionA)
        assertEquals("Only two", res.optionB)
        assertEquals("All three", res.optionC)
        assertEquals("None of these", res.optionD)
        assertTrue(res.optionsSplit)
        assertTrue(res.watermarkCleaned)
    }

    @Test
    fun rescuesFourOptionsEmbeddedInQuestionStemOrOptionA() {
        val fromOptionA = PyqOptionAndNoiseSanitizer.sanitize(
            questionText = "Which article deals with equality?",
            optionA = "(a) Art 14 (b) Art 15 (c) Art 16 (d) Art 17",
            optionB = "",
            optionC = "",
            optionD = ""
        )
        assertEquals("Art 14", fromOptionA.optionA)
        assertEquals("Art 15", fromOptionA.optionB)
        assertEquals("Art 16", fromOptionA.optionC)
        assertEquals("Art 17", fromOptionA.optionD)

        val fromStem = PyqOptionAndNoiseSanitizer.sanitize(
            questionText = "Capital of Gujarat?\n(A) Ahmedabad (b) Gandhinagar\n(C) Surat (d) Rajkot",
            optionA = "",
            optionB = "",
            optionC = "",
            optionD = ""
        )
        assertEquals("Capital of Gujarat?", fromStem.questionText)
        assertEquals("Ahmedabad", fromStem.optionA)
        assertEquals("Gandhinagar", fromStem.optionB)
        assertEquals("Surat", fromStem.optionC)
        assertEquals("Rajkot", fromStem.optionD)
    }

    @Test
    fun protectsLegitimateProseAndLegalCitationsFromFalseSplitsOrStripping() {
        val res = PyqOptionAndNoiseSanitizer.sanitize(
            questionText = "Note header preserved verbatim\nConsider India's publication of economic survey under Article 21)",
            optionA = "Both (a) and (b) are correct",
            optionB = "Statement (A) is true, (B) is false",
            optionC = "Only statement 1 and 2)",
            optionD = "None of the above"
        )
        assertFalse(res.optionsSplit)
        assertTrue(res.questionText.contains("Note header preserved verbatim"))
        assertTrue(res.questionText.contains("publication of economic survey"))
        assertTrue(res.questionText.contains("Article 21)"))
        assertEquals("Both (a) and (b) are correct", res.optionA)
        assertEquals("Statement (A) is true, (B) is false", res.optionB)
        assertEquals("Only statement 1 and 2)", res.optionC)
        assertEquals("None of the above", res.optionD)
    }

    @Test
    fun detectsAndRemovesCrossPageRepeatedHeadersAndCustomPhrases() {
        val pages = (1..4).map { idx ->
            "Custom Coaching Header XYZ\n$idx. Sample question $idx?\n(A) One   (b) Two\n(C) Three   (d) Four\nAnswer: A"
        }
        val repeated = PyqOptionAndNoiseSanitizer.detectRepeatedNoiseLines(pages)
        assertTrue("custom coaching header xyz" in repeated)
        val cleaned = OfflineBulkTextCleaner.cleanBulkText(pages.first(), repeated)
        assertFalse(cleaned.contains("Custom Coaching Header XYZ"))
        assertTrue(cleaned.contains("(b) Two"))

        val customRes = PyqOptionAndNoiseSanitizer.sanitize(
            questionText = "Real Question\nMy Private Watermark Brand",
            optionA = "Alpha",
            optionB = "Beta",
            optionC = "Gamma",
            optionD = "Delta",
            customNoisePhrases = listOf("My Private Watermark Brand")
        )
        assertEquals("Real Question", customRes.questionText)
        assertTrue(customRes.watermarkCleaned)
    }

    @Test
    fun verbatimBulkTextParserStillSplitsFourSideBySideOptionsAndStripsWatermarks() = runBlocking {
        val raw = """
            174. प्राचीन भारत के संदर्भ में कथनों पर विचार कीजिए:
            (A) केवल एक     (b) केवल दो 61)
            Study IAS with Dharmendra Jakhar
            Knowledge India Publication (Ki)
            (C) सभी तीन     (d) कोई भी नहीं
            Answer: B
        """.trimIndent()

        val drafts = OfflinePyqParsers.parseNormalBulkText(
            rawText = raw,
            applyTextCleaner = false,
            preserveVerbatim = true
        )
        assertEquals(1, drafts.size)
        val d = drafts.first()
        assertEquals("केवल एक", d.optionA)
        assertEquals("केवल दो", d.optionB)
        assertEquals("सभी तीन", d.optionC)
        assertEquals("कोई भी नहीं", d.optionD)
        assertEquals("B", d.correctOption)
        assertEquals(4, d.allOptionPairs.size)
    }

    @Test
    fun detectsUnknownRepeatedOverflowLinesAcrossDatabaseQuestions() {
        val qs = (1..3).map { i ->
            PyqQuestionEntity(
                id = i.toLong(),
                questionText = "Q$i?",
                optionA = "Opt A $i\nObscure Footer Banner 2026",
                optionB = "Opt B $i",
                optionC = "Opt C $i",
                optionD = "Opt D $i",
                contentHash = "db-$i"
            )
        }
        val detected = PyqOptionAndNoiseSanitizer.detectDbWatermarkLines(qs)
        assertTrue("obscure footer banner 2026" in detected)
        val (fixed, stats) = PyqOptionAndNoiseSanitizer.repairEntity(qs.first(), detected)
        assertTrue(stats.watermarkCleaned)
        assertEquals("Opt A 1", fixed.optionA)
    }


    @Test
    fun pureDigitSingleLineOptionValuesSurviveStandalonePageNoiseCleaning() {
        // Fix B: options whose entire value is a number ("15", "35") are answer
        // choices, not standalone page markers, and must never be stripped.
        val res = PyqOptionAndNoiseSanitizer.sanitize(
            questionText = "નીચેના પ્રશ્નનો સાચો વિકલ્પ પસંદ કરો ?",
            optionA = "15",
            optionB = "35",
            optionC = "10",
            optionD = "25"
        )
        assertEquals("15", res.optionA)
        assertEquals("35", res.optionB)
        assertEquals("10", res.optionC)
        assertEquals("25", res.optionD)

        // Standalone digit lines inside QUESTION text are still page noise
        val (qCleaned, _) = PyqOptionAndNoiseSanitizer.cleanNoiseFromText(
            raw = "પ્રશ્નનો પ્રથમ ભાગ\n12"
        )
        assertFalse(qCleaned.lines().any { it.trim() == "12" })

        // Watermark-glued digit options are still cleaned as before
        val res2 = PyqOptionAndNoiseSanitizer.sanitize(
            questionText = "કયો વિકલ્પ સાચો છે ?",
            optionA = "15 Study IAS with someone",
            optionB = "35",
            optionC = "10",
            optionD = "25"
        )
        assertFalse(res2.optionA.contains("Study IAS"))
        assertEquals("15", res2.optionA.trim())
    }
}
