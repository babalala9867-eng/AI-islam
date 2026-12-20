package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val ADMIN_EMAIL = "kandaharisalab@gmail.com"

@Keep
@IgnoreExtraProperties
data class RemoteAppConfig(
    val appTitle: String = "AI Islam",
    val shamelaBadge: String = "Al-Maktaba Al-Shamela",
    val welcomeTitle: String = "Ask any Islamic question",
    val welcomeSubtitle: String = "Fast, referenced answers exclusively from the Quran, authentic Sunnah, and classical works of Al-Maktaba Al-Shamela.",
    val askPlaceholder: String = "Ask AI Islam...",
    val scopeNote: String = "AI Islam answers religious questions only. For personal fatwas, consult a qualified local scholar.",
    val announcementBanner: String = "",
    val announcementEnabled: Boolean = false,
    val starter1Title: String = "Tafsir of Ayat al-Kursi",
    val starter1Prompt: String = "Explain the tafsir and spiritual virtues of Ayat al-Kursi (2:255) citing Tafsir Ibn Kathir.",
    val starter2Title: String = "Rulings of Zakat",
    val starter2Prompt: String = "What are the conditions, Nisab, and calculation rules for Zakat on gold, cash, and trade goods?",
    val starter3Title: String = "Sunnah Duas for Morning",
    val starter3Prompt: String = "Share authentic morning and evening adhkar with Arabic text and references from Sahih Muslim and Riyad al-Salihin.",
    val starter4Title: String = "Patience in Trials",
    val starter4Prompt: String = "Summarize the classical Islamic teachings on Sabr (patience) and Tawakkul from the Quran and Hadith.",
    val customSystemPrompt: String = "",
    val emblemIconKey: String = "rosette", // rosette, crescent, book, mosque, spark
    val themePreset: String = "emerald_gold", // emerald_gold, royal_navy, desert_amber, slate_teal, burgundy_gold
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteBackgroundConfig(
    val imageUrl: String = "",
    val imageDataBase64: String = "",
    val opacity: Double = 0.14,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteLanguage(
    @DocumentId val id: String = "",
    val code: String = "",
    val englishName: String = "",
    val nativeName: String = "",
    val bcp47: String = "en-US",
    val rtl: Boolean = false,
    val enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RemoteLibrary(
    @DocumentId val id: String = "",
    val titleEn: String = "",
    val titleAr: String = "",
    val description: String = "",
    val keyWorks: List<String> = emptyList(),
    val samplePrompt: String = "",
    val iconKey: String = "book", // book, quran, hadith, fiqh, star, history, dua, arabic
    val enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppUserRecord(
    @DocumentId val id: String = "",
    val displayName: String = "",
    val email: String = "",
    val preferredLanguage: String = "en",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val lastActiveAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val category: String = "help", // help, bug, library, translation, other
    val subject: String = "",
    val message: String = "",
    val status: String = "open", // open, resolved
    val adminReply: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
