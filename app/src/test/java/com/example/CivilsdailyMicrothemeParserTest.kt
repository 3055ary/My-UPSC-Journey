package com.example

import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.db.TopicEntity
import com.example.data.pyqimport.CivilsdailyMicrothemeImporter
import com.example.data.pyqimport.isUsablePdfImage
import com.example.data.pyqimport.CivilsdailyMicrothemeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fixture below reproduces the *layout* of the user's Microthemes-PYQs PDFs (header table,
 * `[Prelims microthemes:- ...]` marker wrapped over several lines, `N. [YYYY]` blocks, `उत्तर:`
 * answer lines, bullet explanations, `[UPSC 2024 · 15 अंक]` Mains blocks, running footers) with
 * neutral wording written for this test, so no copyrighted question text is committed.
 */
class CivilsdailyMicrothemeParserTest {

    private val page1 = """
        વિષય: કૃષિ (Agriculture)
        क्र.सं.   सूक्ष्म-विषय   UPSC Mains   UPSC Prelims   GPSC Mains   कुल
        1   Farming Techniques   1   8   0   9
        Copyright © Civilsdaily
    """.trimIndent()

    private val page2 = """
        [કૃષિ]
        [Prelims
        microthemes:-
        (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]
        1. [2023] નીચેનામાંથી કયું વિધાન ખેતીની પદ્ધતિ વિશે સાચું છે?
        (a) પ્રથમ વિકલ્પ
        (b) બીજો વિકલ્પ
        (c) ત્રીજો વિકલ્પ
        (d) ચોથો વિકલ્પ
        उत्तर: (c)
        उत्तर (c) ત્રીજો વિકલ્પ
        • પહેલી સમજૂતી
        • બીજી સમજૂતી
        2. [2022] બીજો પ્રશ્ન, જેમાં વિધાનો છે:
        1. પહેલું વિધાન
        2. બીજું વિધાન
        (a) માત્ર પહેલું
        (b) માત્ર બીજું
        (c) બંને
        (d) એક પણ નહીં
        उत्तर: (a)
        • સમજૂતી બે
        पृष्ठ 391
        Copyright © Civilsdaily IAS, भूतल, नई दिल्ली
    """.trimIndent()

    private val page3 = """
        [UPSC 2024 · 15 अंक] Discuss how farm practices change soil health. Hindi version of the
        question. ગુજરાતી આવૃત્તિનો પ્રશ્ન.
        [GPSC 2023 · 20 अंक] Explain irrigation scheduling in dry regions.
        Copyright © Civilsdaily
    """.trimIndent()

    private fun pages() = listOf(1 to page1, 2 to page2, 3 to page3)

    @Test
    fun `detects the microtheme document family`() {
        assertTrue(CivilsdailyMicrothemeParser.looksLikeMicrothemeDocument(pages()))
        assertFalse(CivilsdailyMicrothemeParser.looksLikeMicrothemeDocument(listOf(1 to "random text without markers")))
    }

    @Test
    fun `parses a prelims block with options answer and explanation`() {
        val doc = CivilsdailyMicrothemeParser.parse(pages())
        val q = doc.prelims.first()
        assertEquals(2023, q.year)
        assertEquals("PRELIMS", q.stage)
        assertTrue(q.questionText.contains("ખેતીની પદ્ધતિ"))
        assertEquals("પ્રથમ વિકલ્પ", q.optionA)
        assertEquals("ચોથો વિકલ્પ", q.optionD)
        assertEquals("C", q.correctOption)
        assertEquals("ત્રીજો વિકલ્પ", q.answerLabel)
        assertTrue(q.explanation.contains("પહેલી સમજૂતી"))
        assertTrue(q.explanation.contains("બીજી સમજૂતી"))
        assertTrue(q.hasAllOptions)
    }

