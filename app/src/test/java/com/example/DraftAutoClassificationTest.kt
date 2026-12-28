package com.example

import com.example.data.db.MicrothemeEntity
import com.example.data.db.SubjectEntity
import com.example.data.pyqimport.DraftAutoClassification
import com.example.data.pyqimport.OfflineImportSavePolicy
import com.example.data.pyqimport.OfflinePyqDraft
import com.example.data.pyqimport.OfflinePyqParsers
import com.example.data.pyqimport.ImportFieldDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "AI ઓટો વિષય અને પ્રશ્ન પ્રકાર" must actually fill subject / microtheme / question type per
 * question, and the imported file's name must never become a question's સોર્સ.
 */
// org.json is mocked in plain JVM tests, so the JSON reading needs a Robolectric runtime.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DraftAutoClassificationTest {

    private val subjects = listOf(
        SubjectEntity(1L, "ભારતીય રાજવ્યવસ્થા", "ભારતીય રાજવ્યવસ્થા", "GS-II • Prelims", "#38BDF8", 1, englishAlias = "Polity"),
        SubjectEntity(10L, "વિજ્ઞાન અને ટેક્નોલોજી", "વિજ્ઞાન અને ટેક્નોલોજી", "GS-III • Prelims", "#0EA5E9", 10, englishAlias = "Science & Technology")
    )

    private val microthemes = listOf(
        MicrothemeEntity(101L, 1L, 1, "મૂળભૂત અધિકારો", 12, englishAlias = "Fundamental Rights"),
        MicrothemeEntity(102L, 1L, 2, "સંસદ", 9, englishAlias = "Parliament"),
        MicrothemeEntity(1001L, 10L, 1, "કમ્પ્યુટર અને ICT", 5, englishAlias = "Computer & ICT"),
        MicrothemeEntity(1002L, 10L, 2, "અંતરિક્ષ ટેક્નોલોજી", 4, englishAlias = "Space Technology")
    )

    private fun draft(text: String, tempId: String = "d1") = OfflinePyqDraft(
        tempId = tempId,
        questionText = text,
        optionA = "a", optionB = "b", optionC = "c", optionD = "d"
    )

    // ---------- names are mapped back to real ids ----------

    @Test
    fun copiedCatalogNamesBecomeRealSubjectAndMicrothemeIds() {
        val batch = listOf(draft("કમ્પ્યુટર નેટવર્કમાં રાઉટર કઈ સ્તરે કામ કરે છે?"))
        val assignments = DraftAutoClassification.parseAssignments(
            """{"assignments":[{"index":1,"subject":"વિજ્ઞાન અને ટેક્નોલોજી","microthemes":["કમ્પ્યુટર અને ICT"],"topic":"નેટવર્કિંગ","questionType":"DIRECT_SINGLE_STATEMENT"}]}"""
        )
        val out = DraftAutoClassification.merge(batch, assignments, subjects, microthemes).single()
        assertEquals(10L, out.subjectId)
        assertEquals("વિજ્ઞાન અને ટેક્નોલોજી", out.subjectName)
        assertEquals(listOf(1001L), out.suggestedMicrothemeIds)
        assertEquals("નેટવર્કિંગ", out.topicName)
        assertEquals("DIRECT_SINGLE_STATEMENT", out.questionType)
    }

    @Test
    fun englishAliasAndCaseDontBreakTheMapping() {
        val batch = listOf(draft("Which article deals with the Fundamental Rights?"))
        val assignments = DraftAutoClassification.parseAssignments(
            """{"assignments":[{"index":1,"subject":"polity","microthemes":["fundamental rights"],"topic":"Fundamental Rights","questionType":"DIRECT_SINGLE_STATEMENT"}]}"""
        )
        val out = DraftAutoClassification.merge(batch, assignments, subjects, microthemes).single()
        assertEquals(1L, out.subjectId)
        assertEquals(listOf(101L), out.suggestedMicrothemeIds)
    }

    @Test
    fun aHallucinatedNameIsDroppedAndLocalPassFillsTheGap() {
        val batch = listOf(draft("Which article deals with the Fundamental Rights of citizens?"))
        val assignments = DraftAutoClassification.parseAssignments(
            """{"assignments":[{"index":1,"subject":"કાલ્પનિક વિષય","microthemes":["બનાવેલી થીમ"],"topic":"","questionType":"DIRECT_SINGLE_STATEMENT"}]}"""
        )
        val out = DraftAutoClassification.merge(batch, assignments, subjects, microthemes).single()
        // Nothing invented is stored: the subject came from the keyword pass instead.
        assertEquals(1L, out.subjectId)
        assertTrue(out.suggestedMicrothemeIds.none { it !in microthemes.map { m -> m.id } })
        assertEquals("DIRECT_SINGLE_STATEMENT", out.questionType)
    }

    @Test
    fun microthemesAreScopedToTheChosenSubject() {
        val batch = listOf(draft("સંસદ દ્વારા પસાર થતું બિલ"))
        val assignments = DraftAutoClassification.parseAssignments(
            """{"assignments":[{"index":1,"subject":"ભારતીય રાજવ્યવસ્થા","microthemes":["કમ્પ્યુટર અને ICT","સંસદ"],"topic":"","questionType":"DIRECT_SINGLE_STATEMENT"}]}"""
        )
        val out = DraftAutoClassification.merge(batch, assignments, subjects, microthemes).single()
        assertEquals(1L, out.subjectId)
        // "કમ્પ્યુટર અને ICT" belongs to another subject but is still a real row — mapped, not lost.
        assertTrue(102L in out.suggestedMicrothemeIds)
        assertTrue(out.suggestedMicrothemeIds.size <= 3)
    }

    @Test
    fun anUnknownQuestionTypeFallsBackToTheStructurePass() {
        val batch = listOf(draft("Consider the following statements:\n1. A\n2. B"))
        val assignments = DraftAutoClassification.parseAssignments(
            """{"assignments":[{"index":1,"subject":"","microthemes":[],"topic":"","questionType":"NOT_A_TYPE"}]}"""
        )
        val out = DraftAutoClassification.merge(batch, assignments, subjects, microthemes).single()
        assertEquals(
            OfflinePyqParsers.detectQuestionType(
                stem = batch[0].questionText,
                statements = batch[0].statements,
                options = linkedMapOf("A" to "a", "B" to "b", "C" to "c", "D" to "d"),
                detectedLanguage = "EN"
            ).code,
            out.questionType
        )
    }

    @Test
    fun aMissingAnswerStillLeavesTheQuestionClassified() {
        val batch = listOf(draft("સંસદની બે સદનો નામ જણાવો."))
        val out = DraftAutoClassification.merge(batch, emptyList(), subjects, microthemes).single()
        assertEquals(1L, out.subjectId)
        assertTrue(out.questionType.isNotBlank())
    }

    @Test
    fun theAnswerIsReadEvenWhenItIsFencedOrIndexedFromZero() {
        val fenced = DraftAutoClassification.parseAssignments(
            "```json\n{\"assignments\":[{\"index\":0,\"subject\":\"Polity\",\"microthemes\":\"સંસદ\",\"topic\":\"સંસદ\",\"type\":\"DIRECT_SINGLE_STATEMENT\"}]}\n```"
        ).single()
        assertEquals("Polity", fenced.subject)
        assertEquals(listOf("સંસદ"), fenced.microthemes)
        assertEquals("DIRECT_SINGLE_STATEMENT", fenced.questionType)
        // A bare array is accepted too.
        val bare = DraftAutoClassification.parseAssignments(
            """[{"index":1,"subject":"Polity","microthemes":["સંસદ"],"topic":"સંસદ","questionType":"DIRECT_SINGLE_STATEMENT"}]"""
        )
        assertEquals(1, bare.size)
    }

    @Test
    fun thePromptCarriesTheRealCatalogAndTheQuestionText() {
        val prompt = DraftAutoClassification.promptFor(
            listOf(draft("કમ્પ્યુટર વાયરસ શું છે?")),
            subjects,
            microthemes
        )
        assertTrue(prompt.contains("ભારતીય રાજવ્યવસ્થા"))
        assertTrue(prompt.contains("કમ્પ્યુટર અને ICT"))
        assertTrue(prompt.contains("કમ્પ્યુટર વાયરસ શું છે?"))
        assertTrue(prompt.contains("DIRECT_SINGLE_STATEMENT"))
    }

    // ---------- the imported file name is never the question's સોર્સ ----------

    @Test
    fun aFileLabelBecomesAnEmptySource() {
        val d = draft("Q").copy(sourceLabel = "ICT Officer 2026.pdf", sourceFromFile = true, correctOption = "B")
        assertEquals("", OfflineImportSavePolicy.sourceForSave(d))
        assertEquals("", OfflineImportSavePolicy.officialKeyReferenceForSave(d))
    }

    @Test
    fun aWrittenSourceIsKept() {
        val d = draft("Q").copy(sourceLabel = "GPSC 2023 Paper", sourceFromFile = false, correctOption = "B")
        assertEquals("GPSC 2023 Paper", OfflineImportSavePolicy.sourceForSave(d))
        assertEquals("Source: GPSC 2023 Paper", OfflineImportSavePolicy.officialKeyReferenceForSave(d))
        // No answer printed → no key reference even with a source.
        assertEquals("", OfflineImportSavePolicy.officialKeyReferenceForSave(d.copy(correctOption = "")))
    }

    @Test
    fun aSourceTypedInTheDefaultsOrEditorWinsOverTheFileName() {
        val fromFile = draft("Q").copy(sourceLabel = "photo_scan.jpg", sourceFromFile = true)
        // Typed in ડિફોલ્ટ માહિતી
        val withDefault = ImportFieldDefaults(source = "GPSC 2024").applyTo(fromFile)
        assertEquals("GPSC 2024", OfflineImportSavePolicy.sourceForSave(withDefault))
        assertFalse(withDefault.sourceFromFile)
        // Blank defaults keep the flag, so the file name still never becomes the source.
        val untouched = ImportFieldDefaults(paper = "GS1").applyTo(fromFile)
        assertTrue(untouched.sourceFromFile)
        assertEquals("", OfflineImportSavePolicy.sourceForSave(untouched))
    }
}
