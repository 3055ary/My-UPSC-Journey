package com.example.data.diagnostics

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.db.UpscDatabase
import com.example.data.repository.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * The built-in auto-repair "bot". An installed Android app cannot rewrite
 * its own APK/code, so code-level defects are fixed by updates — but most
 * field failures are data defects (orphan links left by old migrations or
 * restores, resurrected deleted subjects, blank stages, stale cache), and
 * those this pass fixes automatically, idempotently, without ever deleting
 * user questions/content:
 *
 *  - orphan question↔microtheme links and pyq_links (pointing at missing rows)
 *  - microthemes whose subject no longer exists (unreachable rows only)
 *  - blank / wrongly-cased question stages (-> PRELIMS / MAINS)
 *  - bundled subjects the user deleted (tombstoned) that somehow reappeared
 *  - bundled subjects that are missing (re-seeded via the normal backfill)
 *  - cache files older than 7 days
 *
 * Every step is guarded: a failure is recorded to the diagnostics event log
 * (so it shows up in the Settings report) and never crashes the app. Runs
 * automatically from post-gate housekeeping (after a crash / daily) and on
 * demand from Settings → ડાયગ્નોસ્ટિક્સ. The outcome is persisted through
 * [CrashLogStore.recordRepair] so the report can show what was fixed.
 */
