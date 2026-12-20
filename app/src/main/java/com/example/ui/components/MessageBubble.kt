package com.example.ui.components

import android.net.Uri
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.cloud.CloudMessage
import com.example.domain.LocalizedStrings

@Composable
fun MessageBubble(
    message: CloudMessage,
    localImageUriPreview: String?,
    displayText: String,
    isStreamingThis: Boolean,
    isSpeakingThis: Boolean,
    isLastModelMessage: Boolean,
    fontScale: Float,
    strings: LocalizedStrings,
    onCopy: (String) -> Unit,
    onSpeak: (CloudMessage, String) -> Unit,
    onToggleBookmark: (CloudMessage) -> Unit,
    onShare: (String) -> Unit,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (message.role == "user") {
        UserMessageItem(
            message = message,
            localImageUriPreview = localImageUriPreview,
            fontScale = fontScale,
            modifier = modifier
        )
    } else {
        AssistantMessageItem(
            message = message,
            displayText = displayText,
            isStreamingThis = isStreamingThis,
            isSpeakingThis = isSpeakingThis,
            isLastModelMessage = isLastModelMessage,
            fontScale = fontScale,
            strings = strings,
            onCopy = onCopy,
            onSpeak = onSpeak,
            onToggleBookmark = onToggleBookmark,
            onShare = onShare,
            onRegenerate = onRegenerate,
            modifier = modifier
        )
    }
}

@Composable
private fun UserMessageItem(
    message: CloudMessage,
    localImageUriPreview: String?,
    fontScale: Float,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.End
    ) {
        if (!localImageUriPreview.isNullOrBlank()) {
            AsyncImage(
                model = Uri.parse(localImageUriPreview),
                contentDescription = "Attached image",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .widthIn(max = 220.dp)
                    .height(170.dp)
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = 20.dp,
                bottomEnd = 6.dp
            ),
            modifier = Modifier.widthIn(max = 310.dp)
        ) {
            SelectionContainer {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = (15.2f * fontScale).sp,
                        lineHeight = (22.5f * fontScale).sp,
                        textDirection = TextDirection.Content
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 11.dp)
                )
            }
        }
    }
}

@Composable
private fun AssistantMessageItem(
    message: CloudMessage,
    displayText: String,
    isStreamingThis: Boolean,
    isSpeakingThis: Boolean,
    isLastModelMessage: Boolean,
    fontScale: Float,
    strings: LocalizedStrings,
    onCopy: (String) -> Unit,
    onSpeak: (CloudMessage, String) -> Unit,
    onToggleBookmark: (CloudMessage) -> Unit,
    onShare: (String) -> Unit,
    onRegenerate: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_shamela_emblem_1797789308811),
                contentDescription = "AI Islam emblem",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f), CircleShape)
            )
            Text(
                text = strings.appTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (message.failed && displayText.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Error",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = displayText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (isLastModelMessage) {
                        TextButton(
                            onClick = onRegenerate,
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("retry_error_button")
                        ) {
                            Text(strings.retry)
                        }
                    }
                }
            }
        } else if (isStreamingThis && displayText.isBlank()) {
            ThinkingPulseIndicator(label = strings.thinking)
        } else {
            SelectionContainer {
                RichMessageText(
                    markdown = displayText,
                    fontScale = fontScale
                )
            }
            if (isStreamingThis) {
                StreamingCursorDot()
            }
        }

        if (!isStreamingThis && displayText.isNotBlank() && !message.failed) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                IconButton(
                    onClick = { onCopy(displayText) },
                    modifier = Modifier.testTag("copy_message_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = strings.copy,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = { onSpeak(message, displayText) },
                    modifier = Modifier.testTag("speak_message_button")
                ) {
                    Icon(
                        imageVector = if (isSpeakingThis) Icons.Outlined.StopCircle else Icons.Outlined.VolumeUp,
                        contentDescription = if (isSpeakingThis) strings.stop else strings.speak,
                        tint = if (isSpeakingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { onToggleBookmark(message) },
                    modifier = Modifier.testTag("bookmark_message_button")
                ) {
                    Icon(
                        imageVector = if (message.bookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (message.bookmarked) strings.saved else strings.save,
                        tint = if (message.bookmarked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { onShare(displayText) },
                    modifier = Modifier.testTag("share_message_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = strings.share,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                if (isLastModelMessage) {
                    IconButton(
                        onClick = onRegenerate,
                        modifier = Modifier.testTag("regenerate_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = strings.regenerate,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingPulseIndicator(label: String) {
    val infinite = rememberInfiniteTransition(label = "thinking_pulse")
    val alpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .alpha(alpha)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alpha(alpha)
        )
    }
}

@Composable
private fun StreamingCursorDot() {
    val infinite = rememberInfiniteTransition(label = "cursor_blink")
    val alpha by infinite.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
        label = "cursor_alpha"
    )
    Box(
        modifier = Modifier
            .padding(top = 4.dp)
            .size(9.dp)
            .alpha(alpha)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
    )
}
