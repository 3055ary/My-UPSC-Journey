package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Bundled 11-year verbatim Hindi UPSC Prelims CSAT (2014–2024, 874 solved questions) bank.
 * References the CSAT subject and its 52 built-in Gujarati microthemes by name/alias (not raw
 * id alone) so seeding resolves cleanly even on user-edited or re-homed catalogs.
 */
@Serializable
data class UpscCsatPyqBank(
    val version: Int = 1,
    val exam: String = "UPSC",
    val paper: String = "Prelims CSAT",
    val subjectEnglishAlias: String = "CSAT",
    val subjectName: String = "CSAT",
    val sourceTitle: String = "UPSC CSAT 11 YEARS(2014-2024) SOLVED Hindi",
    val language: String = "HI",
    val questionCount: Int = 0,
    val questions: List<Question>
) {
    @Serializable
    data class MicrothemeRef(
        val name: String,
        val englishAlias: String = "",
        val isPrimary: Boolean = false
    )

    @Serializable
    data class Question(
        val year: Int,
        val questionNumber: Int,
        val page: Int,
        val paper: String = "Prelims CSAT",
        val sourcePdfName: String,
        val sourceBook: String = "",
        val originalLanguage: String = "HI",
        val questionText: String,
        val optionA: String,
        val optionB: String,
        val optionC: String,
        val optionD: String,
        val correctOption: String,
        val explanation: String,
        val topicName: String,
        val primaryMicrotheme: String = "",
        val microthemes: List<MicrothemeRef> = emptyList(),
        val verificationStatus: String = "NOT_VERIFIED",
        val needsReview: Boolean = true,
        val richMediaJson: String = "{}"
    )

    companion object {
        const val ASSET_PATH = "pyq/upsc_csat_2014_2024_hi.json"
        const val VERSION = 2

        private val json = Json { ignoreUnknownKeys = true }

        fun parse(raw: String): UpscCsatPyqBank = json.decodeFromString(serializer(), raw)
    }
}
