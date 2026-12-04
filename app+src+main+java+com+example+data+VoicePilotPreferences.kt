package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voicePilotDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voice_pilot_preferences"
)

enum class SpeechLanguage(val tag: String?, val displayName: String) {
    UZBEK("uz-UZ", "O‘zbekcha (uz-UZ)"),
    ENGLISH("en-US", "English (en-US)"),
    RUSSIAN("ru-RU", "Русский (ru-RU)"),
    AUTO(null, "Qurilma tili (Avto)")
}

enum class AssistantMode {
    AUTO_SMART,
    AI_ONLY
}

data class VoicePilotSettings(
    val speechLanguage: SpeechLanguage = SpeechLanguage.UZBEK,
    val ttsEnabled: Boolean = true,
    val autoAiRouting: Boolean = true,
    val continuousListening: Boolean = false,
    val showNumbersOverlay: Boolean = false,
    val backgroundServiceEnabled: Boolean = false,
    val assistantMode: AssistantMode = AssistantMode.AUTO_SMART
)

class VoicePilotPreferences(private val context: Context) {

    private object Keys {
        val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
        val TTS_ENABLED = booleanPreferencesKey("tts_enabled")
        val AUTO_AI_ROUTING = booleanPreferencesKey("auto_ai_routing")
        val CONTINUOUS_LISTENING = booleanPreferencesKey("continuous_listening")
        val SHOW_NUMBERS_OVERLAY = booleanPreferencesKey("show_numbers_overlay")
        val BACKGROUND_SERVICE_ENABLED = booleanPreferencesKey("background_service_enabled")
        val ASSISTANT_MODE = stringPreferencesKey("assistant_mode")
    }

    val settingsFlow: Flow<VoicePilotSettings> = context.voicePilotDataStore.data.map { prefs ->
        val langName = prefs[Keys.SPEECH_LANGUAGE] ?: SpeechLanguage.UZBEK.name
        val modeName = prefs[Keys.ASSISTANT_MODE] ?: AssistantMode.AUTO_SMART.name
        VoicePilotSettings(
            speechLanguage = runCatching { SpeechLanguage.valueOf(langName) }
                .getOrDefault(SpeechLanguage.UZBEK),
            ttsEnabled = prefs[Keys.TTS_ENABLED] ?: true,
            autoAiRouting = prefs[Keys.AUTO_AI_ROUTING] ?: true,
            continuousListening = prefs[Keys.CONTINUOUS_LISTENING] ?: false,
            showNumbersOverlay = prefs[Keys.SHOW_NUMBERS_OVERLAY] ?: false,
            backgroundServiceEnabled = prefs[Keys.BACKGROUND_SERVICE_ENABLED] ?: false,
            assistantMode = runCatching { AssistantMode.valueOf(modeName) }
                .getOrDefault(AssistantMode.AUTO_SMART)
        )
    }

    suspend fun setSpeechLanguage(language: SpeechLanguage) {
        context.voicePilotDataStore.edit { it[Keys.SPEECH_LANGUAGE] = language.name }
    }

    suspend fun setTtsEnabled(enabled: Boolean) {
        context.voicePilotDataStore.edit { it[Keys.TTS_ENABLED] = enabled }
    }

    suspend fun setAutoAiRouting(enabled: Boolean) {
        context.voicePilotDataStore.edit { it[Keys.AUTO_AI_ROUTING] = enabled }
    }

    suspend fun setContinuousListening(enabled: Boolean) {
        context.voicePilotDataStore.edit { it[Keys.CONTINUOUS_LISTENING] = enabled }
    }

    suspend fun setShowNumbersOverlay(enabled: Boolean) {
        context.voicePilotDataStore.edit { it[Keys.SHOW_NUMBERS_OVERLAY] = enabled }
    }

    suspend fun setBackgroundServiceEnabled(enabled: Boolean) {
        context.voicePilotDataStore.edit { it[Keys.BACKGROUND_SERVICE_ENABLED] = enabled }
    }

    suspend fun setAssistantMode(mode: AssistantMode) {
        context.voicePilotDataStore.edit { it[Keys.ASSISTANT_MODE] = mode.name }
    }
}
