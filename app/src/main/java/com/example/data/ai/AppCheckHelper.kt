package com.example.data.ai

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

data class AppCheckDiagnostic(
    val provider: String,
    val tokenValid: Boolean,
    val detail: String,
    val sha1: String,
    val sha256: String,
    val packageName: String,
    val projectId: String,
    val debugToken: String? = null
)

@Volatile
var activeAppCheckProvider: String = "Not initialized"
    private set

@Volatile
var activeDebugToken: String? = null
    private set

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val intentToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.takeIf { it.isNotBlank() }

            val resolvedToken = when {
                intentToken != null -> {
                    // Must use commit() synchronously before DebugAppCheckProviderFactory reads it.
                    prefs.edit().putString(DEBUG_SECRET_KEY, intentToken).commit()
                    activeAppCheckProvider = "Debug (AI Studio)"
                    intentToken
                }
                else -> {
                    val existing = prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
                    if (existing != null) {
                        activeAppCheckProvider = "Debug Token"
                        existing
                    } else {
                        val generated = UUID.randomUUID().toString()
                        prefs.edit().putString(DEBUG_SECRET_KEY, generated).commit()
                        activeAppCheckProvider = "Debug Token"
                        generated
                    }
                }
            }
            activeDebugToken = resolvedToken
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed ($activeAppCheckProvider).")
        } else {
            activeDebugToken = null
            installRecaptchaProvider(context, appCheck)
        }
    } catch (e: Exception) {
        activeAppCheckProvider = "Error: ${e.javaClass.simpleName}"
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun installRecaptchaProvider(context: Context, appCheck: FirebaseAppCheck): Boolean {
    val resId = context.resources.getIdentifier(
        RECAPTCHA_SITE_KEY_RES,
        "string",
        context.packageName
    )
    if (resId == 0) {
        Log.e(TAG, "recaptcha_site_key string resource not found in package.")
        activeAppCheckProvider = "Missing recaptcha_site_key"
        return false
    }
    val siteKey = context.getString(resId)
    if (siteKey.isBlank()) {
        Log.e(TAG, "recaptcha_site_key resource string is blank.")
        activeAppCheckProvider = "Blank recaptcha_site_key"
        return false
    }
    appCheck.installAppCheckProviderFactory(
        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
    )
    activeAppCheckProvider = "reCAPTCHA Enterprise"
    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
    return true
}

suspend fun runAppCheckDiagnostic(context: Context): AppCheckDiagnostic {
    val (sha1, sha256) = readSigningFingerprints(context)
    val projectId = try {
        FirebaseApp.getInstance().options.projectId.orEmpty()
    } catch (_: Exception) {
        "unknown"
    }
    return try {
        val token = FirebaseAppCheck.getInstance().getAppCheckToken(false).await()
        val ok = token.token.isNotBlank()
        AppCheckDiagnostic(
            provider = activeAppCheckProvider,
            tokenValid = ok,
            detail = if (ok) "Token issued (${token.token.length} chars). If AI still says invalid, register this app's SHA-256 & provider in Firebase Console → App Check." else "Received empty token.",
            sha1 = sha1,
            sha256 = sha256,
            packageName = context.packageName,
            projectId = projectId,
            debugToken = if (BuildConfig.DEBUG) activeDebugToken else null
        )
    } catch (e: Exception) {
        val msg = e.localizedMessage ?: e.javaClass.simpleName
        Log.e(TAG, "App Check token diagnostic failed", e)
        AppCheckDiagnostic(
            provider = activeAppCheckProvider,
            tokenValid = false,
            detail = "${e.javaClass.simpleName}: $msg",
            sha1 = sha1,
            sha256 = sha256,
            packageName = context.packageName,
            projectId = projectId,
            debugToken = if (BuildConfig.DEBUG) activeDebugToken else null
        )
    }
}

@Suppress("DEPRECATION")
private fun readSigningFingerprints(context: Context): Pair<String, String> {
    return try {
        val pm = context.packageManager
        val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val certs = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
            certs?.firstOrNull()?.toByteArray()
        } else {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.toByteArray()
        }
        if (sigBytes == null) {
            "Unavailable" to "Unavailable"
        } else {
            digestHex(sigBytes, "SHA-1") to digestHex(sigBytes, "SHA-256")
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read signing fingerprints", e)
        "Error" to "Error"
    }
}

private fun digestHex(bytes: ByteArray, algorithm: String): String {
    val digest = MessageDigest.getInstance(algorithm).digest(bytes)
    return digest.joinToString(":") { "%02X".format(it) }
}
