package com.example.data.seed

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * STI (State Tax Inspector, Class-3) prelims paper, ADV 28/2024-25 (2024), supplied by
 * the user, shipped as an asset and added to the PYQ bank once per install. Subjects
 * and microthemes are referenced by name/alias (not id) so they resolve safely against
 * a user-edited catalog; any subject or microtheme the catalog does not yet have is
 * created on the spot.
 */
@Serializable
data class StiPyqBank(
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
        const val ASSET_PATH = "pyq/sti_2024_adv28.json"

        /**
         * v2: Q127, Q128 and Q129 were missing from the supplied text file and have been
         * added from the user's photo of the printed paper, so the paper is now complete
         * at 200 questions. The bump makes existing installs re-run the bank insert;
         * questions already present are re-filed in place by content hash, so only the
         * three new ones are added and the user's own edits survive.
         *
         * v3: Q129's option (A) was mis-transcribed as "વિયાવાકી જંગલ"; the printed page
         * reads "મિયાવાકી જંગલ". The bump re-runs the bank so that AppRepository can
         * repair the stored row in place — see repairSti2024Q129Misprint().
         */
        const val VERSION = 3

        fun parse(json: String): StiPyqBank = Json.decodeFromString(serializer(), json)
    }
}
