package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * GPSC prelims paper of 2025 — Advt No. 240/2024-25, exam held 20-04-2025, Series M —
 * supplied by the user as the text file "GPSC 2025" (it declares the paper id
 * "GPSC-240-2025") and completed from the printed question paper PDF, shipped as an asset
 * and added to the PYQ bank once per install.
 *
 * Answers come from the Commission's own Final Answer Key of 05-07-2025, Series M:
 * a cancelled question carries an empty answer with [Question.needsReview] set, and a
 * question the key accepts two options for stores the first one with a note naming both.
 *
 * The 2026 GPSC paper is a separate asset ([Gpsc2026PyqBank]): the two papers share the
 * "GPSC" exam row but are kept apart by examYear and by their distinct source names, so
 * no question of one year can ever be filed under the other.
 */
@Serializable
data class Gpsc2025PyqBank(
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
        const val ASSET_PATH = "pyq/gpsc_2025_240.json"
        const val VERSION = 1

        fun parse(json: String): Gpsc2025PyqBank = Json.decodeFromString(serializer(), json)
    }
}
