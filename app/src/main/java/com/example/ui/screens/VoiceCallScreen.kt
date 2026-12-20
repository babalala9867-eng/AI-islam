package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.LocalizedStrings
import com.example.domain.SupportedLanguages
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.GoldAccentLight
import com.example.ui.theme.VoiceEndRed
import com.example.ui.theme.VoiceObsidian
import com.example.ui.theme.VoiceSurface
import com.example.ui.viewmodel.VoiceCallPhase

@Composable
fun VoiceCallScreen(
    phase: VoiceCallPhase,
    isMuted: Boolean,
    rmsLevel: Float,
    partialTranscript: String,
    lastUserTranscript: String,
    assistantText: String,
    errorMessage: String?,
    languageCode: String,
    strings: LocalizedStrings,
    onOrbTap: () -> Unit,
    onToggleMute: () -> Unit,
    onEndCall: () -> Unit
) {
    BackHandler { onEndCall() }

    var showCaptions by remember { mutableStateOf(true) }
    val language = remember(languageCode) { SupportedLanguages.byCode(languageCode) }

    val infinite = rememberInfiniteTransition(label = "voice_orb")
    val idlePulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "idle_pulse"
    )
    val thinkingPulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "thinking_pulse"
    )

    val reactiveScale by animateFloatAsState(
        targetValue = when (phase) {
            VoiceCallPhase.LISTENING -> 1f + (rmsLevel * 0.24f)
            VoiceCallPhase.SPEAKING -> thinkingPulse
            VoiceCallPhase.THINKING -> idlePulse
            VoiceCallPhase.MUTED -> 0.92f
            VoiceCallPhase.ERROR, VoiceCallPhase.IDLE -> 0.96f
        },
        animationSpec = tween(120),
        label = "reactive_orb_scale"
    )

    val statusText = when (phase) {
        VoiceCallPhase.LISTENING -> strings.listening
        VoiceCallPhase.THINKING -> strings.thinking
        VoiceCallPhase.SPEAKING -> strings.speaking
        VoiceCallPhase.MUTED -> strings.muted
        VoiceCallPhase.ERROR -> errorMessage ?: "Tap orb to retry"
        VoiceCallPhase.IDLE -> strings.voiceCall
    }

    val ringColor = when (phase) {
        VoiceCallPhase.LISTENING -> EmeraldBright
        VoiceCallPhase.SPEAKING -> GoldAccentLight
        VoiceCallPhase.THINKING -> EmeraldBright.copy(alpha = 0.7f)
        VoiceCallPhase.MUTED -> Color.Gray
        VoiceCallPhase.ERROR -> VoiceEndRed
        VoiceCallPhase.IDLE -> EmeraldBright
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(VoiceObsidian)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        // Top header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .align(Alignment.TopCenter)
        ) {
            Surface(
                color = VoiceSurface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(20.dp))
            ) {
                Text(
                    text = "${strings.appTitle} · ${language.nativeName}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                )
            }
            Text(
                text = strings.shamelaBadge,
                style = MaterialTheme.typography.labelSmall,
                color = GoldAccentLight.copy(alpha = 0.85f)
            )
        }

        // Center orb & live transcript
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .padding(horizontal = 28.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(260.dp)
                    .clickable(onClick = onOrbTap)
                    .testTag("voice_orb_button")
            ) {
                // Soft outer aura ring
                Box(
                    modifier = Modifier
                        .size(252.dp)
                        .scale(reactiveScale * 1.04f)
                        .alpha(if (phase == VoiceCallPhase.MUTED) 0.18f else 0.35f)
                        .clip(CircleShape)
                        .border(2.dp, ringColor, CircleShape)
                )
                Image(
                    painter = painterResource(id = R.drawable.img_voice_orb_1797789309071),
                    contentDescription = "AI Islam live voice orb",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(220.dp)
                        .scale(reactiveScale)
                        .alpha(if (phase == VoiceCallPhase.MUTED) 0.45f else 1f)
                        .clip(CircleShape)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp
                ),
                color = if (phase == VoiceCallPhase.ERROR) Color(0xFFFF8A8A) else Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = strings.tapToSpeak,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            AnimatedVisibility(visible = showCaptions) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val userLine = if (phase == VoiceCallPhase.LISTENING && partialTranscript.isNotBlank()) {
                        partialTranscript
                    } else {
                        lastUserTranscript
                    }
                    if (userLine.isNotBlank()) {
                        Text(
                            text = "\"$userLine\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (assistantText.isNotBlank()) {
                        Surface(
                            color = VoiceSurface.copy(alpha = 0.85f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = assistantText,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                                color = Color.White.copy(alpha = 0.94f),
                                textAlign = TextAlign.Center,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom call controls
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        ) {
            IconButton(
                onClick = { showCaptions = !showCaptions },
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = VoiceSurface,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .size(58.dp)
                    .testTag("voice_captions_button")
            ) {
                Icon(
                    imageVector = if (showCaptions) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                    contentDescription = "Toggle captions",
                    modifier = Modifier.size(26.dp)
                )
            }

            IconButton(
                onClick = if (phase == VoiceCallPhase.ERROR) onOrbTap else onToggleMute,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = if (isMuted) Color.White else VoiceSurface,
                    contentColor = if (isMuted) VoiceObsidian else Color.White
                ),
                modifier = Modifier
                    .size(64.dp)
                    .testTag("voice_mute_button")
            ) {
                Icon(
                    imageVector = when {
                        phase == VoiceCallPhase.ERROR -> Icons.Rounded.Refresh
                        isMuted -> Icons.Rounded.MicOff
                        else -> Icons.Rounded.Mic
                    },
                    contentDescription = if (isMuted) "Unmute microphone" else "Mute microphone",
                    modifier = Modifier.size(28.dp)
                )
            }

            IconButton(
                onClick = onEndCall,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = VoiceEndRed,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .size(64.dp)
                    .testTag("voice_end_call_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallEnd,
                    contentDescription = strings.endCall,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}
