package com.example

import com.example.data.db.MediaSlot
import com.example.data.db.MicrothemeEntity
import com.example.data.db.PyqQuestionEntity
import com.example.data.db.PyqRichMediaCodec
import com.example.data.db.PyqRichMediaConfig
import com.example.data.db.SubjectEntity
import com.example.data.db.hasQuestionMediaOrText
import com.example.data.pyqimport.DraftStatus
import com.example.data.pyqimport.DuplicateResolution
import com.example.data.pyqimport.OfflineBulkTextCleaner
import com.example.data.pyqimport.OfflinePdfTextExtractor
import com.example.data.pyqimport.OfflineQuestionType
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.OfflineSubjectMapper
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class OfflinePyqImportCenterTest {

    private val testSubjects = listOf(
        SubjectEntity(id = 1L, name = "Polity", gujaratiName = "રાજવ્યવસ્થા", paperTag = "GS-2", colorHex = "#7438D1", sortOrder = 1),
        SubjectEntity(id = 2L, name = "Economics", gujaratiName = "અર્થતંત્ર", paperTag = "GS-3", colorHex = "#10B981", sortOrder = 2),
        SubjectEntity(id = 3L, name = "Geography", gujaratiName = "ભૂગોળ", paperTag = "GS-1", colorHex = "#0EA5E9", sortOrder = 3),
        SubjectEntity(id = 4L, name = "Modern History", gujaratiName = "આધુનિક ઇતિહાસ", paperTag = "GS-1", colorHex = "#F59E0B", sortOrder = 4),
        SubjectEntity(id = 5L, name = "Art & Culture", gujaratiName = "કલા અને સંસ્કૃતિ", paperTag = "GS-1", colorHex = "#EC4899", sortOrder = 5),
        SubjectEntity(id = 6L, name = "Environment", gujaratiName = "પર્યાવરણ", paperTag = "GS-3", colorHex = "#22C55E", sortOrder = 6),
        SubjectEntity(id = 7L, name = "Science & Technology", gujaratiName = "વિજ્ઞાન અને ટેકનોલોજી", paperTag = "GS-3", colorHex = "#6366F1", sortOrder = 7)
    )

    private val testMicrothemes = listOf(
        MicrothemeEntity(id = 11L, subjectId = 1L, srNo = 1, name = "Fundamental Rights", historicalQuestionCount = 20),
        MicrothemeEntity(id = 12L, subjectId = 2L, srNo = 2, name = "Monetary Policy and Inflation", historicalQuestionCount = 15),
        MicrothemeEntity(id = 13L, subjectId = 4L, srNo = 3, name = "Gandhian Phase & Quit India", historicalQuestionCount = 18)
    )

    @Test
    fun textCleanerJoinsBrokenLinesStripsWatermarksAndSplitsInlineOptions() {
        val noisy = """
            Page 4 of 120
            Telegram: t.me/upscmaster
            Q.1 Consider the fundamental rights under
            Article 21 of the Indian Constitution.
            (a) Right to Equality (b) Right to Life (c) Freedom of Speech (d) Cultural Rights
            Ans: (b)
            Page 4 of 120
        """.trimIndent()

        val cleaned = OfflineBulkTextCleaner.cleanBulkText(noisy)
        assertFalse(cleaned.contains("Page 4 of 120"))
        assertFalse(cleaned.contains("t.me/upscmaster"))
        assertTrue(cleaned.contains("Article 21 of the Indian Constitution."))
        assertTrue(cleaned.contains("\n(a) Right to Equality"))
        assertTrue(cleaned.contains("\n(b) Right to Life"))
        assertTrue(cleaned.contains("\n(c) Freedom of Speech"))
        assertTrue(cleaned.contains("\n(d) Cultural Rights"))
    }

    @Test
    fun normalBulkParserSupportsAllFormatsDetachedAnswerKeyAndMultilingual() = runBlocking {
        val bulk = """
            Q1. Consider the following statements regarding Repo Rate:
            1. Repo rate is the rate at which RBI lends to commercial banks.
            2. Increase in repo rate generally curbs inflation.
            Which of the statements given above is/are correct?
            (a) 1 only
            (b) 2 only
            (c) Both 1 and 2
            (d) Neither 1 nor 2

            Q2. Match List-I with List-II:
            List-I: Harappan Site - List-II: River
            (a) A-1, B-2
            (b) A-2, B-1
            (c) A-1, B-3
            (d) A-3, B-2

            Q3. भारत के संविधान का कौन सा अनुच्छेद अस्पृश्यता को समाप्त करता है?
            A. अनुच्छेद 14
            B. अनुच्छेद 17
            C. अनुच्छेद 19
            D. अनुच्छेद 21

            Answer Key:
            1. C - Both statements are correct.
            2. A
            3. B
        """.trimIndent()

        val drafts = OfflinePyqParsers.parseNormalBulkText(
            rawText = bulk,
            subjects = testSubjects,
            microthemes = testMicrothemes
        )
        assertEquals(3, drafts.size)
        assertEquals("C", drafts[0].correctOption)
        assertEquals(2, drafts[0].statements.size)
        assertEquals(OfflineQuestionType.MATCH_FOLLOWING.code, drafts[1].questionType)
        assertEquals("A", drafts[1].correctOption)
        assertEquals("HI", drafts[2].detectedLanguage)
        assertEquals("B", drafts[2].correctOption)
        assertEquals("Polity", drafts[2].subjectName)
    }

    @Test
    fun structuredBulkParserHandlesExactTagsMissingAnswersExtraOptionsAnd150Batch() = runBlocking {
        val sb = StringBuilder()
        sb.appendLine(
            """
            YEAR: 2023
            EXAM: GPSC
            SUBJECT: History
            TOPIC: Quit India Movement
            SOURCE: GPSC Class 1-2 2023
            PAGE: 12
            QUESTION: Which of the following leaders participated in the 1942 Quit India Movement under Gandhi?
            OPTIONS:
            A. Aruna Asaf Ali
            B. Ram Manohar Lohia
            C. Jayaprakash Narayan
            D. All of the above
            E. None of the above
            ANSWER:
            ADDITIONAL NOTES: Check official provisional key.
            END QUESTION
            """.trimIndent()
        )
        for (i in 2..150) {
            sb.appendLine(
                """
                YEAR: 2022
                EXAM: UPSC
                SUBJECT: Economy
                QUESTION: Batch test economics inflation question number $i regarding RBI repo operations?
                A. Option A-$i
                B. Option B-$i
                C. Option C-$i
                D. Option D-$i
                ANSWER: A
                EXPLANATION: RBI monetary tool explanation $i.
                END QUESTION
                """.trimIndent()
            )
        }

        val drafts = OfflinePyqParsers.parseStructuredBulkText(
            rawText = sb.toString(),
            subjects = testSubjects,
            microthemes = testMicrothemes
        )
        assertEquals(150, drafts.size)

        val first = drafts[0]
        assertEquals("GPSC", first.examCategory)
        assertEquals("History", first.subjectName) // Strictly preserves explicit SUBJECT tag from file
        assertEquals("E", first.extraOptions.firstOrNull()?.label)
        assertEquals("", first.correctOption) // Never fabricated!
        assertEquals(DraftStatus.MISSING_ANSWER, first.status)
        assertEquals("Check official provisional key.", first.additionalNotes)

        val second = drafts[1]
        assertEquals("Economy", second.subjectName) // Strictly preserves explicit SUBJECT tag from file
        assertEquals("A", second.correctOption)
        assertEquals(DraftStatus.SUCCESSFULLY_PARSED, second.status)
    }

    @Test
    fun duplicateDetectionAndIncompleteQuestionValidationWorkProperly() = runBlocking {
        val existingHash = OfflineSubjectMapper.computeNormalizedHash(
            "What is the minimum age to become a member of Lok Sabha?",
            "21 years",
            "25 years"
        )
        val existing = listOf(
            PyqQuestionEntity(
                id = 77L,
                questionText = "What is the minimum age to become a member of Lok Sabha?",
                optionA = "21 years",
                optionB = "25 years",
                optionC = "30 years",
                optionD = "35 years",
                correctOption = "B",
                contentHash = existingHash
            )
        )

        val text = """
            QUESTION: What is the minimum age to become a member of Lok Sabha?
            A. 21 years
            B. 25 years
            C. 30 years
            D. 35 years
            ANSWER: B
            END QUESTION

            QUESTION: Incomplete stem only without options
            A. Single option only
            END QUESTION
        """.trimIndent()

        val drafts = OfflinePyqParsers.parseStructuredBulkText(
            rawText = text,
            existingQuestions = existing
        )
        assertEquals(2, drafts.size)
        assertTrue(drafts[0].isDuplicate)
        assertEquals(DraftStatus.DUPLICATE_QUESTION, drafts[0].status)
        assertEquals(DuplicateResolution.SKIP, drafts[0].duplicateResolution)
        assertFalse(drafts[0].selected)

        assertEquals(DraftStatus.INCOMPLETE_QUESTION, drafts[1].status)
        assertFalse(drafts[1].selected)
    }

    private fun buildMinimalPdf(pagesText: List<String>): ByteArray {
        val objects = mutableListOf<String>()
        // 1: Catalog, 2: Pages, 3: Font
        val pageObjIds = pagesText.indices.map { 4 + it * 2 }
        objects.add("<< /Type /Catalog /Pages 2 0 R >>")
        objects.add("<< /Type /Pages /Kids [${pageObjIds.joinToString(" ") { "$it 0 R" }}] /Count ${pagesText.size} >>")
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
        for ((idx, text) in pagesText.withIndex()) {
            val contentId = 5 + idx * 2
            val escaped = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
            val stream = if (text.isBlank()) "" else "BT /F1 11 Tf 50 700 Td ($escaped) Tj ET"
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R >> >> /Contents $contentId 0 R >>")
            objects.add("<< /Length ${stream.toByteArray(Charsets.ISO_8859_1).size} >>\nstream\n$stream\nendstream")
        }
        val sb = StringBuilder("%PDF-1.4\n")
        val offsets = mutableListOf<Int>()
        for ((i, obj) in objects.withIndex()) {
            offsets.add(sb.length)
            sb.append("${i + 1} 0 obj\n$obj\nendobj\n")
        }
        val xrefOffset = sb.length
        sb.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        for (off in offsets) {
            sb.append(String.format("%010d 00000 n \n", off))
        }
        sb.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    @Test
    fun pdfExtractorHandlesCrossPageContinuityAndFlagsScannedImageOnlyPdfWithoutOcr() = runBlocking {
        // 1) Multi-page selectable text split across page 1 -> page 2
        val outcome = OfflinePdfTextExtractor.combinePagesAndParse(
            rawPageTexts = listOf(
                1 to "Q1. Which article of the Indian Constitution abolishes untouchability?",
                2 to "(a) Article 14  (b) Article 17  (c) Article 19  (d) Article 21\nAns: B"
            ),
            sourceName = "polity_selectable.pdf",
            subjects = testSubjects,
            microthemes = testMicrothemes
        )
        assertEquals(2, outcome.totalPagesChecked)
        assertTrue(outcome.scannedOrEmptyPages.isEmpty())
        assertEquals(1, outcome.drafts.size)
        assertEquals("PDF_TEXT", outcome.drafts[0].importMode)
        assertEquals("B", outcome.drafts[0].correctOption)
        assertEquals("", outcome.drafts[0].subjectName) // No auto-added subject when file omits SUBJECT tag

        // 2) Scanned/image-only (blank selectable text layer) PDF -> must warn and return 0 drafts without OCR
        val scannedBytes = buildMinimalPdf(listOf(""))
        val scannedOutcome = OfflinePdfTextExtractor.extractFromPdfBytes(
            pdfBytes = scannedBytes,
            sourceName = "scanned_only.pdf",
            subjects = testSubjects,
            microthemes = testMicrothemes
        )
        assertEquals(listOf(1), scannedOutcome.scannedOrEmptyPages)
        assertTrue(scannedOutcome.drafts.isEmpty())
        assertTrue(scannedOutcome.statusMessage.contains("OCR"))
    }

    @Test
    fun offlinePdfEncodingDetectorAvoidsFalsePositivesOnCleanPagesAndStripsIsolatedReplacementChars() = runBlocking {
        // 1) Valid Hindi word-final halant words (संसद्, अर्थात्, जगत्, महत्, परिषद्, भगवत्) must NOT be flagged
        val validHindi = "भारतीय संसद् और परिषद् अर्थात् जगत् महत् भगवत् तथा अन्य संवैधानिक प्रावधानों के अंतर्गत विचार करें।"
        assertFalse(OfflinePdfTextExtractor.looksGarbledEncoding(validHindi))

        // 2) Large readable English page containing 9 isolated \uFFFD bullets (< 5%) must NOT be rejected
        val readableEnglishWithBullets = buildString {
            append("Consider the following statements regarding the Constitution of India. ".repeat(20))
            append("\uFFFD ".repeat(9))
        }
        assertFalse(OfflinePdfTextExtractor.looksGarbledEncoding(readableEnglishWithBullets))

        // 3) Genuine broken virama+matra CMap or dense \uFFFD junk MUST be detected
        assertTrue(OfflinePdfTextExtractor.looksGarbledEncoding("शिल्ा ्ा ्ि ्ी ्ु ्े ्ै legacy"))
        assertTrue(OfflinePdfTextExtractor.looksGarbledEncoding("bad \uFFFD\uFFFD\uFFFD\uFFFD\uFFFD\uFFFD\uFFFD\uFFFD text"))

        // 4) combinePagesAndParse strips isolated \uFFFD glyphs while extracting question cleanly
        val outcome = OfflinePdfTextExtractor.combinePagesAndParse(
            rawPageTexts = listOf(
                1 to "Q1. \uFFFD Which body conducts UPSC exams?\n(a) UPSC (b) RBI (c) SEBI (d) CAG\nAns: A"
            ),
            sourceName = "bullets.pdf",
            subjects = testSubjects,
            microthemes = testMicrothemes
        )
        assertEquals(1, outcome.drafts.size)
        assertFalse(outcome.drafts[0].questionText.contains('\uFFFD'))
        assertEquals("A", outcome.drafts[0].correctOption)
    }

    @Test
    fun richMediaCodecRoundTripsQuestionOptionsExplanationSizingAndPhotoOnlyValidation() {
        val config = PyqRichMediaConfig(
            questionMedia = MediaSlot(
                imagePath = "/data/user/0/app/files/q_map.png",
                replaceText = true,
                heightDp = 260,
                widthPercent = 85,
                fitMode = "CROP"
            ),
            explanationMedia = MediaSlot(
                imagePath = "/data/user/0/app/files/exp_diagram.jpg",
                replaceText = false,
                heightDp = 140,
                widthPercent = 65,
                fitMode = "FIT"
            )
        ).withOptionSlot(
            "a",
            MediaSlot(
                imagePath = "/data/user/0/app/files/opt_a.png",
                replaceText = true,
                heightDp = 96,
                widthPercent = 50,
                fitMode = "FIT"
            )
        ).withOptionSlot(
            "E",
            MediaSlot(
                imagePath = "/data/user/0/app/files/opt_e.png",
                replaceText = false,
                heightDp = 120,
                widthPercent = 100,
                fitMode = "CROP"
            )
        )

        val encoded = PyqRichMediaCodec.encode(config)
        val decoded = PyqRichMediaCodec.parse(encoded)

        assertEquals("/data/user/0/app/files/q_map.png", decoded.questionMedia.imagePath)
        assertTrue(decoded.questionMedia.replaceText)
        assertEquals(260, decoded.questionMedia.heightDp)
        assertEquals(85, decoded.questionMedia.widthPercent)
        assertEquals("CROP", decoded.questionMedia.fitMode)

        assertEquals("/data/user/0/app/files/opt_a.png", decoded.optionSlot("A").imagePath)
        assertTrue(decoded.optionSlot("A").replaceText)
        assertEquals(96, decoded.optionSlot("A").heightDp)
        assertEquals(50, decoded.optionSlot("A").widthPercent)

        assertEquals("/data/user/0/app/files/opt_e.png", decoded.optionSlot("e").imagePath)
        assertFalse(decoded.optionSlot("e").replaceText)

        assertEquals("/data/user/0/app/files/exp_diagram.jpg", decoded.explanationMedia.imagePath)
        assertEquals(140, decoded.explanationMedia.heightDp)
        assertEquals(65, decoded.explanationMedia.widthPercent)

        // Photo-only question (blank text) must pass hasQuestionMediaOrText
        val photoOnlyQ = PyqQuestionEntity(
            questionText = "",
            optionA = "",
            optionB = "",
            optionC = "",
            optionD = "",
            correctOption = "A",
            contentHash = "photo_hash_1",
            richMediaJson = encoded
        )
        assertTrue(photoOnlyQ.hasQuestionMediaOrText())

        // Empty question without text or media must fail
        val emptyQ = PyqQuestionEntity(
            questionText = "   ",
            optionA = "",
            optionB = "",
            optionC = "",
            optionD = "",
            correctOption = "",
            contentHash = "empty_hash_1",
            richMediaJson = "{}"
        )
        assertFalse(emptyQ.hasQuestionMediaOrText())

        // Clearing an option slot removes it and empty config encodes to "{}"
        val cleared = decoded.withOptionSlot("A", MediaSlot())
        assertFalse(cleared.optionSlot("A").hasImage)
        assertEquals("{}", PyqRichMediaCodec.encode(PyqRichMediaConfig()))
    }


    @Test
    fun garbledEncodingDetectsDoubledMatrasAndStrayLatinGlueOnlyOnBrokenPages() {
        // Valid Gujarati (incl. halant clusters) must NOT be flagged
        val validGujarati = "ગુજરાત રાજ્યમાં તાર્કિક કસોટી યોજવામાં આવે છે. વિદ્યાર્થીઓ યોગ્ય જવાબ પસંદ કરે છે."
        assertFalse(OfflinePdfTextExtractor.looksGarbledEncoding(validGujarati))

        // Doubled matras from a broken legacy CMap (never valid Gujarati)
        assertTrue(
            OfflinePdfTextExtractor.looksGarbledEncoding(
                "વિદ્યાર્થી ાા િિ ૂૂ ેે ાા િિ ોૌ પરીક્ષા આપે છે"
            )
        )

        // Stray ASCII glue wedged between Gujarati letters
        assertTrue(
            OfflinePdfTextExtractor.looksGarbledEncoding(
                "ગaલ નUમ ક5લ ".repeat(6)
            )
        )
    }

    @Test
    fun bareNumberedCandidatesRequireSequentialSentenceBoundaryAcceptance() = runBlocking {
        // Non-sequential stray opener must not become a question even with option markers
        val rawSequencing = """
            7. stray non-sequential opener that must be rejected
            (a) stray
            (b) stray
            (c) stray
            (d) stray

            1. Which planet is known as the Red Planet ?
            (a) Mars
            (b) Venus
            (c) Jupiter
            (d) Mercury
        """.trimIndent()
        val draftsA = OfflinePyqParsers.parseNormalBulkText(
            rawText = rawSequencing,
            subjects = testSubjects,
            microthemes = testMicrothemes
        )
        assertEquals(1, draftsA.size)
        assertEquals("1", draftsA[0].questionNumber)

        // Sequential number whose previous line neither closes a block nor a sentence
        val rawSentence = """
            1. Which planet is known as the Red Planet ?
            (a) Mars
            (b) Venus
            (c) Jupiter
            (d) Mercury
            A mid-text interjection without terminal punctuation
            2. must be rejected because the previous line is not a boundary
            (a) One
            (b) Two
            (c) Three
            (d) Four
        """.trimIndent()
        val draftsB = OfflinePyqParsers.parseNormalBulkText(
            rawText = rawSentence,
            subjects = testSubjects,
            microthemes = testMicrothemes
        )
        assertEquals(1, draftsB.size)
        assertEquals("1", draftsB[0].questionNumber)
    }
}
