package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CloudConversation(
    @DocumentId val id: String = "",
    val title: String = "",
    val shamelaCategoryId: String = "all",
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudMessage(
    @DocumentId val id: String = "",
    val role: String = "user", // "user" or "model"
    val text: String = "",
    val shamelaCategoryId: String = "all",
    val bookmarked: Boolean = false,
    val failed: Boolean = false,
    val hasImage: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    // Transient local-only URI preview for images attached during the active session
    @Transient
    val localImageUri: String? = null
}

@Keep
@IgnoreExtraProperties
data class CloudBookmark(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val messageId: String = "",
    val text: String = "",
    val shamelaCategoryId: String = "all",
    @ServerTimestamp val createdAt: Timestamp? = null
)
