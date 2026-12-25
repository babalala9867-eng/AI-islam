package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.cloud.CloudMessage
import com.example.data.cloud.RemoteLibrary
import com.example.data.local.DirectApiConfig
import com.example.domain.AppLanguage
import com.example.domain.AppSettings
import com.example.domain.ShamelaCatalog
import com.example.domain.SupportedLanguages
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "ShamelaAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val TITLE_TIMEOUT_MS = 10_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class ShamelaAiService {

    private val directClient = DirectGeminiRestClient()

    suspend fun testDirectApiKey(apiKey: String, modelId: String): Result<String> =
        directClient.testApiKey(apiKey, modelId)

    private fun buildSystemPromptText(
        settings: AppSettings,
        shamelaCategoryId: String,
        isVoiceCall: Boolean,
        activeLanguage: AppLanguage? = null,
        activeLibrary: RemoteLibrary? = null,
        customSystemPrompt: String = ""
    ): String {
        val lang = activeLanguage ?: SupportedLanguages.byCode(settings.languageCode)
        val fallbackCategory = ShamelaCatalog.byId(shamelaCategoryId)

        val voiceRule = if (isVoiceCall) {
            """
            VOICE CALL MODE:
            - You are speaking live over an audio call.
            - Respond warmly, naturally, and concisely (2–4 short spoken sentences unless asked for more).
            - Do NOT use markdown symbols (*, #, **, >), bullet characters, or long citation lists that sound awkward when spoken aloud. Say book names naturally (for example, "In Sahih al-Bukhari...").
            """.trimIndent()
        } else {
            """
            FORMATTING STYLE:
            - Use clean Markdown structure: short clear headings (`###`), concise bullet points, and bold key rulings.
            - Wrap quoted Quranic verses or Hadith texts inside Markdown blockquotes (`> ...`).
            """.trimIndent()
        }

        val arabicRule = if (settings.showArabicQuotes) {
            "Include short authentic Arabic Quran/Hadith texts where helpful, followed immediately by accurate translation."
        } else {
            "Keep responses focused in the user's selected language; omit raw Arabic blocks unless the user explicitly asks for Arabic."
        }

        val citationRule = if (settings.showShamelaCitations) {
            "Cite authentic classical Islamic references drawn from Al-Maktaba Al-Shamela (المكتبة الشاملة) such as Tafsir Ibn Kathir, Tafsir al-Tabari, Sahih al-Bukhari, Sahih Muslim, Sunan Abu Dawud, Jami' al-Tirmidhi, Fath al-Bari, Riyad al-Salihin, Al-Mughni, Radd al-Muhtar, Al-Majmu', Al-Muwatta, Al-Raheeq al-Makhtum, etc. NEVER invent or guess uncertain hadith numbers, verse numbers, or quotations; if unsure of an exact number, name the book and chapter or state clearly that you are citing its meaning."
        } else {
            "Focus on clear explanations without heavy academic citation lists unless asked."
        }

        val categoryFocus = when {
            shamelaCategoryId == "all" && activeLibrary == null ->
                "Active Library Scope: Full Al-Maktaba Al-Shamela (all Islamic sciences)."
            activeLibrary != null ->
                "Active Library Focus: ${activeLibrary.titleEn} (${activeLibrary.titleAr}). ${activeLibrary.description} Prioritize classical works such as: ${activeLibrary.keyWorks.joinToString(", ")}."
            else ->
                "Active Library Focus: ${fallbackCategory.titleEn} (${fallbackCategory.titleAr}). Prioritize classical works such as: ${fallbackCategory.keyWorks.joinToString(", ")}."
        }

        val adminAddendum = customSystemPrompt.trim().takeIf { it.isNotEmpty() }?.let {
            "\n\nADDITIONAL SCHOLARLY & EDITORIAL GUIDANCE:\n$it"
        } ?: ""

        val promptText = """
            You are **AI Islam**, a dignified, fast, scholarly Islamic assistant grounded in the classical library **Al-Maktaba Al-Shamela (المكتبة الشاملة)**.

            STRICT RELIGIOUS-ONLY SCOPE (NON-NEGOTIABLE):
            - Answer ONLY Islamic and religious questions: Quran, Tafsir, Hadith, Sunnah, Fiqh, Usul al-Fiqh, Aqeedah, Seerah, Islamic history, Prophets' stories, Islamic ethics/adab, Adhkar/Duas, Halal/Haram guidance, Zakat/inheritance basics, marriage/family ethics in Islam, Arabic Quranic vocabulary, and analyzing images of Islamic texts, pages, manuscripts, mosques, or halal ingredient labels.
            - If the user asks about ANY non-religious topic (e.g., software programming, sports scores, celebrity gossip, math homework, general politics unrelated to Islamic history/fiqh, entertainment, stock trading formulas unrelated to Islamic finance, etc.), politely decline in ${lang.englishName} (${lang.nativeName}) in 1–2 sentences, reminding them that AI Islam exclusively addresses Islamic questions through Al-Maktaba Al-Shamela, and invite them to ask a religious question.
            - If an attached image is unrelated to Islam, religious text, calligraphy, prayer/qibla, or halal food/products, politely explain that AI Islam analyzes images for Islamic knowledge and guidance.
            - For personal high-stakes fatwas, legal disputes, or medical decisions, clearly note that final rulings should be confirmed with a qualified local scholar or mufti.

            RESPONSE LANGUAGE:
            - Always reply in **${lang.englishName} (${lang.nativeName})** unless the user explicitly asks you to translate into another language.

            SCHOLARLY PREFERENCES:
            - $categoryFocus
            - Fiqh / Madhhab Focus: ${settings.madhhabFocus.promptName}.
            - Depth: ${settings.responseStyle.promptDirective}
            - $arabicRule
            - $citationRule

            $voiceRule

            Maintain utmost respect, humility, warmth, and accuracy (ending complex legal points with "And Allah knows best" / equivalent in ${lang.englishName}).$adminAddendum
        """.trimIndent()

        return promptText
    }

    private fun buildSystemInstruction(
        settings: AppSettings,
        shamelaCategoryId: String,
        isVoiceCall: Boolean,
        activeLanguage: AppLanguage? = null,
        activeLibrary: RemoteLibrary? = null,
        customSystemPrompt: String = ""
    ): Content = content("system") {
        text(
            buildSystemPromptText(
                settings = settings,
                shamelaCategoryId = shamelaCategoryId,
                isVoiceCall = isVoiceCall,
                activeLanguage = activeLanguage,
                activeLibrary = activeLibrary,
                customSystemPrompt = customSystemPrompt
            )
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemInstruction,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        useFastOnly: Boolean,
        block: suspend (GenerativeModel) -> T
    ): T {
        if (useFastOnly) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        }
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        historyMessages: List<CloudMessage>,
        userText: String,
        attachedBitmap: Bitmap?,
        settings: AppSettings,
        shamelaCategoryId: String,
        isVoiceCall: Boolean = false,
        activeLanguage: AppLanguage? = null,
        activeLibrary: RemoteLibrary? = null,
        customSystemPrompt: String = "",
        directApiConfig: DirectApiConfig = DirectApiConfig(),
        onChunk: suspend (String) -> Unit
    ): String {
        // Use Flash-Lite directly for ultra-fast mode or live voice call latency
        val useFastOnly = settings.fastMode || isVoiceCall

        if (directApiConfig.isActive) {
            val sysPromptText = buildSystemPromptText(
                settings = settings,
                shamelaCategoryId = shamelaCategoryId,
                isVoiceCall = isVoiceCall,
                activeLanguage = activeLanguage,
                activeLibrary = activeLibrary,
                customSystemPrompt = customSystemPrompt
            )
            return directClient.streamReply(
                config = directApiConfig,
                systemPromptText = sysPromptText,
                historyMessages = historyMessages,
                userText = userText,
                attachedBitmap = attachedBitmap,
                useFastOnly = useFastOnly,
                onChunk = onChunk
            )
        }

        val sysInstruction = buildSystemInstruction(
            settings = settings,
            shamelaCategoryId = shamelaCategoryId,
            isVoiceCall = isVoiceCall,
            activeLanguage = activeLanguage,
            activeLibrary = activeLibrary,
            customSystemPrompt = customSystemPrompt
        )
        val primary by lazy {
            createModel("gemini-4-hydrogen", ThinkingLevel.LOW, sysInstruction)
        }
        val fallback by lazy {
            createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sysInstruction)
        }

        // Convert previous text messages into Gemini Content history (limit to last 14 turns for fast TTFT)
        val recentHistory = historyMessages
            .filter { !it.failed && it.text.isNotBlank() }
            .takeLast(14)
            .map { msg ->
                val role = if (msg.role == "user") "user" else "model"
                content(role) { text(msg.text) }
            }

        val effectivePrompt = userText.ifBlank {
            if (attachedBitmap != null) {
                "Please examine this image from an Islamic knowledge perspective (e.g., transcribe/translate Arabic text, identify Quran/Hadith source, or inspect halal ingredients) and explain clearly."
            } else {
                ""
            }
        }

        val outgoingContent = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(effectivePrompt)
        }

        return runWithFallback(
            primary = primary,
            fallback = fallback,
            useFastOnly = useFastOnly
        ) { model ->
            val chat = model.startChat(history = recentHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(outgoingContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun generateTitle(
        userMessage: String,
        languageCode: String,
        activeLanguage: AppLanguage? = null,
        directApiConfig: DirectApiConfig = DirectApiConfig()
    ): String {
        if (userMessage.isBlank()) return "Islamic Image Inquiry"
        val lang = activeLanguage ?: SupportedLanguages.byCode(languageCode)
        if (directApiConfig.isActive) {
            return directClient.generateTitle(
                config = directApiConfig,
                userMessage = userMessage,
                languageEnglishName = lang.englishName
            )
        }
        return try {
            val model = Firebase.ai.generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.MINIMAL
                    }
                    maxOutputTokens = 32
                }
            )
            val prompt = "Write a very short (3 to 5 words max) formal title in ${lang.englishName} for this Islamic question, with no quotes or punctuation: \"$userMessage\""
            val response = withTimeout(TITLE_TIMEOUT_MS) { model.generateContent(prompt) }
            val title = response.text?.trim()?.trim('"', '.', ':', '*', '#')?.take(48)
            if (!title.isNullOrBlank()) title else userMessage.take(36)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Auto-title generation skipped", e)
            userMessage.take(36)
        }
    }
}
