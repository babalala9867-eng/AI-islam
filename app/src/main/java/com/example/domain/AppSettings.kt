package com.example.domain

enum class ThemeMode(val labelKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark")
}

enum class FontSizeOption(val scale: Float, val displayName: String) {
    SMALL(0.9f, "Small"),
    MEDIUM(1.0f, "Medium"),
    LARGE(1.15f, "Large"),
    EXTRA_LARGE(1.3f, "Extra Large")
}

enum class ResponseStyle(val promptDirective: String) {
    CONCISE("Provide direct, concise, fast-to-read Islamic answers while retaining key Quran/Hadith or classical Shamela citations."),
    BALANCED("Provide clear, structured, well-balanced Islamic answers with brief evidence from Quran, authentic Sunnah, and classical Al-Maktaba Al-Shamela references."),
    SCHOLARLY("Provide thorough, scholarly Islamic answers referencing classical Al-Maktaba Al-Shamela volumes, mentioning scholarly opinions, Arabic textual evidences (matn), and precise book/chapter citations.")
}

enum class MadhhabFocus(val promptName: String, val displayLabel: String) {
    ALL_COMPARATIVE("all four major Sunni schools comparatively (Hanafi, Maliki, Shafi'i, Hanbali), highlighting agreement and well-known differences neutrally", "All / Comparative"),
    HANAFI("the Hanafi school (citing works like Radd al-Muhtar, Al-Hidayah, Badai' al-Sanai', Al-Fatawa al-Hindiyyah)", "Hanafi"),
    SHAFII("the Shafi'i school (citing works like Al-Majmu', Al-Umm, Minhaj al-Talibin, Mughni al-Muhtaj)", "Shafi'i"),
    MALIKI("the Maliki school (citing works like Al-Muwatta, Al-Mudawwanah, Mukhtasar Khalil, Al-Sharh al-Kabir)", "Maliki"),
    HANBALI("the Hanbali school (citing works like Al-Mughni, Al-Insaf, Kashshaf al-Qina', Al-Furu')", "Hanbali")
}

data class AppSettings(
    val languageCode: String = "en",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontSize: FontSizeOption = FontSizeOption.MEDIUM,
    val responseStyle: ResponseStyle = ResponseStyle.BALANCED,
    val madhhabFocus: MadhhabFocus = MadhhabFocus.ALL_COMPARATIVE,
    val showArabicQuotes: Boolean = true,
    val showShamelaCitations: Boolean = true,
    val autoSpeakReplies: Boolean = false,
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val fastMode: Boolean = false,
    val dynamicColor: Boolean = false,
    val hapticFeedback: Boolean = true
)
