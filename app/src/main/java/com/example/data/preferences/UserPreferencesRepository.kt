package com.example.data.preferences

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.util.resilient
import com.example.ui.theme.DarkThemeStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import java.io.File
import java.util.concurrent.atomic.AtomicReference

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "upsc_journey_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class UserPreferences(
    val userName: String = "વિદ્યાર્થી",
    val languageMode: String = "GU", // GU (Gujarati primary) or GU_EN (Gujarati + English)
    val darkThemeStyle: DarkThemeStyle = DarkThemeStyle.UPSC_HERITAGE,
    val dailyStudyTargetMinutes: Int = 240,
    val dailyFlashcardTarget: Int = 25,
    val dailyPyqTarget: Int = 20,
    val revisionIntervalsCsv: String = "1,3,7,15,30",
    val notificationsEnabled: Boolean = true,
    val dailyReminderHour: Int = 8,
    val dailyReminderMinute: Int = 0,
    val showQuoteCard: Boolean = true,
    val showCountdownCard: Boolean = true,
    val showQuickAccessSection: Boolean = true,
    val currentQuoteIndex: Int = 0,
    val studyStreakDays: Int = 0,
    val lastStudyDateIso: String = "",
    val fatal5CriteriaCsv: String = "Introduction & Context,Core Structure & Subheadings,Data / Constitutional Articles / Committees,Diagrams / Flowcharts,Way Forward & Conclusion",
    val pyqSeedVersion: Int = 0,
    val dysoBankVersion: Int = 0,
    val stiBankVersion: Int = 0,
    val sti2026BankVersion: Int = 0,
    val gpsc2026BankVersion: Int = 0,
    val gpsc2025BankVersion: Int = 0,
    val upscCsatBankVersion: Int = 0,
    val civilsDailyBankVersion: Int = 0,
    val upscSubjectsBankVersion: Int = 0,
    /**
     * Version of the one-time "empty syllabus" cleanup (0 = never): every subject and
     * microtheme is deleted, the retired UPSC subject-wise bank's questions are removed, and
     * the questions that stay keep their text but lose their subject/microtheme.
     */
    val syllabusResetVersion: Int = 0,
    /**
     * Version of the subject catalog seed ([SubjectCatalogSeed] — the 21 subjects the user
     * asked for, in Prelims and Mains). 0 = never inserted on this install.
     */
    val subjectCatalogVersion: Int = 0,
    val initialCatalogSeeded: Boolean = false,
    val microthemeLinkRebuildDone: Boolean = false,
    val csatCatalogVersion: Int = 0,
    /**
     * Version of the one-time "CSAT themes only" plan
     * ([com.example.data.repository.AppRepository.applyCsatOnlyMicrothemePlanIfNeeded]): the
     * CSAT subject's 52 themes in Prelims and Mains, the app's CSAT questions filed under the
     * theme each one names, and every other microtheme deleted. 0 = never ran.
     */
    val csatOnlyPlanVersion: Int = 0,
    /**
     * Version of the user's topic → microtheme catalogue seed
     * ([com.example.data.repository.AppRepository.applySyllabusTopicSeedIfNeeded], data in
     * [com.example.data.seed.SyllabusTopicSeed]). 0 = never ran.
     */
    val syllabusTopicSeedVersion: Int = 0,
    val reasoningToCsatMoveVersion: Int = 0,
    val practiceLinkRecoveryDone: Boolean = false,
    val questionTypeBackfillVersion: Int = 0,
    /** Version of the one-time Prelims → Mains subject/microtheme copy (0 = never). */
    val mainsSyllabusCopyVersion: Int = 0,
    /** App version code whose legacy-PYQ auto-repair pass already ran (0 = never). */
    val pyqAutoRepairVersion: Int = 0,
    val fontScale: Float = 1.0f,
    /** Epoch millis of the last manual Google Drive backup from Home (0 = never). */
    val driveLastBackupAtMillis: Long = 0L,
    /** Size in bytes of the last Drive backup ZIP (0 = never). */
    val driveLastBackupBytes: Long = 0L,
    /** Epoch millis of the last Drive restore on this install (0 = never). */
    val driveLastRestoreAtMillis: Long = 0L,
    /** User-chosen Drive folder URI (system picker) for manual backup/restore.
     *  Legacy/local-folder path; Drive locations use [driveBackupFileUri]. */
    val driveFolderUri: String = "",
    /** Single backup file URI granted by the system picker (Drive path). */
    val driveBackupFileUri: String = "",
    /** Seed (bundled) subject ids the user deliberately deleted; startup seeding
     *  must never resurrect them. CSV of longs, "" = none. */
    val deletedBundledSubjectIdsCsv: String = "",
    /** User-added exam years (added on the Syllabus screen, shown in every
     *  year filter even before any question uses them). CSV of ints, "" = none. */
    val customExamYearsCsv: String = "",
    /** CivilsDaily microtheme book keys already imported into the bank, CSV, "" = none.
     *  Each book imports once so user edits/deletions are never overwritten. */
    val civilsDailyImportedBooksCsv: String = "",
    /**
     * App-wide Prelims/Mains switch the user picks on the Syllabus card's
     * સ્ટેજ પસંદગી pills (also the PYQ screens' stage selector). "ALL" = both stages,
     * "PRELIMS" = only the Prelims subjects/topics/microthemes/questions everywhere in
     * the app, "MAINS" = only the Mains ones. Persisted so the choice survives
     * restarts, and every screen follows the same stage.
     */
    val syllabusStageFilter: String = "ALL"
) {
    fun parsedRevisionIntervals(): List<Int> {
        return revisionIntervalsCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it > 0 }
            .ifEmpty { listOf(1, 3, 7, 15, 30) }
    }

    fun parsedFatal5Criteria(): List<String> {
        return fatal5CriteriaCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun deletedBundledSubjectIdSet(): Set<Long> =
        deletedBundledSubjectIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }.toSet()

    /** Book keys of the bundled CivilsDaily microtheme banks already imported. */
    fun civilsDailyImportedBookKeys(): Set<String> =
        civilsDailyImportedBooksCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()

    fun customExamYearList(): List<Int> =
        customExamYearsCsv.split(",").mapNotNull { it.trim().toIntOrNull() }
            .filter { it > 0 }.distinct().sortedDescending()
}