    @Test
    fun `joins a microtheme marker that the pdf broke across lines`() {
        val doc = CivilsdailyMicrothemeParser.parse(pages())
        val q = doc.prelims.first()
        assertEquals("Farming Techniques", q.microthemeEnglish)
        assertEquals("कृषि तकनीकें", q.microthemeHindi)
        assertEquals("ખેતી તકનીકો", q.microthemeGujarati)
        assertEquals(listOf("Farming Techniques"), doc.microthemeHeadings)
    }

    @Test
    fun `strips running footers and keeps every question`() {
        val doc = CivilsdailyMicrothemeParser.parse(pages())
        assertEquals(2, doc.prelims.size)
        assertTrue(doc.prelims.none { it.questionText.contains("Civilsdaily") })
        assertTrue(doc.prelims.none { it.explanation.contains("पृष्ठ") })
        assertEquals(2022, doc.prelims[1].year)
        assertEquals("A", doc.prelims[1].correctOption)
    }

    @Test
    fun `parses mains blocks with year marks and all languages`() {
        val doc = CivilsdailyMicrothemeParser.parse(pages())
        val mains = doc.mains
        assertEquals(2, mains.size)
        assertEquals("UPSC", mains[0].examName)
        assertEquals(2024, mains[0].year)
        assertEquals(15, mains[0].marks)
        assertTrue(mains[0].questionText.contains("soil health"))
        assertTrue(mains[0].questionText.contains("ગુજરાતી"))
        assertEquals("GPSC", mains[1].examName)
        assertEquals(20, mains[1].marks)
    }

    @Test
    fun `splits numbered statements from the stem`() {
        val (stem, statements) = CivilsdailyMicrothemeImporter.splitStatements(
            "બીજો પ્રશ્ન:\n1. પહેલું વિધાન\n2. બીજું વિધાન"
        )
        assertEquals("બીજો પ્રશ્ન:", stem)
        assertEquals(2, statements.size)
    }

    @Test
    fun `resolves a microtheme by english alias and by gujarati name`() {
        val micro = MicrothemeEntity(
            id = 5001,
            subjectId = 3,
            srNo = 1,
            name = "ખેતી તકનીકો",
            historicalQuestionCount = 0,
            englishAlias = "Farming Techniques",
            topicId = 51
        )
        val q = CivilsdailyMicrothemeParser.parse(pages()).prelims.first()
        assertEquals(micro.id, CivilsdailyMicrothemeImporter.resolveMicrotheme(q, listOf(micro))?.id)

        val unknown = q.copy(microthemeEnglish = "Nothing Like This", microthemeHindi = "", microthemeGujarati = "")
        assertNull(CivilsdailyMicrothemeImporter.resolveMicrotheme(unknown, listOf(micro)))
    }

    @Test
    fun `builds drafts with subject topic microtheme and dedupe`() {
        val subject = SubjectEntity(
            id = 3, name = "Agriculture", gujaratiName = "કૃષિ", paperTag = "GS3",
            colorHex = "#00AA00", sortOrder = 1
        )
        val topic = TopicEntity(id = 51, subjectId = 3, name = "કૃષિ પદ્ધતિઓ", sortOrder = 1, englishAlias = "Farming")
        val micro = MicrothemeEntity(
            id = 5001, subjectId = 3, srNo = 1, name = "ખેતી તકનીકો",
            historicalQuestionCount = 0, englishAlias = "Farming Techniques", topicId = 51
        )

        val report = CivilsdailyMicrothemeImporter.build(
            pageTexts = pages(),
            sourceName = "test.pdf",
            subjects = listOf(subject),
            microthemes = listOf(micro),
            topics = listOf(topic)
        )

        assertEquals(2, report.parsedPrelims)
        assertEquals(2, report.parsedMains)
        assertEquals(2, report.outcome.drafts.size)
        val draft = report.outcome.drafts.first()
        assertEquals(3L, draft.subjectId)
        assertEquals("Farming", draft.topicName)
        assertEquals(listOf(5001L), draft.suggestedMicrothemeIds)
        assertEquals(2023, draft.examYear)
        assertEquals("C", draft.correctOption)
        assertEquals("PDF_TEXT", draft.importMode)
        assertEquals("પ્રથમ વિકલ્પ", draft.optionA)
        assertTrue(draft.statusReasons.isEmpty())
        assertNotNull(report.outcome.statusMessage)

        // second question had numbered statements → statement-based draft
        assertEquals("TWO_STATEMENT_STANDARD", report.outcome.drafts[1].questionType)
        assertEquals(2, report.outcome.drafts[1].statements.size)
    }