class AppSelfRepair(
    private val context: Context,
    private val db: UpscDatabase,
    private val repository: AppRepository,
    private val deletedBundledIds: suspend () -> Set<Long>,
) {

    data class RepairResult(val lines: List<String>, val totalFixes: Int) {
        /** Compact multiline outcome stored/displayed by diagnostics. */
        fun summary(): String = buildString {
            appendLine("કુલ સુધારા: $totalFixes")
            lines.forEach { appendLine("- $it") }
        }.trim()
    }

    suspend fun run(now: Long = System.currentTimeMillis()): RepairResult =
        withContext(Dispatchers.IO) {
            val lines = mutableListOf<String>()
            var totalFixes = 0

            // 1) Database referential/consistency repairs (raw SQL, idempotent).
            runCatching {
                totalFixes += runCoreSql(db.openHelper.writableDatabase, lines)
            }.onFailure { error ->
                lines += "⚠ database repair step failed (${error.javaClass.simpleName})"
                CrashLogStore.recordNonFatal("AutoRepair", error)
            }

            // 2) Tombstoned bundled subjects must stay deleted — if one is
            //    present again (old seed bug, restore edge), remove it through
            //    the normal cascade-safe delete path.
            runCatching {
                val tombstoned = deletedBundledIds()
                if (tombstoned.isNotEmpty()) {
                    val present = repository.subjectsFlow.first()
                    tombstoned.forEach { id ->
                        present.firstOrNull { it.id == id }?.let { entity ->
                            repository.deleteSubject(entity)
                            lines += "કાઢી નાખેલો bundled subject (id $id) ફરી દેખાયો હતો — દૂર કર્યો"
                            totalFixes++
                        }
                    }
                }
            }.onFailure { error ->
                lines += "⚠ deleted-subject check failed (${error.javaClass.simpleName})"
                CrashLogStore.recordNonFatal("AutoRepair", error)
            }

            // 3) Missing bundled subjects are restored by the normal seed
            //    backfill (which already respects tombstones).
            runCatching {
                val beforeIds = repository.subjectsFlow.first().map { it.id }.toSet()
                repository.ensureInitialSeedData()
                val restored = repository.subjectsFlow.first().map { it.id }.toSet() - beforeIds
                if (restored.isNotEmpty()) {
                    lines += "ખૂટતા bundled subjects પુનઃસ્થાપિત કર્યા: ${restored.size}"
                    totalFixes += restored.size
                }
            }.onFailure { error ->
                lines += "⚠ bundled seed restore failed (${error.javaClass.simpleName})"
                CrashLogStore.recordNonFatal("AutoRepair", error)
            }

            // 4) Stale cache sweep (files only, older than a week). Reported
            //    separately from data fixes so the count stays meaningful.
            runCatching {
                val (files, bytes) = cleanupStaleCache(now)
                if (files > 0) {
                    lines += "જૂની cache files સાફ કરી: $files files (${bytes / (1024 * 1024)} MB)"
                }
            }.onFailure { error ->
                lines += "⚠ cache cleanup failed (${error.javaClass.simpleName})"
                CrashLogStore.recordNonFatal("AutoRepair", error)
            }

            if (lines.isEmpty()) {
                lines += "કોઈ ખામી મળી નહીં ✓ બધું બરાબર છે"
            }
            val result = RepairResult(lines, totalFixes)
            CrashLogStore.recordRepair(
                context,
                result.summary(),
                now,
                // Only real fixes count as event-log noise; a 0-fix run is not a warning.
                // Genuine failures are already logged by recordNonFatal above.
                hadProblems = totalFixes > 0
            )
            result
        }

    private fun cleanupStaleCache(now: Long): Pair<Int, Long> {
        val cutoff = now - TimeUnit.DAYS.toMillis(7)
        var files = 0
        var bytes = 0L
        context.cacheDir.walkTopDown().forEach { file ->
            if (file.isFile && file.lastModified() in 1 until cutoff) {
                bytes += file.length()
                if (file.delete()) files++
            }
        }
        return files to bytes
    }

    companion object {
        /**
         * Referential + consistency SQL repairs. Kept separate (and operating
         * on any [SupportSQLiteDatabase]) so it can be unit-tested against a
         * bare SQLite file without Room FK enforcement getting in the way.
         * Returns the number of data fixes applied; appends Gujarati lines
         * describing each batch of fixes.
         */
        internal fun runCoreSql(sqlite: SupportSQLiteDatabase, lines: MutableList<String>): Int {
            var fixes = 0

            val orphanLinks = countRows(
                sqlite,
                "SELECT COUNT(*) FROM question_microtheme_links " +
                    "WHERE questionId NOT IN (SELECT id FROM pyq_questions) " +
                    "OR microthemeId NOT IN (SELECT id FROM microthemes)"
            )
            if (orphanLinks > 0) {
                sqlite.execSQL(
                    "DELETE FROM question_microtheme_links " +
                        "WHERE questionId NOT IN (SELECT id FROM pyq_questions) " +
                        "OR microthemeId NOT IN (SELECT id FROM microthemes)"
                )
                lines += "અનાથ question↔microtheme links દૂર કર્યા: $orphanLinks"
                fixes += orphanLinks.toInt()
            }

            val orphanPyqLinks = countRows(
                sqlite,
                "SELECT COUNT(*) FROM pyq_links " +
                    "WHERE sourceQuestionId NOT IN (SELECT id FROM pyq_questions) " +
                    "OR targetQuestionId NOT IN (SELECT id FROM pyq_questions)"
            )
            if (orphanPyqLinks > 0) {
                sqlite.execSQL(
                    "DELETE FROM pyq_links " +
                        "WHERE sourceQuestionId NOT IN (SELECT id FROM pyq_questions) " +
                        "OR targetQuestionId NOT IN (SELECT id FROM pyq_questions)"
                )
                lines += "અનાથ pyq_links દૂર કર્યા: $orphanPyqLinks"
                fixes += orphanPyqLinks.toInt()
            }

            // Orphan microthemes are unreachable (their subject is gone), but
            // never touch them when the subjects table is empty — that would
            // be a not-yet-seeded database, not corruption.
            val subjectCount = countRows(sqlite, "SELECT COUNT(*) FROM subjects")
            if (subjectCount > 0) {
                val orphanMicrothemes = countRows(
                    sqlite,
                    "SELECT COUNT(*) FROM microthemes WHERE subjectId NOT IN (SELECT id FROM subjects)"
                )
                if (orphanMicrothemes > 0) {
                    sqlite.execSQL(
                        "DELETE FROM question_microtheme_links WHERE microthemeId IN " +
                            "(SELECT id FROM microthemes WHERE subjectId NOT IN (SELECT id FROM subjects))"
                    )
                    sqlite.execSQL(
                        "DELETE FROM microthemes WHERE subjectId NOT IN (SELECT id FROM subjects)"
                    )
                    lines += "subject વગરના અનાથ microthemes દૂર કર્યા: $orphanMicrothemes"
                    fixes += orphanMicrothemes.toInt()
                }
            }

            var stageFixes = 0L
            val blankStage = countRows(
                sqlite,
                "SELECT COUNT(*) FROM pyq_questions WHERE TRIM(stage) = ''"
            )
            if (blankStage > 0) {
                sqlite.execSQL("UPDATE pyq_questions SET stage = 'PRELIMS' WHERE TRIM(stage) = ''")
                stageFixes += blankStage
            }
            val prelimsCase = countRows(
                sqlite,
                "SELECT COUNT(*) FROM pyq_questions " +
                    "WHERE LOWER(TRIM(stage)) = 'prelims' AND stage <> 'PRELIMS'"
            )
            if (prelimsCase > 0) {
                sqlite.execSQL(
                    "UPDATE pyq_questions SET stage = 'PRELIMS' " +
                        "WHERE LOWER(TRIM(stage)) = 'prelims' AND stage <> 'PRELIMS'"
                )
                stageFixes += prelimsCase
            }
            val mainsCase = countRows(
                sqlite,
                "SELECT COUNT(*) FROM pyq_questions " +
                    "WHERE LOWER(TRIM(stage)) = 'mains' AND stage <> 'MAINS'"
            )
            if (mainsCase > 0) {
                sqlite.execSQL(
                    "UPDATE pyq_questions SET stage = 'MAINS' " +
                        "WHERE LOWER(TRIM(stage)) = 'mains' AND stage <> 'MAINS'"
                )
                stageFixes += mainsCase
            }
            if (stageFixes > 0) {
                lines += "ખાલી/ખોટા stage વાળા questions સુધાર્યા: $stageFixes"
                fixes += stageFixes.toInt()
            }

            return fixes
        }

        private fun countRows(sqlite: SupportSQLiteDatabase, sql: String): Long =
            sqlite.query(sql).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
    }
}