private const val TAG = "UserPreferencesRepo"

class UserPreferencesRepository internal constructor(
    private val dataStore: DataStore<Preferences>
) {
    constructor(context: Context) : this(context.dataStore)

    companion object {
        fun createForTesting(file: File): UserPreferencesRepository {
            return UserPreferencesRepository(
                PreferenceDataStoreFactory.create(
                    produceFile = { file },
                    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
                )
            )
        }
    }

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val LANGUAGE_MODE = stringPreferencesKey("language_mode")
        val DARK_THEME_STYLE = stringPreferencesKey("dark_theme_style")
        val DAILY_STUDY_TARGET_MINUTES = intPreferencesKey("daily_study_target_minutes")
        val DAILY_FLASHCARD_TARGET = intPreferencesKey("daily_flashcard_target")
        val DAILY_PYQ_TARGET = intPreferencesKey("daily_pyq_target")
        val REVISION_INTERVALS = stringPreferencesKey("revision_intervals")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DAILY_REMINDER_HOUR = intPreferencesKey("daily_reminder_hour")
        val DAILY_REMINDER_MINUTE = intPreferencesKey("daily_reminder_minute")
        val SHOW_QUOTE_CARD = booleanPreferencesKey("show_quote_card")
        val SHOW_COUNTDOWN_CARD = booleanPreferencesKey("show_countdown_card")
        val SHOW_QUICK_ACCESS = booleanPreferencesKey("show_quick_access")
        val QUOTE_INDEX = intPreferencesKey("quote_index")
        val STUDY_STREAK = intPreferencesKey("study_streak")
        val LAST_STUDY_DATE = stringPreferencesKey("last_study_date")
        val FATAL5_CRITERIA = stringPreferencesKey("fatal5_criteria")
        val PYQ_SEED_VERSION = intPreferencesKey("pyq_seed_version")
        val DYSO_BANK_VERSION = intPreferencesKey("dyso_bank_version")
        val STI_BANK_VERSION = intPreferencesKey("sti_bank_version")
        val STI_2026_BANK_VERSION = intPreferencesKey("sti_2026_bank_version")
        val GPSC_2026_BANK_VERSION = intPreferencesKey("gpsc_2026_bank_version")
        val GPSC_2025_BANK_VERSION = intPreferencesKey("gpsc_2025_bank_version")
        val UPSC_CSAT_BANK_VERSION = intPreferencesKey("upsc_csat_bank_version")
        val CIVILSDAILY_BANK_VERSION = intPreferencesKey("civilsdaily_bank_version")
        val UPSC_SUBJECTS_BANK_VERSION = intPreferencesKey("upsc_subjects_bank_version")
        val SYLLABUS_RESET_VERSION = intPreferencesKey("syllabus_reset_version")
        val SUBJECT_CATALOG_VERSION = intPreferencesKey("subject_catalog_version")
        val INITIAL_CATALOG_SEEDED = booleanPreferencesKey("initial_catalog_seeded")
        val MICROTHEME_LINK_REBUILD_DONE = booleanPreferencesKey("microtheme_link_rebuild_done")
        val CSAT_CATALOG_VERSION = intPreferencesKey("csat_catalog_version")
        val CSAT_ONLY_PLAN_VERSION = intPreferencesKey("csat_only_plan_version")
        val SYLLABUS_TOPIC_SEED_VERSION = intPreferencesKey("syllabus_topic_seed_version")
        val REASONING_TO_CSAT_MOVE_VERSION = intPreferencesKey("reasoning_to_csat_move_version")
        val PRACTICE_LINK_RECOVERY_DONE = booleanPreferencesKey("practice_link_recovery_done")
        val QUESTION_TYPE_BACKFILL_VERSION = intPreferencesKey("question_type_backfill_version")
        val MAINS_SYLLABUS_COPY_VERSION = intPreferencesKey("mains_syllabus_copy_version")
        val PYQ_AUTO_REPAIR_VERSION = intPreferencesKey("pyq_auto_repair_version")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val DRIVE_LAST_BACKUP_AT = longPreferencesKey("drive_last_backup_at")
        val DRIVE_LAST_BACKUP_BYTES = longPreferencesKey("drive_last_backup_bytes")
        val DRIVE_LAST_RESTORE_AT = longPreferencesKey("drive_last_restore_at")
        val DRIVE_FOLDER_URI = stringPreferencesKey("drive_folder_uri")
        val DRIVE_BACKUP_FILE_URI = stringPreferencesKey("drive_backup_file_uri")
        val DELETED_BUNDLED_SUBJECT_IDS = stringPreferencesKey("deleted_bundled_subject_ids")
        val CUSTOM_EXAM_YEARS = stringPreferencesKey("custom_exam_years")
        val CIVILSDAILY_IMPORTED_BOOKS = stringPreferencesKey("civilsdaily_imported_books")
        val SYLLABUS_STAGE_FILTER = stringPreferencesKey("syllabus_stage_filter")
    }

    /**
     * Last value that was read successfully. Served instead of crashing when the
     * DataStore file cannot be read (disk full, IO error, contention).
     */
    private val lastKnownPreferences = AtomicReference<UserPreferences?>(null)

    /**
     * The single preference stream the whole app collects (Compose tree + every
     * ViewModel). A raw `dataStore.data` throws on any read failure and, because it is
     * collected from the UI, that exception used to reach Android's default handler and
     * kill the process with no user action — the "app crashes by itself" report.
     * It is now retried and can never throw: on failure the last good snapshot (or
     * defaults) is emitted instead.
     */
    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val themeName = prefs[Keys.DARK_THEME_STYLE] ?: DarkThemeStyle.UPSC_HERITAGE.name
        val style = runCatching { DarkThemeStyle.valueOf(themeName) }.getOrDefault(DarkThemeStyle.UPSC_HERITAGE)
        UserPreferences(
            userName = prefs[Keys.USER_NAME] ?: "વિદ્યાર્થી",
            languageMode = prefs[Keys.LANGUAGE_MODE] ?: "GU",
            darkThemeStyle = style,
            dailyStudyTargetMinutes = prefs[Keys.DAILY_STUDY_TARGET_MINUTES] ?: 240,
            dailyFlashcardTarget = prefs[Keys.DAILY_FLASHCARD_TARGET] ?: 25,
            dailyPyqTarget = prefs[Keys.DAILY_PYQ_TARGET] ?: 20,
            revisionIntervalsCsv = prefs[Keys.REVISION_INTERVALS] ?: "1,3,7,15,30",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            dailyReminderHour = prefs[Keys.DAILY_REMINDER_HOUR] ?: 8,
            dailyReminderMinute = prefs[Keys.DAILY_REMINDER_MINUTE] ?: 0,
            showQuoteCard = prefs[Keys.SHOW_QUOTE_CARD] ?: true,
            showCountdownCard = prefs[Keys.SHOW_COUNTDOWN_CARD] ?: true,
            showQuickAccessSection = prefs[Keys.SHOW_QUICK_ACCESS] ?: true,
            currentQuoteIndex = prefs[Keys.QUOTE_INDEX] ?: 0,
            studyStreakDays = prefs[Keys.STUDY_STREAK] ?: 0,
            lastStudyDateIso = prefs[Keys.LAST_STUDY_DATE] ?: "",
            fatal5CriteriaCsv = prefs[Keys.FATAL5_CRITERIA]
                ?: "Introduction & Context,Core Structure & Subheadings,Data / Constitutional Articles / Committees,Diagrams / Flowcharts,Way Forward & Conclusion",
            pyqSeedVersion = prefs[Keys.PYQ_SEED_VERSION] ?: 0,
            dysoBankVersion = prefs[Keys.DYSO_BANK_VERSION] ?: 0,
            stiBankVersion = prefs[Keys.STI_BANK_VERSION] ?: 0,
            sti2026BankVersion = prefs[Keys.STI_2026_BANK_VERSION] ?: 0,
            gpsc2026BankVersion = prefs[Keys.GPSC_2026_BANK_VERSION] ?: 0,
            gpsc2025BankVersion = prefs[Keys.GPSC_2025_BANK_VERSION] ?: 0,
            upscCsatBankVersion = prefs[Keys.UPSC_CSAT_BANK_VERSION] ?: 0,
            civilsDailyBankVersion = prefs[Keys.CIVILSDAILY_BANK_VERSION] ?: 0,
            upscSubjectsBankVersion = prefs[Keys.UPSC_SUBJECTS_BANK_VERSION] ?: 0,
            syllabusResetVersion = prefs[Keys.SYLLABUS_RESET_VERSION] ?: 0,
            subjectCatalogVersion = prefs[Keys.SUBJECT_CATALOG_VERSION] ?: 0,
            initialCatalogSeeded = prefs[Keys.INITIAL_CATALOG_SEEDED] ?: false,
            microthemeLinkRebuildDone = prefs[Keys.MICROTHEME_LINK_REBUILD_DONE] ?: false,
            csatCatalogVersion = prefs[Keys.CSAT_CATALOG_VERSION] ?: 0,
            csatOnlyPlanVersion = prefs[Keys.CSAT_ONLY_PLAN_VERSION] ?: 0,
            syllabusTopicSeedVersion = prefs[Keys.SYLLABUS_TOPIC_SEED_VERSION] ?: 0,
            reasoningToCsatMoveVersion = prefs[Keys.REASONING_TO_CSAT_MOVE_VERSION] ?: 0,
            practiceLinkRecoveryDone = prefs[Keys.PRACTICE_LINK_RECOVERY_DONE] ?: false,
            questionTypeBackfillVersion = prefs[Keys.QUESTION_TYPE_BACKFILL_VERSION] ?: 0,
            mainsSyllabusCopyVersion = prefs[Keys.MAINS_SYLLABUS_COPY_VERSION] ?: 0,
            pyqAutoRepairVersion = prefs[Keys.PYQ_AUTO_REPAIR_VERSION] ?: 0,
            fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f,
            driveLastBackupAtMillis = prefs[Keys.DRIVE_LAST_BACKUP_AT] ?: 0L,
            driveLastBackupBytes = prefs[Keys.DRIVE_LAST_BACKUP_BYTES] ?: 0L,
            driveLastRestoreAtMillis = prefs[Keys.DRIVE_LAST_RESTORE_AT] ?: 0L,
            driveFolderUri = prefs[Keys.DRIVE_FOLDER_URI] ?: "",
            driveBackupFileUri = prefs[Keys.DRIVE_BACKUP_FILE_URI] ?: "",
            deletedBundledSubjectIdsCsv = prefs[Keys.DELETED_BUNDLED_SUBJECT_IDS] ?: "",
            customExamYearsCsv = prefs[Keys.CUSTOM_EXAM_YEARS] ?: "",
            civilsDailyImportedBooksCsv = prefs[Keys.CIVILSDAILY_IMPORTED_BOOKS] ?: "",
            syllabusStageFilter = prefs[Keys.SYLLABUS_STAGE_FILTER] ?: "ALL"
        )
    }
        .onEach { lastKnownPreferences.set(it) }
        .resilient(
            tag = "UserPreferences",
            isRecoverable = { error -> error !is CancellationException },
            fallback = { lastKnownPreferences.get() ?: UserPreferences() }
        )

    /**
     * Every preference write funnels through here. A write can fail (no space left,
     * IO error, DataStore contention) and the old code let that exception escape in
     * whichever coroutine triggered it — often the UI scope — which crashed the app
     * while the user was simply toggling a setting. A failed write now keeps the last
     * good value on disk and is logged instead of killing the process.
     */
    private suspend fun prefsEdit(block: (MutablePreferences) -> Unit) {
        runCatching { dataStore.edit(block) }
            .onFailure { error -> Log.w(TAG, "Preference write failed: ${error.message}", error) }
    }

    suspend fun updateUserName(name: String) {
        prefsEdit { it[Keys.USER_NAME] = name.trim().ifEmpty { "વિદ્યાર્થી" } }
    }

    /**
     * Persists the app-wide Prelims/Mains switch. Anything other than the two
     * stage names falls back to "ALL" so a corrupt value can never hide both
     * stages' data at once.
     */
    suspend fun updateSyllabusStageFilter(stage: String) {
        val safe = when (stage) {
            "PRELIMS", "MAINS" -> stage
            else -> "ALL"
        }
        prefsEdit { it[Keys.SYLLABUS_STAGE_FILTER] = safe }
    }

    suspend fun updateLanguageMode(mode: String) {
        prefsEdit { it[Keys.LANGUAGE_MODE] = mode }
    }

    suspend fun updateDarkThemeStyle(style: DarkThemeStyle) {
        prefsEdit { it[Keys.DARK_THEME_STYLE] = style.name }
    }

    suspend fun updateFontScale(scale: Float) {
        prefsEdit { it[Keys.FONT_SCALE] = scale }
    }

    suspend fun updateStudyTargets(studyMinutes: Int, flashcardTarget: Int, pyqTarget: Int) {
        prefsEdit {
            it[Keys.DAILY_STUDY_TARGET_MINUTES] = studyMinutes.coerceIn(15, 960)
            it[Keys.DAILY_FLASHCARD_TARGET] = flashcardTarget.coerceIn(1, 500)
            it[Keys.DAILY_PYQ_TARGET] = pyqTarget.coerceIn(1, 300)
        }
    }

    suspend fun updateRevisionIntervals(csv: String) {
        prefsEdit { it[Keys.REVISION_INTERVALS] = csv }
    }

    suspend fun updateNotificationSettings(enabled: Boolean, hour: Int, minute: Int) {
        prefsEdit {
            it[Keys.NOTIFICATIONS_ENABLED] = enabled
            it[Keys.DAILY_REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.DAILY_REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun updateDashboardVisibility(showQuote: Boolean, showCountdown: Boolean, showQuickAccess: Boolean) {
        prefsEdit {
            it[Keys.SHOW_QUOTE_CARD] = showQuote
            it[Keys.SHOW_COUNTDOWN_CARD] = showCountdown
            it[Keys.SHOW_QUICK_ACCESS] = showQuickAccess
        }
    }

    suspend fun nextQuote(totalQuotes: Int) {
        prefsEdit {
            val current = it[Keys.QUOTE_INDEX] ?: 0
            it[Keys.QUOTE_INDEX] = (current + 1) % totalQuotes.coerceAtLeast(1)
        }
    }

    suspend fun recordStudyActivityDate(todayIso: String, yesterdayIso: String) {
        prefsEdit {
            val last = it[Keys.LAST_STUDY_DATE] ?: ""
            val streak = it[Keys.STUDY_STREAK] ?: 0
            when (last) {
                todayIso -> Unit
                yesterdayIso -> {
                    it[Keys.STUDY_STREAK] = streak + 1
                    it[Keys.LAST_STUDY_DATE] = todayIso
                }
                else -> {
                    it[Keys.STUDY_STREAK] = 1
                    it[Keys.LAST_STUDY_DATE] = todayIso
                }
            }
        }
    }

    suspend fun updateFatal5Criteria(csv: String) {
        prefsEdit { it[Keys.FATAL5_CRITERIA] = csv }
    }

    suspend fun updatePyqSeedVersion(version: Int) {
        prefsEdit { it[Keys.PYQ_SEED_VERSION] = version }
    }

    suspend fun updateDysoBankVersion(version: Int) {
        prefsEdit { it[Keys.DYSO_BANK_VERSION] = version }
    }

    suspend fun updateStiBankVersion(version: Int) {
        prefsEdit { it[Keys.STI_BANK_VERSION] = version }
    }

    suspend fun updateSti2026BankVersion(version: Int) {
        prefsEdit { it[Keys.STI_2026_BANK_VERSION] = version }
    }

    suspend fun updateGpsc2026BankVersion(version: Int) {
        prefsEdit { it[Keys.GPSC_2026_BANK_VERSION] = version }
    }

    suspend fun updateGpsc2025BankVersion(version: Int) {
        prefsEdit { it[Keys.GPSC_2025_BANK_VERSION] = version }
    }

    suspend fun updateQuestionTypeBackfillVersion(version: Int) {
        prefsEdit { it[Keys.QUESTION_TYPE_BACKFILL_VERSION] = version }
    }

    suspend fun updateUpscCsatBankVersion(version: Int) {
        prefsEdit { it[Keys.UPSC_CSAT_BANK_VERSION] = version }
    }

    suspend fun updateUpscSubjectsBankVersion(version: Int) {
        prefsEdit { it[Keys.UPSC_SUBJECTS_BANK_VERSION] = version }
    }

    suspend fun updateSyllabusResetVersion(version: Int) {
        prefsEdit { it[Keys.SYLLABUS_RESET_VERSION] = version }
    }

    suspend fun updateSubjectCatalogVersion(version: Int) {
        prefsEdit { it[Keys.SUBJECT_CATALOG_VERSION] = version }
    }

    suspend fun updateInitialCatalogSeeded(seeded: Boolean) {
        prefsEdit { it[Keys.INITIAL_CATALOG_SEEDED] = seeded }
    }

    suspend fun updateMicrothemeLinkRebuildDone(done: Boolean) {
        prefsEdit { it[Keys.MICROTHEME_LINK_REBUILD_DONE] = done }
    }

    suspend fun updateCsatCatalogVersion(version: Int) {
        prefsEdit { it[Keys.CSAT_CATALOG_VERSION] = version }
    }

    suspend fun updateCsatOnlyPlanVersion(version: Int) {
        prefsEdit { it[Keys.CSAT_ONLY_PLAN_VERSION] = version }
    }

    suspend fun updateSyllabusTopicSeedVersion(version: Int) {
        prefsEdit { it[Keys.SYLLABUS_TOPIC_SEED_VERSION] = version }
    }

    suspend fun updateDriveBackupRecord(atMillis: Long, bytes: Long, folderUri: String? = null) {
        prefsEdit {
            it[Keys.DRIVE_LAST_BACKUP_AT] = atMillis
            it[Keys.DRIVE_LAST_BACKUP_BYTES] = bytes
            if (folderUri != null) {
                it[Keys.DRIVE_FOLDER_URI] = folderUri
            }
        }
    }

    suspend fun updateDriveBackupFileUri(fileUri: String) {
        prefsEdit { it[Keys.DRIVE_BACKUP_FILE_URI] = fileUri }
    }

    suspend fun updateDeletedBundledSubjectIds(ids: Set<Long>) {
        prefsEdit { it[Keys.DELETED_BUNDLED_SUBJECT_IDS] = ids.sorted().joinToString(",") }
    }

    suspend fun updateCivilsDailyImportedBookKeys(keys: Collection<String>) {
        prefsEdit {
            it[Keys.CIVILSDAILY_IMPORTED_BOOKS] =
                keys.map { k -> k.trim() }.filter { k -> k.isNotBlank() }.distinct().joinToString(",")
        }
    }

    suspend fun setCivilsDailyBankVersion(version: Int) {
        prefsEdit { it[Keys.CIVILSDAILY_BANK_VERSION] = version }
    }

    suspend fun addCustomExamYear(year: Int) {
        if (year <= 0) return
        prefsEdit { p ->
            val current = (p[Keys.CUSTOM_EXAM_YEARS] ?: "").split(",")
                .mapNotNull { it.trim().toIntOrNull() }.filter { it > 0 }.toSet()
            p[Keys.CUSTOM_EXAM_YEARS] = (current + year).sorted().joinToString(",")
        }
    }

    suspend fun removeCustomExamYear(year: Int) {
        prefsEdit { p ->
            val current = (p[Keys.CUSTOM_EXAM_YEARS] ?: "").split(",")
                .mapNotNull { it.trim().toIntOrNull() }.filter { it > 0 }.toSet()
            p[Keys.CUSTOM_EXAM_YEARS] = (current - year).sorted().joinToString(",")
        }
    }

    suspend fun updateCustomExamYears(years: Collection<Int>) {
        prefsEdit {
            it[Keys.CUSTOM_EXAM_YEARS] = years.filter { y -> y > 0 }.distinct().sorted().joinToString(",")
        }
    }

    suspend fun updateDriveFolderUri(folderUri: String) {
        prefsEdit { it[Keys.DRIVE_FOLDER_URI] = folderUri }
    }

    suspend fun updateDriveRestoreRecord(atMillis: Long) {
        prefsEdit { it[Keys.DRIVE_LAST_RESTORE_AT] = atMillis }
    }

    suspend fun updateMainsSyllabusCopyVersion(version: Int) {
        prefsEdit { it[Keys.MAINS_SYLLABUS_COPY_VERSION] = version }
    }

    suspend fun updateReasoningToCsatMoveVersion(version: Int) {
        prefsEdit { it[Keys.REASONING_TO_CSAT_MOVE_VERSION] = version }
    }

    suspend fun updatePracticeLinkRecoveryDone(done: Boolean) {
        prefsEdit { it[Keys.PRACTICE_LINK_RECOVERY_DONE] = done }
    }

    suspend fun updatePyqAutoRepairVersion(versionCode: Int) {
        prefsEdit { it[Keys.PYQ_AUTO_REPAIR_VERSION] = versionCode }
    }

    suspend fun resetSettingsOnly() {
        prefsEdit { it.clear() }
    }
}