    // ---------------------------------------------------------------- layout quirks of the real files

    /**
     * The real PDFs lose the `N. [YYYY]` tag on roughly one question in ten, put a `[SUBJECT]` tag
     * between an answer and the next question, and sometimes repeat the answer marker twice. The
     * parser is answer-marker driven, so all three cases must still yield a question.
     */
    private val quirkyPage = """
        [Prelims microthemes:- (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]
        5. [2021] પહેલો પ્રશ્ન જેમાં ટૅગ છે?
        (a) વિકલ્પ એક
        (b) વિકલ્પ બે
        (c) વિકલ્પ ત્રણ
        (d) વિકલ્પ ચાર
        उत्तर: (b) उत्तर: (b) સાચો જવાબ વિકલ્પ બે
        • સમજૂતી એક
        [કૃષિ]
        આ પ્રશ્નમાં નંબર ટૅગ નથી પણ વર્ષ (2019) છે:
        (a) વિકલ્પ પ
        (b) વિકલ્પ ફ
        (c) વિકલ્પ બ
        (d) વિકલ્પ ભ
        उत्तर: (d)
        • સમજૂતી બે
        पृष्ठ 44
    """.trimIndent()

    @Test
    fun `recovers a question whose numbering tag is missing`() {
        val doc = CivilsdailyMicrothemeParser.parse(listOf(1 to quirkyPage))
        assertEquals(2, doc.prelims.size)

        val first = doc.prelims[0]
        assertEquals("5", first.number)
        assertEquals(2021, first.year)
        assertEquals("B", first.correctOption)
        assertTrue(first.explanation.contains("સમજૂતી એક"))
        assertFalse(first.explanation.contains("[કૃષિ]"))

        val second = doc.prelims[1]
        assertEquals(2019, second.year)
        assertEquals("D", second.correctOption)
        assertEquals("વિકલ્પ ભ", second.optionD)
        assertTrue(second.questionText.contains("નંબર ટૅગ"))
        assertFalse(second.questionText.contains("સમજૂતી"))
        assertTrue(second.hasAllOptions)
    }

    @Test
    fun `every question of a long answer-marked document is captured`() {
        val body = buildString {
            append("[Prelims microthemes:- (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]\n")
            for (n in 1..12) {
                if (n % 3 != 0) append("$n. [2020] પ્રશ્ન $n?\n")
                else append("નંબર વગરનો પ્રશ્ન $n (2020)\n")
                append("(a) એક\n(b) બે\n(c) ત્રણ\n(d) ચાર\n")
                append("उत्तर: (c)\n")
                append("• સમજૂતી $n\n")
            }
        }
        val doc = CivilsdailyMicrothemeParser.parse(listOf(1 to body))
        assertEquals(12, doc.prelims.size)
        assertTrue(doc.prelims.all { it.hasAllOptions && it.correctOption == "C" })
        assertTrue(doc.prelims.all { it.explanation.contains("સમજૂતી") })
    }

