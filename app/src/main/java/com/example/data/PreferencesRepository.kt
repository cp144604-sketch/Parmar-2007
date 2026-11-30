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

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "tara_preferences")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val VOICE_PROFILE = stringPreferencesKey("voice_profile")
        val PERSONA_STYLE = stringPreferencesKey("persona_style")
        val LANGUAGE = stringPreferencesKey("language")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val USE_GEMINI_VOICE = booleanPreferencesKey("use_gemini_voice")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val BACKGROUND_LOCK_SCREEN_ENABLED = booleanPreferencesKey("background_lock_screen_enabled")
    }

    val userPreferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            voiceProfile = prefs[Keys.VOICE_PROFILE]?.let { name ->
                TaraVoiceProfile.entries.firstOrNull { it.name == name }
            } ?: TaraVoiceProfile.SULAFAT,
            personaStyle = prefs[Keys.PERSONA_STYLE]?.let { name ->
                TaraPersonaStyle.entries.firstOrNull { it.name == name }
            } ?: TaraPersonaStyle.LOVING_FRIEND,
            language = prefs[Keys.LANGUAGE]?.let { name ->
                VoiceLanguage.entries.firstOrNull { it.name == name }
            } ?: VoiceLanguage.AUTO,
            autoSpeakEnabled = prefs[Keys.AUTO_SPEAK] ?: true,
            useGeminiNaturalVoice = prefs[Keys.USE_GEMINI_VOICE] ?: true,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: true,
            backgroundLockScreenEnabled = prefs[Keys.BACKGROUND_LOCK_SCREEN_ENABLED] ?: true
        )
    }

    suspend fun setVoiceProfile(profile: TaraVoiceProfile) {
        context.dataStore.edit { it[Keys.VOICE_PROFILE] = profile.name }
    }

    suspend fun setPersonaStyle(style: TaraPersonaStyle) {
        context.dataStore.edit { it[Keys.PERSONA_STYLE] = style.name }
    }

    suspend fun setLanguage(language: VoiceLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setUseGeminiVoice(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_GEMINI_VOICE] = enabled }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.dataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.75f, 1.35f) }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setBackgroundLockScreenEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BACKGROUND_LOCK_SCREEN_ENABLED] = enabled }
    }
}
