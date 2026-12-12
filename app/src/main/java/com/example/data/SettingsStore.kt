package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gojoDataStore: DataStore<Preferences> by preferencesDataStore(name = "gojo_settings")

enum class AiProviderMode(val label: String, val shortTag: String, val subtitle: String) {
    GROK_PRIMARY_WITH_FALLBACK(
        label = "Grok Primary → Cloud AI",
        shortTag = "GROK / CLOUD",
        subtitle = "Uses your Grok Secure Backend first; seamlessly uses built-in Cloud AI when proxy URL is unset.",
    ),
    GROK_SECURE_BACKEND_ONLY(
        label = "Grok Secure Backend Only",
        shortTag = "GROK PROXY",
        subtitle = "Routes exclusively to your Grok Secure Backend server (no client-side API key).",
    ),
    CLOUD_AI_ONLY(
        label = "Built-in Cloud AI",
        shortTag = "CLOUD AI",
        subtitle = "Zero-key Cloud AI brain authenticated via App Check.",
    ),
}

enum class SpeechLanguageMode(val label: String, val localeTag: String) {
    AUTO("Auto (Hinglish / EN / HI)", "en-IN"),
    HINDI("Hindi (हिन्दी)", "hi-IN"),
    ENGLISH("English (India / Global)", "en-IN"),
}

data class GojoSettings(
    val aiProviderMode: AiProviderMode = AiProviderMode.GROK_PRIMARY_WITH_FALLBACK,
    val grokBackendUrl: String = "",
    val grokModelName: String = "grok-3-mini",
    val grokProxyToken: String = "",
    val wakeWordEnabled: Boolean = true,
    val continuousModeEnabled: Boolean = true,
    val autoSpeakEnabled: Boolean = true,
    val speechLanguage: SpeechLanguageMode = SpeechLanguageMode.AUTO,
    val voicePitch: Float = 0.86f,
    val voiceRate: Float = 1.02f,
)

class SettingsStore(private val context: Context) {

    private object Keys {
        val AI_PROVIDER_MODE = stringPreferencesKey("ai_provider_mode")
        val GROK_BACKEND_URL = stringPreferencesKey("grok_backend_url")
        val GROK_MODEL_NAME = stringPreferencesKey("grok_model_name")
        val GROK_PROXY_TOKEN = stringPreferencesKey("grok_proxy_token")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val CONTINUOUS_MODE_ENABLED = booleanPreferencesKey("continuous_mode_enabled")
        val AUTO_SPEAK_ENABLED = booleanPreferencesKey("auto_speak_enabled")
        val SPEECH_LANGUAGE = stringPreferencesKey("speech_language")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
    }

    val settingsFlow: Flow<GojoSettings> = context.gojoDataStore.data.map { prefs ->
        GojoSettings(
            aiProviderMode = prefs[Keys.AI_PROVIDER_MODE]?.let { raw ->
                runCatching { AiProviderMode.valueOf(raw) }.getOrNull()
            } ?: AiProviderMode.GROK_PRIMARY_WITH_FALLBACK,
            grokBackendUrl = prefs[Keys.GROK_BACKEND_URL].orEmpty(),
            grokModelName = prefs[Keys.GROK_MODEL_NAME]?.takeIf { it.isNotBlank() } ?: "grok-3-mini",
            grokProxyToken = prefs[Keys.GROK_PROXY_TOKEN].orEmpty(),
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            continuousModeEnabled = prefs[Keys.CONTINUOUS_MODE_ENABLED] ?: true,
            autoSpeakEnabled = prefs[Keys.AUTO_SPEAK_ENABLED] ?: true,
            speechLanguage = prefs[Keys.SPEECH_LANGUAGE]?.let { raw ->
                runCatching { SpeechLanguageMode.valueOf(raw) }.getOrNull()
            } ?: SpeechLanguageMode.AUTO,
            voicePitch = (prefs[Keys.VOICE_PITCH] ?: 0.86f).coerceIn(0.65f, 1.25f),
            voiceRate = (prefs[Keys.VOICE_RATE] ?: 1.02f).coerceIn(0.75f, 1.4f),
        )
    }

    suspend fun updateProviderMode(mode: AiProviderMode) {
        context.gojoDataStore.edit { it[Keys.AI_PROVIDER_MODE] = mode.name }
    }

    suspend fun updateGrokBackendConfig(url: String, model: String, token: String) {
        context.gojoDataStore.edit {
            it[Keys.GROK_BACKEND_URL] = url.trim()
            it[Keys.GROK_MODEL_NAME] = model.trim().ifBlank { "grok-3-mini" }
            it[Keys.GROK_PROXY_TOKEN] = token.trim()
        }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.gojoDataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setContinuousModeEnabled(enabled: Boolean) {
        context.gojoDataStore.edit { it[Keys.CONTINUOUS_MODE_ENABLED] = enabled }
    }

    suspend fun setAutoSpeakEnabled(enabled: Boolean) {
        context.gojoDataStore.edit { it[Keys.AUTO_SPEAK_ENABLED] = enabled }
    }

    suspend fun setSpeechLanguage(mode: SpeechLanguageMode) {
        context.gojoDataStore.edit { it[Keys.SPEECH_LANGUAGE] = mode.name }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.gojoDataStore.edit { it[Keys.VOICE_PITCH] = pitch.coerceIn(0.65f, 1.25f) }
    }

    suspend fun setVoiceRate(rate: Float) {
        context.gojoDataStore.edit { it[Keys.VOICE_RATE] = rate.coerceIn(0.75f, 1.4f) }
    }
}
