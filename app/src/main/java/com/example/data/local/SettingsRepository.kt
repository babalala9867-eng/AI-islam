package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AppSettings
import com.example.domain.FontSizeOption
import com.example.domain.MadhhabFocus
import com.example.domain.ResponseStyle
import com.example.domain.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ai_islam_settings"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SIZE = stringPreferencesKey("font_size")
        val RESPONSE_STYLE = stringPreferencesKey("response_style")
        val MADHHAB_FOCUS = stringPreferencesKey("madhhab_focus")
        val SHOW_ARABIC_QUOTES = booleanPreferencesKey("show_arabic_quotes")
        val SHOW_SHAMELA_CITATIONS = booleanPreferencesKey("show_shamela_citations")
        val AUTO_SPEAK_REPLIES = booleanPreferencesKey("auto_speak_replies")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val FAST_MODE = booleanPreferencesKey("fast_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            fontSize = prefs[Keys.FONT_SIZE]?.let { runCatching { FontSizeOption.valueOf(it) }.getOrNull() }
                ?: FontSizeOption.MEDIUM,
            responseStyle = prefs[Keys.RESPONSE_STYLE]?.let { runCatching { ResponseStyle.valueOf(it) }.getOrNull() }
                ?: ResponseStyle.BALANCED,
            madhhabFocus = prefs[Keys.MADHHAB_FOCUS]?.let { runCatching { MadhhabFocus.valueOf(it) }.getOrNull() }
                ?: MadhhabFocus.ALL_COMPARATIVE,
            showArabicQuotes = prefs[Keys.SHOW_ARABIC_QUOTES] ?: true,
            showShamelaCitations = prefs[Keys.SHOW_SHAMELA_CITATIONS] ?: true,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false,
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            speechPitch = prefs[Keys.SPEECH_PITCH] ?: 1.0f,
            fastMode = prefs[Keys.FAST_MODE] ?: false,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true
        )
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = AppSettings(
                languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
                themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                    ?: ThemeMode.SYSTEM,
                fontSize = prefs[Keys.FONT_SIZE]?.let { runCatching { FontSizeOption.valueOf(it) }.getOrNull() }
                    ?: FontSizeOption.MEDIUM,
                responseStyle = prefs[Keys.RESPONSE_STYLE]?.let { runCatching { ResponseStyle.valueOf(it) }.getOrNull() }
                    ?: ResponseStyle.BALANCED,
                madhhabFocus = prefs[Keys.MADHHAB_FOCUS]?.let { runCatching { MadhhabFocus.valueOf(it) }.getOrNull() }
                    ?: MadhhabFocus.ALL_COMPARATIVE,
                showArabicQuotes = prefs[Keys.SHOW_ARABIC_QUOTES] ?: true,
                showShamelaCitations = prefs[Keys.SHOW_SHAMELA_CITATIONS] ?: true,
                autoSpeakReplies = prefs[Keys.AUTO_SPEAK_REPLIES] ?: false,
                speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
                speechPitch = prefs[Keys.SPEECH_PITCH] ?: 1.0f,
                fastMode = prefs[Keys.FAST_MODE] ?: false,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true
            )
            val updated = transform(current)
            prefs[Keys.LANGUAGE_CODE] = updated.languageCode
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.FONT_SIZE] = updated.fontSize.name
            prefs[Keys.RESPONSE_STYLE] = updated.responseStyle.name
            prefs[Keys.MADHHAB_FOCUS] = updated.madhhabFocus.name
            prefs[Keys.SHOW_ARABIC_QUOTES] = updated.showArabicQuotes
            prefs[Keys.SHOW_SHAMELA_CITATIONS] = updated.showShamelaCitations
            prefs[Keys.AUTO_SPEAK_REPLIES] = updated.autoSpeakReplies
            prefs[Keys.SPEECH_RATE] = updated.speechRate
            prefs[Keys.SPEECH_PITCH] = updated.speechPitch
            prefs[Keys.FAST_MODE] = updated.fastMode
            prefs[Keys.DYNAMIC_COLOR] = updated.dynamicColor
            prefs[Keys.HAPTIC_FEEDBACK] = updated.hapticFeedback
        }
    }
}
