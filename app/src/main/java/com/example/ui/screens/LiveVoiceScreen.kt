package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatMessageUi
import com.example.data.DetectedEmotion
import com.example.data.VoiceInteractionState
import com.example.ui.components.TaraOrb

@Composable
fun LiveVoiceScreen(
    voiceState: VoiceInteractionState,
    audioAmplitude: Float,
    activeEmotion: DetectedEmotion,
    userMoodLabel: String?,
    partialTranscript: String,
    latestReply: ChatMessageUi?,
    handsFreeEnabled: Boolean,
    statusNotice: String?,
    onToggleHandsFree: (Boolean) -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onInterruptAndListen: () -> Unit,
    onEndCall: () -> Unit
) {
    BackHandler { onEndCall() }

    // Automatically begin listening when entering Live Voice Call
    LaunchedEffect(Unit) {
        if (voiceState == VoiceInteractionState.IDLE) {
            onStartListening()
        }
    }

    val auraTint by animateColorAsState(
        targetValue = activeEmotion.auraColor.copy(alpha = 0.28f),
        label = "live_aura"
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            auraTint,
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .align(Alignment.Center)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Live Status & Hands-Free Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = activeEmotion.auraColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, activeEmotion.auraColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = null,
                                tint = activeEmotion.auraColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = userMoodLabel ?: activeEmotion.gujaratiLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = activeEmotion.auraColor
                            )
                        }
                    }

                    FilterChip(
                        selected = handsFreeEnabled,
                        onClick = { onToggleHandsFree(!handsFreeEnabled) },
                        label = {
                            Text(
                                text = if (handsFreeEnabled) "સતત સંવાદ ચાલુ" else "મેન્યુઅલ ટૅપ",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("hands_free_toggle")
                    )
                }

                Spacer(modifier = Modifier.weight(0.6f))

                // Hero Orb
                TaraOrb(
                    voiceState = voiceState,
                    amplitude = audioAmplitude,
                    emotion = activeEmotion,
                    size = 250.dp,
                    onClick = {
                        when (voiceState) {
                            VoiceInteractionState.SPEAKING -> onInterruptAndListen()
                            VoiceInteractionState.LISTENING -> onStopListening()
                            VoiceInteractionState.IDLE -> onStartListening()
                            VoiceInteractionState.THINKING -> {}
                        }
                    },
                    modifier = Modifier.testTag("live_call_orb")
                )

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = when (voiceState) {
                        VoiceInteractionState.LISTENING -> stringResource(R.string.status_listening)
                        VoiceInteractionState.THINKING -> stringResource(R.string.status_thinking)
                        VoiceInteractionState.SPEAKING -> stringResource(R.string.status_speaking)
                        VoiceInteractionState.IDLE -> stringResource(R.string.status_ready)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Live Subtitle / Transcript Box
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val subtitleText = when {
                            voiceState == VoiceInteractionState.LISTENING && partialTranscript.isNotBlank() ->
                                "“$partialTranscript”"
                            !statusNotice.isNullOrBlank() && voiceState == VoiceInteractionState.IDLE ->
                                statusNotice
                            latestReply != null && !latestReply.isFromUser ->
                                latestReply.text
                            else ->
                                stringResource(R.string.live_mode_hint)
                        }
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Call Controls Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledIconButton(
                        onClick = {
                            when (voiceState) {
                                VoiceInteractionState.LISTENING -> onStopListening()
                                VoiceInteractionState.SPEAKING -> onInterruptAndListen()
                                VoiceInteractionState.IDLE -> onStartListening()
                                VoiceInteractionState.THINKING -> {}
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (voiceState == VoiceInteractionState.LISTENING) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (voiceState == VoiceInteractionState.LISTENING) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        ),
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("live_mic_control_button")
                    ) {
                        Icon(
                            imageVector = when (voiceState) {
                                VoiceInteractionState.LISTENING -> Icons.Default.Pause
                                VoiceInteractionState.SPEAKING -> Icons.Default.Stop
                                else -> Icons.Default.Mic
                            },
                            contentDescription = stringResource(R.string.cd_mic_button),
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = onEndCall,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(64.dp)
                            .testTag("end_live_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "લાઈવ કૉલ સમાપ્ત કરો",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}
