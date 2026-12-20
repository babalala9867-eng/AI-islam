package com.example.domain

data class ShamelaCategory(
    val id: String,
    val titleEn: String,
    val titleAr: String,
    val description: String,
    val keyWorks: List<String>,
    val samplePrompt: String
)

object ShamelaCatalog {
    val categories: List<ShamelaCategory> = listOf(
        ShamelaCategory(
            id = "all",
            titleEn = "All Shamela Sources",
            titleAr = "جميع أقسام المكتبة الشاملة",
            description = "Unified search and reasoning across Quran, Tafsir, Hadith, Fiqh, Aqeedah, Seerah, and Ethics.",
            keyWorks = listOf("Sahih al-Bukhari", "Sahih Muslim", "Tafsir Ibn Kathir", "Riyad al-Salihin", "Al-Mughni"),
            samplePrompt = "What are the five pillars of Islam with their Quranic and Hadith proofs?"
        ),
        ShamelaCategory(
            id = "tafsir",
            titleEn = "Quran & Tafsir",
            titleAr = "التفسير وعلوم القرآن",
            description = "Classical exegesis, reasons of revelation (Asbab al-Nuzul), and Quranic sciences.",
            keyWorks = listOf("Tafsir al-Tabari", "Tafsir Ibn Kathir", "Tafsir al-Qurtubi", "Tafsir al-Sa'di", "Al-Itqan fi Ulum al-Quran"),
            samplePrompt = "Explain the tafsir of Surah Al-Asr and the four conditions mentioned by Imam al-Shafi'i's reflection."
        ),
        ShamelaCategory(
            id = "hadith",
            titleEn = "Hadith & Sunnah",
            titleAr = "الحديث وعلومه",
            description = "The Six Canonical Books (Kutub al-Sittah), Hadith authenticity grading, and classical commentaries.",
            keyWorks = listOf("Sahih al-Bukhari", "Sahih Muslim", "Sunan Abu Dawud", "Jami' al-Tirmidhi", "Fath al-Bari", "Sharh Sahih Muslim"),
            samplePrompt = "Explain the hadith 'Actions are judged by intentions' (Innama al-a'malu bin-niyyat) citing Fath al-Bari."
        ),
        ShamelaCategory(
            id = "fiqh",
            titleEn = "Fiqh & Legal Rulings",
            titleAr = "الفقه وأصول الفقه",
            description = "Worship, transactions, family law, Zakat, fasting, Hajj, and comparative jurisprudence.",
            keyWorks = listOf("Radd al-Muhtar (Ibn Abidin)", "Al-Mughni (Ibn Qudamah)", "Al-Majmu' (Al-Nawawi)", "Al-Muwatta (Malik)", "Al-Hidayah"),
            samplePrompt = "Summarize the essential pillars (arkan) and conditions of Wudu and Salah according to classical Fiqh."
        ),
        ShamelaCategory(
            id = "aqeedah",
            titleEn = "Aqeedah & Theology",
            titleAr = "العقيدة وأصول الدين",
            description = "Articles of faith, Tawhid, Divine Names & Attributes, and classical creedal texts.",
            keyWorks = listOf("Al-Aqidah al-Tahawiyyah", "Al-Aqidah al-Wasitiyyah", "Kitab al-Tawhid", "Al-Ibanah"),
            samplePrompt = "Explain the six articles of Iman (faith) based on Hadith Jibril and Al-Aqidah al-Tahawiyyah."
        ),
        ShamelaCategory(
            id = "seerah",
            titleEn = "Seerah & Islamic History",
            titleAr = "السيرة والتاريخ",
            description = "Biography of the Prophet Muhammad ﷺ, the Companions, and Islamic civilization.",
            keyWorks = listOf("Sirat Ibn Hisham", "Al-Raheeq al-Makhtum", "Al-Bidayah wa'l-Nihayah", "Zad al-Ma'ad", "Siyar A'lam al-Nubala"),
            samplePrompt = "Describe the Treaty of Hudaybiyyah and its strategic lessons from Zad al-Ma'ad and Al-Raheeq al-Makhtum."
        ),
        ShamelaCategory(
            id = "adhkar",
            titleEn = "Adhkar, Duas & Character",
            titleAr = "الأذكار والآداب والأخلاق",
            description = "Remembrance of Allah, purification of the soul (Tazkiyah), and prophetic manners.",
            keyWorks = listOf("Riyad al-Salihin", "Al-Adhkar (Al-Nawawi)", "Hisn al-Muslim", "Al-Adab al-Mufrad", "Madarij al-Salikin"),
            samplePrompt = "Share prophetic guidance on controlling anger and maintaining good family ties from Al-Adab al-Mufrad."
        ),
        ShamelaCategory(
            id = "arabic",
            titleEn = "Arabic & Islamic Lexicons",
            titleAr = "اللغة العربية والمعاجم",
            description = "Meanings of classical Quranic and Hadith terms, roots, and Islamic rhetoric.",
            keyWorks = listOf("Lisan al-Arab", "Al-Mufradat fi Gharib al-Quran", "Al-Qamus al-Muhit", "Al-Misbah al-Munir"),
            samplePrompt = "Explain the linguistic and Quranic meaning of 'Taqwa' and 'Ihsan' citing Al-Mufradat by al-Raghib."
        )
    )

    fun byId(id: String): ShamelaCategory = categories.firstOrNull { it.id == id } ?: categories.first()
}
