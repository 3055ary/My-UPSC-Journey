package com.example.data.seed

/**
 * The bundled subject-wise UPSC PYQ bank (1,994 verbatim questions, 2008–2026) was removed
 * from the app — its questions must not appear in the PYQ bank any more.
 *
 * The 6 MB bank JSON is gone; all that is kept is the list of the content hashes the importer
 * stored for those rows ([ASSET_PATH], one 24-char hash per line). The one-time syllabus reset
 * uses them to find and delete the rows an older build already inserted, matching on the same
 * hash the importer wrote — so no other question is ever touched, and nothing is guessed from
 * the exam name (the UPSC CSAT bank stays).
 *
 * `RetiredUpscSubjectBankTest` recomputes every hash from the original bank (kept in
 * `tools/pyq/`, outside the APK) with the real QuestionHashes algorithm, so a wrong or
 * truncated list fails the build instead of leaving rows behind.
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
