package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * UPSC Prelims subject-wise PYQ bank (2008-2026), shipped as an asset and added
 * to the PYQ bank once per install. 1,994 questions across 12 subjects and 225
 * microthemes, covering every year from 2008 to 2026.
 *
 * Each question carries its own [year] because the bank spans 19 years, so the
 * (contentHash, examYear) dedup key is per-question, not per-bank.
 *
 * Subjects and microthemes are referenced by name/alias (not id) so they resolve
 * safely against a user-edited catalog; any subject or microtheme the catalog does
 * not yet have is created on the spot.
 */
@Serializable
data class UpscSubjectsPyqBank(
    val exam: String,
    val examYear: Int,
    val source: String,
    val subjects: List<Subject>,
    val microthemes: List<Microtheme>,
    val questions: List<Question>
) {
    @Serializable
    data class Subject(val englishAlias: String, val name: String)

    /** [subject] is the owning subject's English alias. */
    @Serializable
    data class Microtheme(val subject: String, val name: String, val englishAlias: String)

    @Serializable
    data class Question(
        val question: String,
        val optionA: String,
        val optionB: String,
        val optionC: String,
        val optionD: String,
        val answer: String,
        val explanation: String,
        val needsReview: Boolean,
        val page: Int,
        val subject: String,
        val microtheme: String,
        val year: Int
    )

    companion object {
        const val ASSET_PATH = "pyq/upsc_subjects_2008_2026.json"

        /** v1: first shipment of the UPSC subject-wise 2008-2026 bank. */
        const val VERSION = 1

        fun parse(json: String): UpscSubjectsPyqBank = Json.decodeFromString(serializer(), json)
    }
}
