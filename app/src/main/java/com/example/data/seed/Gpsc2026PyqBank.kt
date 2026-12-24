package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * GPSC prelims paper of 2026, supplied by the user as the text file "GPSC 2026"
 * (it declares SOURCE "GPSC 05-2026"), shipped as an asset and added to the PYQ bank once
 * per install. Subjects and microthemes are referenced by name/alias (not id) so they
 * resolve safely against a user-edited catalog; any subject or microtheme the catalog
 * does not yet have is created on the spot.
 *
 * The 2025 GPSC paper is a separate asset ([Gpsc2025PyqBank] once it is added): the two
 * papers share the "GPSC" exam row but are kept apart by examYear and by their distinct
 * source names, so no question of one year can ever be filed under the other.
 */
@Serializable
data class Gpsc2026PyqBank(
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
        const val ASSET_PATH = "pyq/gpsc_2026_05.json"
        const val VERSION = 1

        fun parse(json: String): Gpsc2026PyqBank = Json.decodeFromString(serializer(), json)
    }
}
