package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A previous-year paper supplied by the user, shipped as an asset and added to the
 * PYQ bank once per install. Subjects and microthemes are referenced by name/alias
 * (not id) so they resolve safely against a user-edited catalog.
 */
@Serializable
data class PyqBank(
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

    /**
     * One shipped paper. [versionKey] remembers, per paper, that this install already
     * received it, so adding a new paper never restores questions deleted from an old one.
     */
    data class Bundle(val assetPath: String, val versionKey: String, val version: Int = 1)

    companion object {
        val DYSO_2025 = Bundle("pyq/dyso_2025_adv08.json", "dyso_bank_version")
        val STI_2024 = Bundle("pyq/sti_2024.json", "sti_bank_version")
        val BUNDLES = listOf(DYSO_2025, STI_2024)

        fun parse(json: String): PyqBank = Json.decodeFromString(serializer(), json)
    }
}