    @Test
    fun `builds mains entities for the Mains stage with twin ids`() {
        val subject = SubjectEntity(
            id = 3, name = "Agriculture", gujaratiName = "કૃષિ", paperTag = "GS3",
            colorHex = "#00AA00", sortOrder = 1
        )
        val topic = TopicEntity(id = 51, subjectId = 3, name = "કૃષિ પદ્ધતિઓ", sortOrder = 1, englishAlias = "Farming")
        val micro = MicrothemeEntity(
            id = 5001, subjectId = 3, srNo = 1, name = "ખેતી તકનીકો",
            historicalQuestionCount = 0, englishAlias = "Farming Techniques", topicId = 51
        )
        val report = CivilsdailyMicrothemeImporter.build(
            pageTexts = pages(),
            sourceName = "test.pdf",
            subjects = listOf(subject),
            microthemes = listOf(micro),
            topics = listOf(topic)
        )

        assertEquals(2, report.mainsEntities.size)
        assertEquals(0, report.mainsWithoutMicrotheme)
        val (entity, microIds) = report.mainsEntities.first()
        assertEquals("MAINS", entity.stage)
        assertEquals("MAINS", entity.questionType)
        assertEquals("UPSC", entity.examName)
        assertEquals(2024, entity.examYear)
        assertEquals("", entity.optionA)
        assertEquals(1_000_000L + 3L, entity.subjectId)
        assertEquals(listOf(1_000_000L + 5001L), microIds)
        assertTrue(entity.additionalNotes.contains("15 અંક"))
        assertTrue(entity.questionText.contains("soil health"))
        assertEquals("test.pdf", entity.sourcePdfName)
    }

    @Test
    fun `attaches the page's pictures to that page's questions`() {
        val subject = SubjectEntity(
            id = 3, name = "Agriculture", gujaratiName = "કૃષિ", paperTag = "GS3",
            colorHex = "#00AA00", sortOrder = 1
        )
        val micro = MicrothemeEntity(
            id = 5001, subjectId = 3, srNo = 1, name = "ખેતી તકનીકો",
            historicalQuestionCount = 0, englishAlias = "Farming Techniques"
        )
        val report = CivilsdailyMicrothemeImporter.build(
            pageTexts = pages(),
            sourceName = "test.pdf",
            subjects = listOf(subject),
            microthemes = listOf(micro),
            imagesByPage = mapOf(2 to listOf("/tmp/p2_1.jpg", "/tmp/p2_2.jpg"))
        )

        // Both Prelims questions were printed on page 2, so both carry that page's two pictures.
        assertTrue(report.outcome.drafts.all { it.attachedImagePaths.size == 2 })
        assertEquals("/tmp/p2_1.jpg", report.outcome.drafts.first().attachedImagePaths.first())

        // The Mains block came from page 3, which had no pictures.
        assertEquals("[]", report.mainsEntities.first().first.imagePathsJson)
        assertTrue(report.outcome.statusMessage.contains("ચિત્ર"))
    }

    @Test
    fun `only real pictures are kept, not logos or bullets`() {
        assertTrue(isUsablePdfImage(1024, 768))
        assertTrue(isUsablePdfImage(300, 200))
        assertFalse(isUsablePdfImage(96, 96))
        assertFalse(isUsablePdfImage(1200, 30))
        assertFalse(isUsablePdfImage(200, 100))
    }

    /**
     * On the phone, PdfBox maps this PDF's Hindi font through a Gujarati ToUnicode table, so the
     * answer word arrives as `ઉત્તર` (and sometimes `ઉȅત્તર`) instead of `उत्तर`. Every question must
     * still be found — this was the bug that produced only 33 drafts out of ~250 questions.
     */
    @Test
    fun `finds every question when the answer word arrives in gujarati letters`() {
        val body = buildString {
            append("[Prelims microthemes:- (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]\n")
            for (n in 1..10) {
                append("$n. [2020] પ્રશ્ન $n?\n")
                append("(a) એક\n(b) બે\n(c) ત્રણ\n(d) ચાર\n")
                append(if (n % 2 == 0) "ઉત્તર: (c)\n" else "ઉȅત્તર : (c)\n")
                append("• સમજૂતી $n\n")
            }
        }
        val doc = CivilsdailyMicrothemeParser.parse(listOf(1 to body))
        assertEquals(10, doc.prelims.size)
        assertTrue(doc.prelims.all { it.correctOption == "C" })
        assertTrue(doc.prelims.all { it.hasAllOptions })
        assertTrue(doc.prelims.all { it.explanation.contains("સમજૂતી") })
        assertTrue(doc.prelims.all { it.microthemeEnglish == "Farming Techniques" })
    }

