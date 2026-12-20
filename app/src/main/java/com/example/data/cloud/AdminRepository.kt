package com.example.data.cloud

import android.content.Context
import com.example.R
import com.example.domain.ShamelaCatalog
import com.example.domain.SupportedLanguages
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AdminRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) throw IllegalStateException("User not signed in.")
        return uid
    }

    fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(ADMIN_EMAIL, ignoreCase = true)
    }

    // --- Live App Config (readable by all signed-in users, writable by Admin) ---
    fun observeMainConfig(): Flow<RemoteAppConfig> = flow {
        requireUserId()
        emitAll(
            db.collection("appConfig").document("main")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            RemoteAppConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: RemoteAppConfig()
                    } else {
                        RemoteAppConfig()
                    }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, "appConfig/main")
                    emit(RemoteAppConfig())
                }
        )
    }

    fun observeBackgroundConfig(): Flow<RemoteBackgroundConfig> = flow {
        requireUserId()
        emitAll(
            db.collection("appConfig").document("background")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            RemoteBackgroundConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: RemoteBackgroundConfig()
                    } else {
                        RemoteBackgroundConfig()
                    }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, "appConfig/background")
                    emit(RemoteBackgroundConfig())
                }
        )
    }

    suspend fun saveMainConfig(config: RemoteAppConfig): Result<Unit> {
        return try {
            requireUserId()
            val payload = mapOf(
                "appTitle" to config.appTitle.trim().ifBlank { "AI Islam" }.take(40),
                "shamelaBadge" to config.shamelaBadge.trim().take(80),
                "welcomeTitle" to config.welcomeTitle.trim().take(120),
                "welcomeSubtitle" to config.welcomeSubtitle.trim().take(400),
                "askPlaceholder" to config.askPlaceholder.trim().take(80),
                "scopeNote" to config.scopeNote.trim().take(300),
                "announcementBanner" to config.announcementBanner.trim().take(300),
                "announcementEnabled" to config.announcementEnabled,
                "starter1Title" to config.starter1Title.trim().take(80),
                "starter1Prompt" to config.starter1Prompt.trim().take(500),
                "starter2Title" to config.starter2Title.trim().take(80),
                "starter2Prompt" to config.starter2Prompt.trim().take(500),
                "starter3Title" to config.starter3Title.trim().take(80),
                "starter3Prompt" to config.starter3Prompt.trim().take(500),
                "starter4Title" to config.starter4Title.trim().take(80),
                "starter4Prompt" to config.starter4Prompt.trim().take(500),
                "customSystemPrompt" to config.customSystemPrompt.trim().take(2000),
                "emblemIconKey" to config.emblemIconKey.takeIf {
                    it in setOf("rosette", "crescent", "book", "mosque", "spark")
                }.orEmpty().ifBlank { "rosette" },
                "themePreset" to config.themePreset.takeIf {
                    it in setOf("emerald_gold", "royal_navy", "desert_amber", "slate_teal", "burgundy_gold")
                }.orEmpty().ifBlank { "emerald_gold" },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("appConfig").document("main").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "appConfig/main")
            Result.failure(e)
        }
    }

    suspend fun saveBackgroundConfig(
        imageUrl: String,
        imageDataBase64: String,
        opacity: Double
    ): Result<Unit> {
        return try {
            requireUserId()
            val payload = mapOf(
                "imageUrl" to imageUrl.trim().take(1000),
                "imageDataBase64" to imageDataBase64.take(450_000),
                "opacity" to opacity.coerceIn(0.0, 0.6),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("appConfig").document("background").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "appConfig/background")
            Result.failure(e)
        }
    }

    suspend fun clearBackground(): Result<Unit> {
        return try {
            requireUserId()
            db.collection("appConfig").document("background").delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "appConfig/background")
            Result.failure(e)
        }
    }

    // --- Dynamic Languages ---
    fun observeLanguages(): Flow<List<RemoteLanguage>> = flow {
        requireUserId()
        emitAll(
            db.collection("languages")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        RemoteLanguage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { if (it.code == "en") "" else it.englishName }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, "languages")
                    emit(emptyList())
                }
        )
    }

    suspend fun saveLanguage(lang: RemoteLanguage): Result<Unit> {
        val safeCode = lang.code.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "").take(12)
        if (safeCode.length < 2) return Result.failure(IllegalArgumentException("Language code must be at least 2 characters."))
        return try {
            requireUserId()
            val payload = mapOf(
                "code" to safeCode,
                "englishName" to lang.englishName.trim().take(60),
                "nativeName" to lang.nativeName.trim().take(60),
                "bcp47" to lang.bcp47.trim().ifBlank { safeCode }.take(16),
                "rtl" to lang.rtl,
                "enabled" to lang.enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("languages").document(safeCode).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "languages/$safeCode")
            Result.failure(e)
        }
    }

    suspend fun deleteLanguage(code: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("languages").document(code).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "languages/$code")
            Result.failure(e)
        }
    }

    suspend fun seedDefaultLanguages(): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            SupportedLanguages.all.forEach { lang ->
                val ref = db.collection("languages").document(lang.code)
                batch.set(
                    ref,
                    mapOf(
                        "code" to lang.code,
                        "englishName" to lang.englishName,
                        "nativeName" to lang.nativeName,
                        "bcp47" to lang.bcp47,
                        "rtl" to lang.isRtl,
                        "enabled" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "languages")
            Result.failure(e)
        }
    }

    // --- Dynamic Libraries / Maktabas ---
    fun observeLibraries(): Flow<List<RemoteLibrary>> = flow {
        requireUserId()
        emitAll(
            db.collection("libraries")
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        RemoteLibrary::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { if (it.id == "all") "" else it.titleEn }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, "libraries")
                    emit(emptyList())
                }
        )
    }

    suspend fun saveLibrary(idOverride: String?, library: RemoteLibrary): Result<Unit> {
        val rawId = idOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: library.titleEn.trim().lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(36)
                .ifBlank { "lib_${System.currentTimeMillis()}" }
        return try {
            requireUserId()
            val validIcon = library.iconKey.takeIf {
                it in setOf("book", "quran", "hadith", "fiqh", "star", "history", "dua", "arabic")
            } ?: "book"
            val payload = mapOf(
                "titleEn" to library.titleEn.trim().take(80),
                "titleAr" to library.titleAr.trim().take(100),
                "description" to library.description.trim().take(400),
                "keyWorks" to library.keyWorks.map { it.trim() }.filter { it.isNotBlank() }.take(20),
                "samplePrompt" to library.samplePrompt.trim().take(400),
                "iconKey" to validIcon,
                "enabled" to library.enabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("libraries").document(rawId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "libraries/$rawId")
            Result.failure(e)
        }
    }

    suspend fun deleteLibrary(libraryId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("libraries").document(libraryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "libraries/$libraryId")
            Result.failure(e)
        }
    }

    suspend fun seedDefaultLibraries(): Result<Unit> {
        return try {
            requireUserId()
            val batch = db.batch()
            ShamelaCatalog.categories.forEach { cat ->
                val icon = when (cat.id) {
                    "tafsir" -> "quran"
                    "hadith" -> "hadith"
                    "fiqh" -> "fiqh"
                    "aqeedah" -> "star"
                    "seerah" -> "history"
                    "adhkar" -> "dua"
                    "arabic" -> "arabic"
                    else -> "book"
                }
                val ref = db.collection("libraries").document(cat.id)
                batch.set(
                    ref,
                    mapOf(
                        "titleEn" to cat.titleEn,
                        "titleAr" to cat.titleAr,
                        "description" to cat.description,
                        "keyWorks" to cat.keyWorks.take(20),
                        "samplePrompt" to cat.samplePrompt,
                        "iconKey" to icon,
                        "enabled" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "libraries")
            Result.failure(e)
        }
    }

    // --- User Analytics Tracking ---
    suspend fun recordUserHeartbeat(preferredLanguage: String, incrementMessagesBy: Long = 0L): Result<Unit> {
        val user = auth.currentUser ?: return Result.success(Unit)
        val uid = user.uid
        val path = "appUsers/$uid"
        return try {
            val docRef = db.collection("appUsers").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "displayName" to (user.displayName?.ifBlank { "AI Islam User" } ?: "AI Islam User").take(100),
                        "email" to user.email.orEmpty().take(160),
                        "preferredLanguage" to preferredLanguage.take(12).ifBlank { "en" },
                        "messageCount" to incrementMessagesBy.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "lastActiveAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to (user.displayName?.ifBlank { "AI Islam User" } ?: "AI Islam User").take(100),
                    "email" to user.email.orEmpty().take(160),
                    "preferredLanguage" to preferredLanguage.take(12).ifBlank { "en" },
                    "lastActiveAt" to FieldValue.serverTimestamp()
                )
                if (incrementMessagesBy > 0L) {
                    updates["messageCount"] = FieldValue.increment(incrementMessagesBy)
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeAllUsersForAdmin(): Flow<List<AppUserRecord>> = flow {
        requireUserId()
        emitAll(
            db.collection("appUsers")
                .orderBy("lastActiveAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        AppUserRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, "appUsers")
                    throw error
                }
        )
    }

    // --- Support Tickets ---
    fun observeMySupportTickets(): Flow<List<SupportTicket>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("supportTickets")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SupportTicket::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, "supportTickets")
                    throw error
                }
        )
    }

    fun observeAllSupportTicketsForAdmin(): Flow<List<SupportTicket>> = flow {
        requireUserId()
        emitAll(
            db.collection("supportTickets")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SupportTicket::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, "supportTickets")
                    throw error
                }
        )
    }

    suspend fun submitSupportTicket(
        category: String,
        subject: String,
        message: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Sign in required."))
        val safeCat = category.takeIf { it in setOf("help", "bug", "library", "translation", "other") } ?: "help"
        val safeSubject = subject.trim()
        val safeMessage = message.trim()
        if (safeSubject.length < 2) return Result.failure(IllegalArgumentException("Please enter a subject (at least 2 characters)."))
        if (safeMessage.length < 5) return Result.failure(IllegalArgumentException("Please describe your message (at least 5 characters)."))

        val ref = db.collection("supportTickets").document()
        return try {
            ref.set(
                mapOf(
                    "userId" to user.uid,
                    "userEmail" to user.email.orEmpty().take(160),
                    "userName" to (user.displayName?.ifBlank { "AI Islam User" } ?: "AI Islam User").take(100),
                    "category" to safeCat,
                    "subject" to safeSubject.take(120),
                    "message" to safeMessage.take(3000),
                    "status" to "open",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun replyToTicket(ticketId: String, reply: String, markResolved: Boolean): Result<Unit> {
        val ref = db.collection("supportTickets").document(ticketId)
        return try {
            requireUserId()
            ref.update(
                mapOf(
                    "adminReply" to reply.trim().take(3000),
                    "status" to if (markResolved) "resolved" else "open",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun deleteTicket(ticketId: String): Result<Unit> {
        val ref = db.collection("supportTickets").document(ticketId)
        return try {
            requireUserId()
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser != null) {
            handleFirestoreError(toLog, op, path)
        }
    }
}
