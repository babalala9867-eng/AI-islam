package com.example.data.cloud

import android.content.Context
import com.example.R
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

class FirestoreChatRepository(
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
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun conversationsCol(uid: String) =
        db.collection("users").document(uid).collection("conversations")

    private fun messagesCol(uid: String, conversationId: String) =
        conversationsCol(uid).document(conversationId).collection("messages")

    private fun bookmarksCol(uid: String) =
        db.collection("users").document(uid).collection("bookmarks")

    fun observeConversations(): Flow<List<CloudConversation>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/conversations"
        emitAll(
            conversationsCol(uid)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudConversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<CloudConversation> { it.pinned }
                            .thenByDescending { it.updatedAt?.seconds ?: 0L }
                            .thenByDescending { it.updatedAt?.nanoseconds ?: 0 }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String): Flow<List<CloudMessage>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/conversations/$conversationId/messages"
        emitAll(
            messagesCol(uid, conversationId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBookmarks(): Flow<List<CloudBookmark>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/bookmarks"
        emitAll(
            bookmarksCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        CloudBookmark::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getConversation(conversationId: String): Result<CloudConversation?> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val ref = conversationsCol(uid).document(conversationId)
            docPath = ref.path
            val snap = ref.get().await()
            val conv = snap.toObject(
                CloudConversation::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(conv)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    suspend fun getMessagesSnapshot(conversationId: String): Result<List<CloudMessage>> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            path = "users/$uid/conversations/$conversationId/messages"
            val snap = messagesCol(uid, conversationId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .get()
                .await()
            val items = snap.toObjects(
                CloudMessage::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createConversation(title: String, shamelaCategoryId: String): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations"
        return try {
            val uid = requireUserId()
            val ref = conversationsCol(uid).document()
            docPath = ref.path
            val safeTitle = title.trim().ifBlank { "Islamic Inquiry" }.take(120)
            val safeCategory = shamelaCategoryId.trim().ifBlank { "all" }.take(40)
            val payload = mapOf(
                "title" to safeTitle,
                "shamelaCategoryId" to safeCategory,
                "pinned" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationTitle(conversationId: String, title: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val safeTitle = title.trim().ifBlank { return Result.success(Unit) }.take(120)
            val ref = conversationsCol(uid).document(conversationId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "title" to safeTitle,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationCategory(conversationId: String, categoryId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val ref = conversationsCol(uid).document(conversationId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "shamelaCategoryId" to categoryId.trim().ifBlank { "all" }.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateConversationPinned(conversationId: String, pinned: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val ref = conversationsCol(uid).document(conversationId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "pinned" to pinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun touchConversation(conversationId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            val ref = conversationsCol(uid).document(conversationId)
            docPath = ref.path
            ref.update(mapOf("updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        conversationId: String,
        role: String,
        text: String,
        shamelaCategoryId: String,
        hasImage: Boolean = false
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            val ref = messagesCol(uid, conversationId).document()
            docPath = ref.path
            val safeRole = if (role == "model") "model" else "user"
            val payload = mapOf(
                "role" to safeRole,
                "text" to text.take(50_000),
                "shamelaCategoryId" to shamelaCategoryId.trim().ifBlank { "all" }.take(40),
                "bookmarked" to false,
                "failed" to false,
                "hasImage" to hasImage,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMessageText(
        conversationId: String,
        messageId: String,
        text: String,
        failed: Boolean = false
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val ref = messagesCol(uid, conversationId).document(messageId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "text" to text.take(50_000),
                    "failed" to failed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val ref = messagesCol(uid, conversationId).document(messageId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleBookmark(
        conversationId: String,
        message: CloudMessage
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/bookmarks/${message.id}"
        return try {
            val uid = requireUserId()
            val next = !message.bookmarked
            val msgRef = messagesCol(uid, conversationId).document(message.id)
            val bmRef = bookmarksCol(uid).document(message.id)
            docPath = bmRef.path

            val batch = db.batch()
            batch.update(
                msgRef,
                mapOf("bookmarked" to next, "updatedAt" to FieldValue.serverTimestamp())
            )
            if (next) {
                val safeText = message.text.ifBlank { "Saved answer" }.take(50_000)
                batch.set(
                    bmRef,
                    mapOf(
                        "conversationId" to conversationId,
                        "messageId" to message.id,
                        "text" to safeText,
                        "shamelaCategoryId" to message.shamelaCategoryId.ifBlank { "all" }.take(40),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.delete(bmRef)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeBookmark(bookmark: CloudBookmark): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/bookmarks/${bookmark.id}"
        return try {
            val uid = requireUserId()
            val bmRef = bookmarksCol(uid).document(bookmark.id)
            docPath = bmRef.path
            bmRef.delete().await()
            runCatching {
                messagesCol(uid, bookmark.conversationId)
                    .document(bookmark.messageId)
                    .update(
                        mapOf("bookmarked" to false, "updatedAt" to FieldValue.serverTimestamp())
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(conversationId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            // Delete child messages first so no orphaned docs remain
            val msgSnap = messagesCol(uid, conversationId).get().await()
            val batch = db.batch()
            for (doc in msgSnap.documents) {
                batch.delete(doc.reference)
            }
            val convRef = conversationsCol(uid).document(conversationId)
            docPath = convRef.path
            batch.delete(convRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllHistory(): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/conversations"
        return try {
            val uid = requireUserId()
            val convSnap = conversationsCol(uid).get().await()
            for (convDoc in convSnap.documents) {
                deleteConversation(convDoc.id)
            }
            val bmSnap = bookmarksCol(uid).get().await()
            if (bmSnap.documents.isNotEmpty()) {
                val batch = db.batch()
                bmSnap.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
