package com.example.data.seed

/**
 * The bundled subject-wise UPSC PYQ bank (1,994 verbatim questions, 2008–2026) was removed
 * from the app — its questions must not appear in the PYQ bank any more.
 *
 * Only the list of content hashes the importer stored for those rows is kept ([ASSET_PATH],
 * one 24-char hash per line). A one-time purge uses them to delete the rows that an older
 * build inserted, matching on the same hash the importer wrote — so no other question is
 * touched, and nothing is matched by exam name (the UPSC CSAT bank stays).
 */
object RetiredUpscSubjectBank {

    /** One 24-char content hash per line, sorted, distinct. */
    const val ASSET_PATH = "pyq/upsc_subjects_2008_2026_hashes.txt"

    /** Questions the removed bank carried (and therefore the number of hashes). */
    const val QUESTION_COUNT = 1994

    fun parse(raw: String): List<String> =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
}
