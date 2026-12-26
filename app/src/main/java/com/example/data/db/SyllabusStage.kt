package com.example.data.db

/**
 * Prelims and Mains keep separate copies of every subject and microtheme in the
 * same tables. Prelims rows keep ids below [MAINS_SYLLABUS_ID_BASE]; a Mains copy
 * is the Prelims row's id + [MAINS_SYLLABUS_ID_BASE]. The id ranges never overlap,
 * so editing, moving or deleting a Mains row can never touch its Prelims twin, and
 * the existing Prelims queries and seed routines keep seeing only Prelims rows.
 */
const val MAINS_SYLLABUS_ID_BASE: Long = 1_000_000L

/** True for a subject or microtheme id that belongs to the Mains copy. */
fun isMainsSyllabusId(id: Long): Boolean = id >= MAINS_SYLLABUS_ID_BASE

/**
 * SQL that copies every Prelims subject into the Mains copy (idempotent: rows that
 * already have a Mains twin are skipped). Used by the v17 migration and by the
 * startup seed for fresh installs.
 */
object MainsSyllabusCopySql {
    const val BASE = 1000000

    val SUBJECTS: String = """
        INSERT INTO subjects (id, name, gujaratiName, paperTag, colorHex, sortOrder, isCustom,
            expectedMicrothemesCount, expectedHistoricalQsCount, examId, englishAlias)
        SELECT s.id + $BASE, s.name, s.gujaratiName, s.paperTag, s.colorHex,
            s.sortOrder, s.isCustom, s.expectedMicrothemesCount, s.expectedHistoricalQsCount,
            s.examId, s.englishAlias
        FROM subjects s
        WHERE s.id < $BASE
          AND NOT EXISTS (SELECT 1 FROM subjects m WHERE m.id = s.id + $BASE)
    """.trimIndent()

    /** Microthemes are copied with fresh progress (not bookmarked, not mastered). */
    val MICROTHEMES: String = """
        INSERT INTO microthemes (id, subjectId, srNo, name, historicalQuestionCount, notes,
            isBookmarked, isMastered, isCustom, englishAlias)
        SELECT t.id + $BASE, t.subjectId + $BASE, t.srNo, t.name, t.historicalQuestionCount, t.notes,
            0, 0, t.isCustom, t.englishAlias
        FROM microthemes t
        WHERE t.id < $BASE AND t.subjectId < $BASE
          AND NOT EXISTS (SELECT 1 FROM microthemes m WHERE m.id = t.id + $BASE)
    """.trimIndent()
}
