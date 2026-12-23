package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * STI (State Tax Inspector, Class-3) prelims paper, ADV 27/2025-26 (2026), supplied by
 * the user, shipped as an asset and added to the PYQ bank once per install. Subjects
 * and microthemes are referenced by name/alias (not id) so they resolve safely against
 * a user-edited catalog; any subject or microtheme the catalog does not yet have is
 * created on the spot.
 */
@Serializable
data class Sti2026PyqBank(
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
        val microtheme: String
    )

    companion object {
        const val ASSET_PATH = "pyq/sti_2026_adv27.json"
        const val VERSION = 1

        fun parse(json: String): Sti2026PyqBank = Json.decodeFromString(serializer(), json)
    }
}
