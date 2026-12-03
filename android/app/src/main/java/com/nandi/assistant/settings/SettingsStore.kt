package com.nandi.assistant.settings

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nandi.assistant.brand.BrandConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the voice session reads when it connects. Values are validated against [AssistantOptions] on load. */
data class AssistantSettings(
    val assistantName: String = DEFAULT_ASSISTANT_NAME,
    val voiceName: String = AssistantOptions.defaultVoice,
    val languageCode: String = AssistantOptions.defaultLanguageCode,
    val liveModel: String = AssistantOptions.defaultLiveModel,
    val micSensitivity: MicSensitivity = MicSensitivity.MEDIUM,
    val bargeInEnabled: Boolean = true,
    val sessionMinutes: Int = AssistantOptions.defaultSessionMinutes,
    val telemetryEnabled: Boolean = false,
    val topChunks: Int = AssistantOptions.defaultTopChunks,
    val matchStrictness: MatchStrictness = MatchStrictness.BALANCED,
    val nearbySections: Boolean = true,
    val thinkingLevel: AssistantOptions.ThinkingLevel = AssistantOptions.ThinkingLevel.MINIMAL,
    /** True when [voiceName] was picked from Google's online voice library, which is only asked for male voices. */
    val libraryVoice: Boolean = false
) {
    companion object {
        const val DEFAULT_ASSISTANT_NAME = BrandConfig.ASSISTANT_NAME
    }
}

// A damaged settings file starts again from the defaults instead of closing the app on every read.
private val Context.settingsDataStore by preferencesDataStore(
    name = "nandi_settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext private val context: Context) {

    private object Keys {
        val voice = stringPreferencesKey("voice_name")
        val libraryVoice = booleanPreferencesKey("voice_from_library")
        val thinking = stringPreferencesKey("thinking_level")
        val language = stringPreferencesKey("language_code")
        val model = stringPreferencesKey("live_model")
        val mic = stringPreferencesKey("mic_sensitivity")
        val bargeIn = booleanPreferencesKey("barge_in")
        val sessionMinutes = intPreferencesKey("session_minutes")
        val telemetry = booleanPreferencesKey("telemetry")
        val topChunks = intPreferencesKey("top_chunks")
        val strictness = stringPreferencesKey("match_strictness")
        val nearby = booleanPreferencesKey("nearby_sections")
    }

    val settings: Flow<AssistantSettings> = context.settingsDataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs ->
            val defaults = AssistantSettings()
            val fromLibrary = prefs[Keys.libraryVoice] == true && !prefs[Keys.voice].isNullOrBlank()
            AssistantSettings(
                // The name is part of the brand and is not changed inside the app.
                assistantName = defaults.assistantName,
                voiceName = prefs[Keys.voice]?.takeIf { fromLibrary || AssistantOptions.isApprovedVoice(it) } ?: defaults.voiceName,
                libraryVoice = fromLibrary,
                thinkingLevel = AssistantOptions.ThinkingLevel.fromStoredValue(prefs[Keys.thinking]),
                languageCode = prefs[Keys.language]?.takeIf(AssistantOptions::isApprovedLanguage) ?: defaults.languageCode,
                liveModel = prefs[Keys.model]?.takeIf(AssistantOptions::isApprovedLiveModel) ?: defaults.liveModel,
                micSensitivity = MicSensitivity.fromStoredValue(prefs[Keys.mic]),
                bargeInEnabled = prefs[Keys.bargeIn] ?: defaults.bargeInEnabled,
                sessionMinutes = prefs[Keys.sessionMinutes]?.takeIf(AssistantOptions::isApprovedSessionMinutes) ?: defaults.sessionMinutes,
                telemetryEnabled = prefs[Keys.telemetry] ?: defaults.telemetryEnabled,
                topChunks = prefs[Keys.topChunks]?.takeIf(AssistantOptions::isApprovedTopChunks) ?: defaults.topChunks,
                matchStrictness = MatchStrictness.fromStoredValue(prefs[Keys.strictness]),
                nearbySections = prefs[Keys.nearby] ?: defaults.nearbySections
            )
        }


    suspend fun setVoice(voiceName: String) {
        if (AssistantOptions.isApprovedVoice(voiceName)) context.settingsDataStore.edit {
            it[Keys.voice] = voiceName
            it[Keys.libraryVoice] = false
        }
    }

    /** For a voice that came from the online library, which the built-in list cannot check. */
    suspend fun setLibraryVoice(voiceId: String) {
        if (voiceId.isNotBlank()) context.settingsDataStore.edit {
            it[Keys.voice] = voiceId
            it[Keys.libraryVoice] = true
        }
    }

    suspend fun setThinkingLevel(level: AssistantOptions.ThinkingLevel) {
        context.settingsDataStore.edit { it[Keys.thinking] = level.name }
    }

    suspend fun setLanguage(code: String) {
        if (AssistantOptions.isApprovedLanguage(code)) context.settingsDataStore.edit { it[Keys.language] = code }
    }

    suspend fun setLiveModel(id: String) {
        if (AssistantOptions.isApprovedLiveModel(id)) context.settingsDataStore.edit { it[Keys.model] = id }
    }

    suspend fun setMicSensitivity(value: MicSensitivity) {
        context.settingsDataStore.edit { it[Keys.mic] = value.name }
    }

    suspend fun setBargeIn(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.bargeIn] = enabled }
    }

    suspend fun setSessionMinutes(minutes: Int) {
        if (AssistantOptions.isApprovedSessionMinutes(minutes)) context.settingsDataStore.edit { it[Keys.sessionMinutes] = minutes }
    }

    suspend fun setTopChunks(count: Int) {
        if (AssistantOptions.isApprovedTopChunks(count)) context.settingsDataStore.edit { it[Keys.topChunks] = count }
    }

    suspend fun setMatchStrictness(value: MatchStrictness) {
        context.settingsDataStore.edit { it[Keys.strictness] = value.name }
    }

    suspend fun setNearbySections(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.nearby] = enabled }
    }

    suspend fun setTelemetryEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.telemetry] = enabled }
    }
}
