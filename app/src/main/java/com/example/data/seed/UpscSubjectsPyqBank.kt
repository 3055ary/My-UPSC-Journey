package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Bundled UPSC Prelims PYQs (2008–2026, 1,994 questions) filed subject-wise.
 *
 * Every question text, option, answer, explanation, page, paper and source is stored
 * verbatim from the user's subject-wise UPSC files. `subject` and `microtheme` are the
 * Gujarati names of the built-in subjects and microthemes in [MicrothemeSeedData], so the
 * questions land in the matching microtheme (the TOPIC of each source record).
 * Statement lines are kept inside [Question.questionText] (not split out), so a question
 * whose stem repeats with different statements never collapses into another one.
 */
@Serializable
data class UpscSubjectsPyqBank(
    val version: Int = 1,
    val exam: String = "UPSC",
    val sourceTitle: String = "",
    val questionCount: Int = 0,
    val questions: List<Question>
) {
    @Serializable
    data class Question(
        val year: Int,
        val paper: String = "",
        val page: Int = 0,
        val sourcePdfName: String = "",
        val subject: String,
        val microtheme: String,
        val questionText: String,
        val optionA: String,
        val optionB: String,
        val optionC: String,
        val optionD: String,
        val correctOption: String = "",
        val explanation: String = "",
        val additionalNotes: String = "",
        val originalLanguage: String = "HI"
    )

    companion object {
        const val ASSET_PATH = "pyq/upsc_subjects_2008_2026.json"
        const val VERSION = 1

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String): UpscSubjectsPyqBank = json.decodeFromString(serializer(), raw)
    }
}
