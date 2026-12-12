package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.DarkThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "upsc_journey_prefs")

data class UserPreferences(
    val userName: String = "વિદ્યાર્થી",
    val languageMode: String = "GU", // GU (Gujarati primary) or GU_EN (Gujarati + English)
    val darkThemeStyle: DarkThemeStyle = DarkThemeStyle.INDIGO_NIGHT,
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
    val fontScale: Float = 1.0f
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
}

class UserPreferencesRepository(private val context: Context) {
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
        val FONT_SCALE = floatPreferencesKey("font_scale")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val themeName = prefs[Keys.DARK_THEME_STYLE] ?: DarkThemeStyle.INDIGO_NIGHT.name
        val style = runCatching { DarkThemeStyle.valueOf(themeName) }.getOrDefault(DarkThemeStyle.INDIGO_NIGHT)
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
            fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f
        )
    }

    suspend fun updateUserName(name: String) {
        context.dataStore.edit { it[Keys.USER_NAME] = name.trim().ifEmpty { "વિદ્યાર્થી" } }
    }

    suspend fun updateLanguageMode(mode: String) {
        context.dataStore.edit { it[Keys.LANGUAGE_MODE] = mode }
    }

    suspend fun updateDarkThemeStyle(style: DarkThemeStyle) {
        context.dataStore.edit { it[Keys.DARK_THEME_STYLE] = style.name }
    }

    suspend fun updateFontScale(scale: Float) {
        context.dataStore.edit { it[Keys.FONT_SCALE] = scale }
    }

    suspend fun updateStudyTargets(studyMinutes: Int, flashcardTarget: Int, pyqTarget: Int) {
        context.dataStore.edit {
            it[Keys.DAILY_STUDY_TARGET_MINUTES] = studyMinutes.coerceIn(15, 960)
            it[Keys.DAILY_FLASHCARD_TARGET] = flashcardTarget.coerceIn(1, 500)
            it[Keys.DAILY_PYQ_TARGET] = pyqTarget.coerceIn(1, 300)
        }
    }

    suspend fun updateRevisionIntervals(csv: String) {
        context.dataStore.edit { it[Keys.REVISION_INTERVALS] = csv }
    }

    suspend fun updateNotificationSettings(enabled: Boolean, hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.NOTIFICATIONS_ENABLED] = enabled
            it[Keys.DAILY_REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.DAILY_REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun updateDashboardVisibility(showQuote: Boolean, showCountdown: Boolean, showQuickAccess: Boolean) {
        context.dataStore.edit {
            it[Keys.SHOW_QUOTE_CARD] = showQuote
            it[Keys.SHOW_COUNTDOWN_CARD] = showCountdown
            it[Keys.SHOW_QUICK_ACCESS] = showQuickAccess
        }
    }

    suspend fun nextQuote(totalQuotes: Int) {
        context.dataStore.edit {
            val current = it[Keys.QUOTE_INDEX] ?: 0
            it[Keys.QUOTE_INDEX] = (current + 1) % totalQuotes.coerceAtLeast(1)
        }
    }

    suspend fun recordStudyActivityDate(todayIso: String, yesterdayIso: String) {
        context.dataStore.edit {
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
        context.dataStore.edit { it[Keys.FATAL5_CRITERIA] = csv }
    }

    suspend fun updatePyqSeedVersion(version: Int) {
        context.dataStore.edit { it[Keys.PYQ_SEED_VERSION] = version }
    }

    suspend fun resetSettingsOnly() {
        context.dataStore.edit { it.clear() }
    }
}
