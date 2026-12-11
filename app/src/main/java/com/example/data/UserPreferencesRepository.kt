package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.dsp.ExportFormat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "silent_cut_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    EN("en"),
    AR("ar")
}

data class UserPreferences(
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val defaultThresholdDb: Float = -40f,
    val defaultMinSilenceSec: Float = 0.5f,
    val defaultPaddingMs: Int = 100,
    val defaultExportFormat: ExportFormat = ExportFormat.WAV,
    val lastOpenProjectId: String? = null
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val DEFAULT_THRESHOLD_DB = floatPreferencesKey("default_threshold_db")
        val DEFAULT_MIN_SILENCE_SEC = floatPreferencesKey("default_min_silence_sec")
        val DEFAULT_PADDING_MS = intPreferencesKey("default_padding_ms")
        val DEFAULT_EXPORT_FORMAT = stringPreferencesKey("default_export_format")
        val LAST_OPEN_PROJECT_ID = stringPreferencesKey("last_open_project_id")
    }

    private val syncPrefs by lazy {
        context.getSharedPreferences("silent_cut_sync", Context.MODE_PRIVATE)
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            UserPreferences(
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED]
                    ?: syncPrefs.getBoolean("onboarding_completed", false),
                themeMode = prefs[Keys.THEME_MODE]?.let {
                    runCatching { ThemeMode.valueOf(it) }.getOrNull()
                } ?: ThemeMode.LIGHT,
                appLanguage = prefs[Keys.APP_LANGUAGE]?.let {
                    runCatching { AppLanguage.valueOf(it) }.getOrNull()
                } ?: readLanguageSync(context),
                defaultThresholdDb = prefs[Keys.DEFAULT_THRESHOLD_DB] ?: -40f,
                defaultMinSilenceSec = prefs[Keys.DEFAULT_MIN_SILENCE_SEC] ?: 0.5f,
                defaultPaddingMs = prefs[Keys.DEFAULT_PADDING_MS] ?: 100,
                defaultExportFormat = prefs[Keys.DEFAULT_EXPORT_FORMAT]?.let {
                    runCatching { ExportFormat.valueOf(it) }.getOrNull()
                } ?: ExportFormat.WAV,
                lastOpenProjectId = prefs[Keys.LAST_OPEN_PROJECT_ID]?.takeIf { it.isNotBlank() }
            )
        }

    fun writeOnboardingSync(done: Boolean) {
        runCatching { syncPrefs.edit().putBoolean("onboarding_completed", done).apply() }
    }

    suspend fun setOnboardingCompleted(done: Boolean) {
        writeOnboardingSync(done)
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = done }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    fun writeAppLanguageSync(language: AppLanguage) {
        runCatching { syncPrefs.edit().putString("app_language", language.name).apply() }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        writeAppLanguageSync(language)
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    companion object {
        fun readLanguageSync(context: Context): AppLanguage {
            return runCatching {
                val raw = context.getSharedPreferences("silent_cut_sync", Context.MODE_PRIVATE)
                    .getString("app_language", null)
                raw?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM
            }.getOrDefault(AppLanguage.SYSTEM)
        }

        fun isOnboardingCompletedSync(context: Context): Boolean {
            return runCatching {
                context.getSharedPreferences("silent_cut_sync", Context.MODE_PRIVATE)
                    .getBoolean("onboarding_completed", false)
            }.getOrDefault(false)
        }
    }

    suspend fun setDefaultThresholdDb(db: Float) {
        context.dataStore.edit { it[Keys.DEFAULT_THRESHOLD_DB] = db.coerceIn(-60f, -10f) }
    }

    suspend fun setDefaultMinSilenceSec(sec: Float) {
        context.dataStore.edit { it[Keys.DEFAULT_MIN_SILENCE_SEC] = sec.coerceIn(0.2f, 2.0f) }
    }

    suspend fun setDefaultPaddingMs(ms: Int) {
        context.dataStore.edit { it[Keys.DEFAULT_PADDING_MS] = ms.coerceIn(0, 500) }
    }

    suspend fun setDefaultExportFormat(format: ExportFormat) {
        context.dataStore.edit { it[Keys.DEFAULT_EXPORT_FORMAT] = format.name }
    }

    suspend fun setLastOpenProjectId(id: String?) {
        context.dataStore.edit {
            if (id.isNullOrBlank()) it.remove(Keys.LAST_OPEN_PROJECT_ID)
            else it[Keys.LAST_OPEN_PROJECT_ID] = id
        }
    }
}
