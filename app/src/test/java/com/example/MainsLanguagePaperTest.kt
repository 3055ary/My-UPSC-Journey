package com.example

import com.example.data.mains.EvaluationSetupConfig
import com.example.data.mains.MainsEvaluationRecord
import com.example.data.mains.MainsPaperType
import com.example.data.mains.MainsScoringMath
import com.example.data.mains.PaperCategory
import com.example.data.mains.languagePaperSectionFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Language Paper (UPSC Paper A — Gujarati / Paper B — English) selection +
 * language-bound verification (ભાષા પ્રમાણે ચકાસણી) regression coverage.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainsLanguagePaperTest {

    @Test
    fun languagePaperBindsEvaluationLanguageToThePaper() {
        val englishPaper = EvaluationSetupConfig(
            paperCategory = PaperCategory.LANGUAGE,
            paperType = MainsPaperType.LANG_EN,
            languageCode = "GU" // stale choice must NOT win
        )
        assertEquals("EN", englishPaper.languageOption.code)

        val gujaratiPaper = EvaluationSetupConfig(
            paperCategory = PaperCategory.LANGUAGE,
            paperType = MainsPaperType.LANG_GU,
            languageCode = "EN" // stale choice must NOT win
        )
        assertEquals("GU", gujaratiPaper.languageOption.code)

        // Non-language papers keep the user's language choice.
        val gsPaper = EvaluationSetupConfig(
            paperCategory = PaperCategory.GS,
            paperType = MainsPaperType.GS2,
            languageCode = "HI"
        )
        assertEquals("HI", gsPaper.languageOption.code)
    }

    @Test
    fun languagePaperMapsToFirestoreTypeBadgeAndDisplay() {
        val cfg = EvaluationSetupConfig(
            paperCategory = PaperCategory.LANGUAGE,
            paperType = MainsPaperType.LANG_EN
        )
        assertEquals(MainsPaperType.LANG_EN, cfg.effectivePaperTypeForFirestore)
        assertTrue(cfg.contextBadge.contains("English"))

        val record = MainsEvaluationRecord(
            paperCategory = "LANGUAGE",
            paperType = "LANG_EN"
        )
        assertTrue(record.resolvedPaperDisplay().contains("English"))

        val gujRecord = MainsEvaluationRecord(
            paperCategory = "LANGUAGE",
            paperType = "LANG_GU"
        )
        assertTrue(gujRecord.resolvedPaperDisplay().contains("Gujarati"))
    }

    @Test
    fun languagePaperRubricIsLanguageFocusedAndSumsTo100() {
        val guj = MainsScoringMath.expectedRubricSpec(MainsPaperType.LANG_GU, "પ્રસ્તાવના લખો.")
        assertEquals(100, guj.sumOf { it.second })
        assertTrue(guj.any { it.first.contains("Language Accuracy") })
        assertTrue(guj.any { it.first.contains("Vocabulary") })

        val eng = MainsScoringMath.expectedRubricSpec(MainsPaperType.LANG_EN, "Write an essay.")
        assertEquals(100, eng.sumOf { it.second })
    }

    @Test
    fun languagePaperTopperBandIsSane() {
        val (low, high, minutes) = MainsScoringMath.topperBenchmarkBand(15.0, MainsPaperType.LANG_EN)
        assertTrue(low in 0.25..15.0)
        assertTrue(high in low..15.0)
        assertTrue(minutes in 7..90)
    }

    @Test
    fun languagePaperSectionIsLanguageSpecific() {
        val eng = languagePaperSectionFor(MainsPaperType.LANG_EN)
        assertTrue(eng.contains("LANGUAGE PAPER MODE"))
        assertTrue(eng.contains("English"))
        assertTrue(eng.contains("Paper B"))

        val guj = languagePaperSectionFor(MainsPaperType.LANG_GU)
        assertTrue(guj.contains("Gujarati"))
        assertTrue(guj.contains("Paper A"))

        assertEquals("", languagePaperSectionFor(MainsPaperType.GS1))
        assertEquals("", languagePaperSectionFor(MainsPaperType.ESSAY))
    }

    @Test
    fun modelAnswerPromptCarriesLanguagePaperNoteOnlyWhenProvided() {
        val base = com.example.data.mains.buildMainsModelAnswerPrompt(
            questionText = "Q",
            examType = "UPSC",
            paperDisplay = "Language A (Gujarati)",
            maxMarks = 15.0,
            wordLimit = 250,
            directiveWord = "Write",
            languageName = "Gujarati",
            languageNative = "ગુજરાતી",
            learnedTopperBlock = ""
        )
        assertFalse(base.contains("LANGUAGE PAPER MODE"))

        val withNote = com.example.data.mains.buildMainsModelAnswerPrompt(
            questionText = "Q",
            examType = "UPSC",
            paperDisplay = "Language A (Gujarati)",
            maxMarks = 15.0,
            wordLimit = 250,
            directiveWord = "Write",
            languageName = "Gujarati",
            languageNative = "ગુજરાતી",
            learnedTopperBlock = "",
            languagePaperNote = languagePaperSectionFor(MainsPaperType.LANG_GU)
        )
        assertTrue(withNote.contains("LANGUAGE PAPER MODE"))
        assertTrue(withNote.contains("Gujarati"))
    }
}
