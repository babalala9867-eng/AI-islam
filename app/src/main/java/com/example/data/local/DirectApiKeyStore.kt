package com.example.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val PREFS_NAME = "ai_islam_direct_api_prefs"
private const val KEY_ENABLED = "direct_api_enabled"
private const val KEY_CIPHERTEXT = "direct_api_ciphertext"
private const val KEY_IV = "direct_api_iv"
private const val KEY_MODEL_ID = "direct_api_model_id"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEYSTORE_ALIAS = "ai_islam_direct_gemini_key"
private const val GCM_TAG_BITS = 128

const val DEFAULT_DIRECT_MODEL_ID = "gemini-4-hydrogen"
val SUPPORTED_DIRECT_MODELS = listOf(
    "gemini-4-hydrogen",
    "gemini-3.5-flash-lite",
    "gemini-3.8-flash"
)
private val SAFE_MODEL_ID_REGEX = Regex("^[a-zA-Z0-9._-]{3,80}$")

data class DirectApiConfig(
    val enabled: Boolean = false,
    val apiKey: String = "",
    val modelId: String = DEFAULT_DIRECT_MODEL_ID
) {
    val isActive: Boolean
        get() = enabled && apiKey.isNotBlank()

    val safeModelId: String
        get() = sanitizeModelId(modelId)
}

fun sanitizeModelId(raw: String): String {
    val cleaned = raw.trim()
    return if (SAFE_MODEL_ID_REGEX.matches(cleaned)) cleaned else DEFAULT_DIRECT_MODEL_ID
}

/**
 * Stores the admin-entered Gemini API key encrypted at rest using Android Keystore (AES-GCM)
 * inside MODE_PRIVATE preferences on this device only.
 * The secret is never written to public Firestore documents or logs.
 */
class DirectApiKeyStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<DirectApiConfig> = _config.asStateFlow()

    private fun loadConfig(): DirectApiConfig {
        val enabled = prefs.getBoolean(KEY_ENABLED, false)
        val modelId = sanitizeModelId(prefs.getString(KEY_MODEL_ID, DEFAULT_DIRECT_MODEL_ID).orEmpty())
        val decryptedKey = decryptStoredKey()
        return DirectApiConfig(
            enabled = enabled,
            apiKey = decryptedKey,
            modelId = modelId
        )
    }

    fun save(enabled: Boolean, apiKey: String, modelId: String): Boolean {
        val trimmedKey = apiKey.trim()
        val safeModel = sanitizeModelId(modelId)
        val editor = prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putString(KEY_MODEL_ID, safeModel)

        if (trimmedKey.isEmpty()) {
            editor.remove(KEY_CIPHERTEXT).remove(KEY_IV)
        } else {
            val encrypted = encryptString(trimmedKey) ?: return false
            editor.putString(KEY_CIPHERTEXT, encrypted.first)
            editor.putString(KEY_IV, encrypted.second)
        }

        val ok = editor.commit()
        if (ok) {
            _config.value = DirectApiConfig(
                enabled = enabled,
                apiKey = trimmedKey,
                modelId = safeModel
            )
        }
        return ok
    }

    fun clearKey() {
        prefs.edit()
            .putBoolean(KEY_ENABLED, false)
            .remove(KEY_CIPHERTEXT)
            .remove(KEY_IV)
            .commit()
        _config.value = _config.value.copy(enabled = false, apiKey = "")
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encryptString(plaintext: String): Pair<String, String>? {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
            val ciphertext = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            ctB64 to ivB64
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptStoredKey(): String {
        val ctB64 = prefs.getString(KEY_CIPHERTEXT, null) ?: return ""
        val ivB64 = prefs.getString(KEY_IV, null) ?: return ""
        return try {
            val ciphertext = Base64.decode(ctB64, Base64.NO_WRAP)
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateSecretKey(),
                GCMParameterSpec(GCM_TAG_BITS, iv)
            )
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            // Clear unreadable ciphertext (e.g., after keystore invalidation/restore).
            prefs.edit().remove(KEY_CIPHERTEXT).remove(KEY_IV).putBoolean(KEY_ENABLED, false).apply()
            ""
        }
    }
}