    @Test
    fun `a question never swallows several pages of the document`() {
        val page1 = buildString {
            append("[Prelims microthemes:- (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]\n")
            for (n in 1..40) append("આ પૃષ્ઠની ભરતી લીટી $n\n")
        }
        val page2 = buildString {
            for (n in 1..40) append("બીજા પૃષ્ઠની ભરતી લીટી $n\n")
            append("ખરો પ્રશ્ન?\n(a) એક\n(b) બે\n(c) ત્રણ\n(d) ચાર\nઉત્તર: (b)\n• સમજૂતી\n")
        }
        val page3 = "વધુ ભરતી\n".repeat(20)
        val doc = CivilsdailyMicrothemeParser.parse(listOf(1 to page1, 2 to page2, 3 to page3))
        assertEquals(1, doc.prelims.size)
        val q = doc.prelims.first()
        assertTrue(q.questionText.length < 700)
        assertTrue(q.questionText.contains("ખરો પ્રશ્ન"))
        assertFalse(q.questionText.contains("પૃષ્ઠની ભરતી લીટી 1\n"))
        assertEquals("B", q.correctOption)
    }

    @Test
    fun `hindi text mis-mapped to gujarati letters is restored`() {
        // What the phone's PdfBox gives us: the header's Hindi slot and the body are Gujarati letters,
        // but the words themselves are Hindi (shifted by 0x180).
        val body = """
            [Prelims microthemes:- (Farming Techniques) / (ખેતી તકનીકો) / (ખેતી તકનીકો)]
            1. [2020] આ પ્રશ્ન હિન્દીમાં છે પણ ગુજરાતી અક્ષરોમાં આવ્યો છે?
            (a) વિકલ્પ એક
            (b) વિકલ્પ બે
            (c) વિકલ્પ ત્રણ
            (d) વિકલ્પ ચાર
            ઉત્તર: (c)
            • સમજૂતી
        """.trimIndent()
        val doc = CivilsdailyMicrothemeParser.parse(listOf(1 to body))
        val q = doc.prelims.single()
        assertEquals("उत्तर", CivilsdailyMicrothemeParser.shiftToDevanagari("ઉત્તર"))
        assertTrue(q.questionText.any { it in '\u0900'..'\u097F' })
        assertFalse(q.questionText.any { it in '\u0A80'..'\u0AFF' })
        assertFalse(q.optionA.any { it in '\u0A80'..'\u0AFF' })
        // The answer letter is script-independent and must survive the repair.
        assertEquals("C", q.correctOption)
    }

    @Test
    fun `a genuinely gujarati document is left as it is`() {
        val body = """
            [Prelims microthemes:- (Farming Techniques) / (कृषि तकनीकें) / (ખેતી તકનીકો)]
            1. [2020] આ સાચો ગુજરાતી પ્રશ્ન છે?
            (a) વિકલ્પ એક
            (b) વિકલ્પ બે
            (c) વિકલ્પ ત્રણ
            (d) વિકલ્પ ચાર
            ઉત્તર: (c)
            • સમજૂતી
        """.trimIndent()
        val doc = CivilsdailyMicrothemeParser.parse(listOf(1 to body))
        val q = doc.prelims.single()
        assertTrue(q.questionText.any { it in '\u0A80'..'\u0AFF' })
        assertTrue(q.optionA.any { it in '\u0A80'..'\u0AFF' })
    }
}
