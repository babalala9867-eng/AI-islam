package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.cloud.CloudMessage
import com.example.data.local.DirectApiConfig
import com.example.data.local.sanitizeModelId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

private const val TAG = "DirectGeminiRest"
private const val GEMINI_API_BASE = "https://generativelanguage.googleapis.com/v1beta/models"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_REST_TIMEOUT_MS = 25_000L
private const val FALLBACK_REST_TIMEOUT_MS = 35_000L
private const val TEST_TIMEOUT_MS = 15_000L
private const val TITLE_REST_TIMEOUT_MS = 10_000L

class DirectGeminiRestClient {

    suspend fun testApiKey(rawKey: String, rawModelId: String): Result<String> {
        val apiKey = rawKey.trim()
        if (apiKey.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please enter a Gemini API key first."))
        }
        val modelId = sanitizeModelId(rawModelId)
        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", "Reply with only: OK")))
                    }
                )
            )
            put("generationConfig", buildGenerationConfig(modelId, maxOutputTokens = 16))
        }

        return try {
            val replyText = withTimeout(TEST_TIMEOUT_MS) {
                executeUnary(apiKey, modelId, payload)
            }
            val cleaned = replyText.trim().take(40).ifBlank { "OK" }
            Result.success("Connected ($modelId): $cleaned")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Direct API key test failed", e)
            Result.failure(e)
        }
    }

    suspend fun streamReply(
        config: DirectApiConfig,
        systemPromptText: String,
        historyMessages: List<CloudMessage>,
        userText: String,
        attachedBitmap: Bitmap?,
        useFastOnly: Boolean,
        onChunk: suspend (String) -> Unit
    ): String {
        val apiKey = config.apiKey.trim()
        if (apiKey.isEmpty()) {
            throw IllegalStateException("Direct Gemini API key is empty. Add your key in Admin Panel → API Key.")
        }
        val primaryModel = if (useFastOnly) FALLBACK_MODEL else config.safeModelId
        val contentsJson = buildContentsArray(historyMessages, userText, attachedBitmap)

        if (useFastOnly || primaryModel == FALLBACK_MODEL) {
            return withTimeout(FALLBACK_REST_TIMEOUT_MS) {
                executeStream(
                    apiKey = apiKey,
                    modelId = FALLBACK_MODEL,
                    systemPromptText = systemPromptText,
                    contents = contentsJson,
                    onChunk = onChunk
                )
            }
        }

        try {
            return withTimeout(PRIMARY_REST_TIMEOUT_MS) {
                executeStream(
                    apiKey = apiKey,
                    modelId = primaryModel,
                    systemPromptText = systemPromptText,
                    contents = contentsJson,
                    onChunk = onChunk
                )
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary REST model timed out; falling back to $FALLBACK_MODEL")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientHttpError(e)) throw e
            Log.w(TAG, "Primary REST model hit transient error; falling back to $FALLBACK_MODEL")
        }

        return withTimeout(FALLBACK_REST_TIMEOUT_MS) {
            executeStream(
                apiKey = apiKey,
                modelId = FALLBACK_MODEL,
                systemPromptText = systemPromptText,
                contents = contentsJson,
                onChunk = onChunk
            )
        }
    }

    suspend fun generateTitle(
        config: DirectApiConfig,
        userMessage: String,
        languageEnglishName: String
    ): String {
        if (userMessage.isBlank() || config.apiKey.isBlank()) return userMessage.take(36)
        return try {
            val prompt = "Write a very short (3 to 5 words max) formal title in $languageEnglishName for this Islamic question, with no quotes or punctuation: \"$userMessage\""
            val payload = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                        }
                    )
                )
                put("generationConfig", buildGenerationConfig(FALLBACK_MODEL, maxOutputTokens = 32))
            }
            val response = withTimeout(TITLE_REST_TIMEOUT_MS) {
                executeUnary(config.apiKey.trim(), FALLBACK_MODEL, payload)
            }
            response.trim().trim('"', '.', ':', '*', '#').take(48).ifBlank { userMessage.take(36) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Direct title generation skipped", e)
            userMessage.take(36)
        }
    }

    private suspend fun executeStream(
        apiKey: String,
        modelId: String,
        systemPromptText: String,
        contents: JSONArray,
        onChunk: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val url = URL("$GEMINI_API_BASE/$modelId:streamGenerateContent?alt=sse")
        val payload = JSONObject().apply {
            if (systemPromptText.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPromptText)))
                )
            }
            put("contents", contents)
            put("generationConfig", buildGenerationConfig(modelId, maxOutputTokens = null))
        }

        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 35_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "text/event-stream")
            // Send key via header instead of URL query string to avoid leaking it in logs.
            setRequestProperty("x-goog-api-key", apiKey)
        }

        try {
            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(StandardCharsets.UTF_8))
                os.flush()
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readStreamSafely(conn.errorStream)
                throw GeminiHttpException(code, extractApiErrorMessage(code, errBody))
            }

            val accumulated = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val jsonPart = line.removePrefix("data:").trim()
                    if (jsonPart.isEmpty() || jsonPart == "[DONE]") continue
                    val delta = extractTextFromResponseJson(jsonPart)
                    if (delta.isNotEmpty()) {
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
            }
            accumulated.toString()
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun executeUnary(
        apiKey: String,
        modelId: String,
        payload: JSONObject
    ): String = withContext(Dispatchers.IO) {
        val url = URL("$GEMINI_API_BASE/$modelId:generateContent")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }

        try {
            conn.outputStream.use { os ->
                os.write(payload.toString().toByteArray(StandardCharsets.UTF_8))
                os.flush()
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val errBody = readStreamSafely(conn.errorStream)
                throw GeminiHttpException(code, extractApiErrorMessage(code, errBody))
            }
            val body = readStreamSafely(conn.inputStream)
            extractTextFromResponseJson(body)
        } finally {
            conn.disconnect()
        }
    }

    private fun buildContentsArray(
        historyMessages: List<CloudMessage>,
        userText: String,
        attachedBitmap: Bitmap?
    ): JSONArray {
        val arr = JSONArray()
        historyMessages
            .filter { !it.failed && it.text.isNotBlank() }
            .takeLast(14)
            .forEach { msg ->
                val role = if (msg.role == "user") "user" else "model"
                arr.put(
                    JSONObject().apply {
                        put("role", role)
                        put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                    }
                )
            }

        val userParts = JSONArray()
        if (attachedBitmap != null) {
            val base64Jpeg = encodeBitmapToBase64Jpeg(attachedBitmap)
            if (base64Jpeg.isNotEmpty()) {
                userParts.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", base64Jpeg)
                        }
                    )
                )
            }
        }
        val effectiveText = userText.ifBlank {
            if (attachedBitmap != null) {
                "Please examine this image from an Islamic knowledge perspective (e.g., transcribe/translate Arabic text, identify Quran/Hadith source, or inspect halal ingredients) and explain clearly."
            } else {
                ""
            }
        }
        userParts.put(JSONObject().put("text", effectiveText))

        arr.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", userParts)
            }
        )
        return arr
    }

    private fun buildGenerationConfig(modelId: String, maxOutputTokens: Int?): JSONObject {
        val thinkingLevel = if (modelId.contains("flash-lite", ignoreCase = true)) "MINIMAL" else "LOW"
        return JSONObject().apply {
            put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevel))
            if (maxOutputTokens != null) {
                put("maxOutputTokens", maxOutputTokens)
            }
        }
    }

    private fun extractTextFromResponseJson(rawJson: String): String {
        return try {
            val root = JSONObject(rawJson)
            val candidates = root.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val text = part.optString("text", "")
                if (text.isNotEmpty()) sb.append(text)
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun extractApiErrorMessage(code: Int, rawBody: String): String {
        val parsed = try {
            JSONObject(rawBody).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        return if (parsed.isNotBlank()) "HTTP $code: $parsed" else "Gemini API returned HTTP $code."
    }

    private fun readStreamSafely(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return try {
            BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
        } catch (_: Exception) {
            ""
        }
    }

    private fun encodeBitmapToBase64Jpeg(bitmap: Bitmap): String {
        return try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }

    private fun isTransientHttpError(e: Exception): Boolean {
        if (e is GeminiHttpException) {
            return e.code in setOf(429, 503, 504)
        }
        return false
    }
}

class GeminiHttpException(val code: Int, message: String) : Exception(message)
