package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ChatMessageUi
import com.example.data.DetectedEmotion
import com.example.data.UserPreferences
import com.example.data.VoiceInteractionState
import com.example.ui.AiUiState
import com.example.ui.components.TaraOrb

private data class StarterPrompt(
    val title: String,
    val prompt: String
)

private val starterPrompts = listOf(
    StarterPrompt("મન ઉદાસ છે...", "પરમાર, આજે મારું મન થોડું ઉદાસ છે, મારી સાથે થોડી પ્રેમાળ વાત કરીશ?"),
    StarterPrompt("યોગ્ય સલાહ આપો", "મને જીવનમાં શાંતિ અને આગળ વધવા માટે એક હૂંફાળી સલાહ આપો ને."),
    StarterPrompt("આજે બહુ ખુશ છું!", "પરમાર! આજે હું બહુ ખુશ છું, મારી ખુશીમાં તું પણ જોડાઈ જા!"),
    StarterPrompt("તણાવ ઓછો કરવો છે", "આજે કામનો બહુ થાક અને તણાવ લાગે છે, મન હળવું કરવા શું કરું?")
)

@Composable
fun CompanionScreen(
    messages: List<ChatMessageUi>,
    aiState: AiUiState,
    voiceState: VoiceInteractionState,
    audioAmplitude: Float,
    activeEmotion: DetectedEmotion,
    userMoodLabel: String?,
    partialTranscript: String,
    attachedImageUri: Uri?,
    preferences: UserPreferences,
    statusNotice: String?,
    isWakeWordActive: Boolean,
    isBackgroundServiceRunning: Boolean,
    onSendMessage: (String) -> Unit,
    onAttachImage: (Uri?) -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onReplayMessage: (ChatMessageUi) -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onMicPermissionGranted: () -> Unit,
    onNewChat: () -> Unit,
    onOpenLiveCall: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissNotice: () -> Unit
) {
    val context = LocalContext.current
    var inputText by rememberSaveable { mutableStateOf("") }
    var showPermissionPrompt by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val auraTint by animateColorAsState(
        targetValue = activeEmotion.auraColor.copy(alpha = 0.16f),
        label = "bg_aura"
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> onAttachImage(uri) }
    )

    var pendingOpenLiveAfterPermission by remember { mutableStateOf(false) }
    var pendingStartListeningAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* notification permission handled silently */ }
    )

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                showPermissionPrompt = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                onMicPermissionGranted()
                if (pendingOpenLiveAfterPermission) {
                    pendingOpenLiveAfterPermission = false
                    onOpenLiveCall()
                } else if (pendingStartListeningAfterPermission) {
                    pendingStartListeningAfterPermission = false
                    onStartListening()
                }
            } else {
                pendingOpenLiveAfterPermission = false
                pendingStartListeningAfterPermission = false
                showPermissionPrompt = true
            }
        }
    )

    fun handleMicAction(openLiveAfter: Boolean = false) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            showPermissionPrompt = false
            onMicPermissionGranted()
            if (openLiveAfter) {
                onOpenLiveCall()
            } else {
                when (voiceState) {
                    VoiceInteractionState.LISTENING -> onStopListening()
                    VoiceInteractionState.SPEAKING -> {
                        onStopSpeaking()
                        onStartListening()
                    }
                    else -> onStartListening()
                }
            }
        } else {
            pendingOpenLiveAfterPermission = openLiveAfter
            pendingStartListeningAfterPermission = !openLiveAfter
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            auraTint,
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
            ) {
                // Top Header Bar
                CompanionTopBar(
                    activeEmotion = activeEmotion,
                    userMoodLabel = userMoodLabel,
                    autoSpeakEnabled = preferences.autoSpeakEnabled,
                    onToggleAutoSpeak = onToggleAutoSpeak,
                    onNewChat = onNewChat,
                    onOpenHistory = onOpenHistory,
                    onOpenSettings = onOpenSettings
                )

                // Wake-Word Indicator Pill ("કેમ છો પરમાર")
                val hasMicPerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                WakeWordStatusBar(
                    wakeWordEnabled = preferences.wakeWordEnabled,
                    isWakeWordActive = isWakeWordActive,
                    isBackgroundActive = isBackgroundServiceRunning && preferences.backgroundLockScreenEnabled,
                    hasMicPermission = hasMicPerm,
                    auraColor = activeEmotion.auraColor,
                    onClick = {
                        if (!hasMicPerm) {
                            pendingOpenLiveAfterPermission = false
                            pendingStartListeningAfterPermission = false
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            onToggleWakeWord(!preferences.wakeWordEnabled)
                        }
                    }
                )

                // Status / Permission / Error Banners
                AnimatedVisibility(visible = showPermissionPrompt) {
                    PermissionBanner(
                        onGrant = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        onDismiss = { showPermissionPrompt = false }
                    )
                }

                AnimatedVisibility(visible = statusNotice != null) {
                    statusNotice?.let { notice ->
                        NoticeBanner(message = notice, onDismiss = onDismissNotice)
                    }
                }

                if (aiState is AiUiState.Error) {
                    NoticeBanner(
                        message = aiState.message,
                        isError = true,
                        onDismiss = onDismissNotice
                    )
                }

                // Main Chat / Hero Experience
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty()) {
                        EmptyCompanionHero(
                            voiceState = voiceState,
                            audioAmplitude = audioAmplitude,
                            activeEmotion = activeEmotion,
                            voiceName = preferences.voiceProfile.gujaratiTitle.substringBefore(" •"),
                            onOrbClick = { handleMicAction(openLiveAfter = true) },
                            onStarterClick = { onSendMessage(it) }
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(
                                items = messages,
                                key = { if (it.id > 0L) it.id else it.timestamp }
                            ) { msg ->
                                ChatMessageBubble(
                                    message = msg,
                                    isSpeaking = voiceState == VoiceInteractionState.SPEAKING,
                                    onReplay = { onReplayMessage(msg) },
                                    onStopSpeaking = onStopSpeaking
                                )
                            }
                        }
                    }

                    // Floating Live Voice Pill when listening or speaking in chat
                    androidx.compose.animation.AnimatedVisibility(
                        visible = voiceState != VoiceInteractionState.IDLE && messages.isNotEmpty(),
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 10.dp)
                    ) {
                        LiveVoiceStatusPill(
                            voiceState = voiceState,
                            partialTranscript = partialTranscript,
                            emotion = activeEmotion,
                            onStop = {
                                if (voiceState == VoiceInteractionState.LISTENING) onStopListening()
                                else onStopSpeaking()
                            }
                        )
                    }
                }

                // Bottom Input Dock
                BottomInputDock(
                    inputText = inputText,
                    onInputChange = { inputText = it },
                    attachedImageUri = attachedImageUri,
                    voiceState = voiceState,
                    onRemoveImage = { onAttachImage(null) },
                    onPickPhoto = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onSend = {
                        val toSend = inputText
                        inputText = ""
                        onSendMessage(toSend)
                    },
                    onMicClick = { handleMicAction(openLiveAfter = false) },
                    onLiveCallClick = { handleMicAction(openLiveAfter = true) }
                )
            }
        }
    }
}

@Composable
private fun CompanionTopBar(
    activeEmotion: DetectedEmotion,
    userMoodLabel: String?,
    autoSpeakEnabled: Boolean,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onNewChat: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_tara_orb_1796050013292),
            contentDescription = stringResource(R.string.cd_tara_avatar),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .border(1.5.dp, activeEmotion.auraColor, CircleShape)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "પરમાર • Parmar AI",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = activeEmotion.auraColor.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, activeEmotion.auraColor.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Favorite,
                            contentDescription = null,
                            tint = activeEmotion.auraColor,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = userMoodLabel ?: activeEmotion.gujaratiLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = activeEmotion.auraColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.tara_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = { onToggleAutoSpeak(!autoSpeakEnabled) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("toggle_auto_speak_button")
        ) {
            Icon(
                imageVector = if (autoSpeakEnabled) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                contentDescription = "અવાજ ચાલુ કે બંધ કરો",
                tint = if (autoSpeakEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = onNewChat,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("new_chat_button")
        ) {
            Icon(
                imageVector = Icons.Default.AddComment,
                contentDescription = stringResource(R.string.cd_new_chat),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = onOpenHistory,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("history_button")
        ) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = stringResource(R.string.cd_chat_history),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("settings_button")
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = stringResource(R.string.cd_voice_settings),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WakeWordStatusBar(
    wakeWordEnabled: Boolean,
    isWakeWordActive: Boolean,
    isBackgroundActive: Boolean,
    hasMicPermission: Boolean,
    auraColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (isWakeWordActive) {
            auraColor.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (isWakeWordActive) auraColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .fillMaxWidth()
            .testTag("wake_word_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Mic,
                contentDescription = null,
                tint = if (isWakeWordActive) auraColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    !hasMicPermission -> "“કેમ છો પરમાર” વેક-અપ માટે માઇક્રોફોનની મંજૂરી આપો"
                    isWakeWordActive && isBackgroundActive -> "“કેમ છો પરમાર” બોલો — લોક સ્ક્રીન અને બેકગ્રાઉન્ડમાં પણ સક્રિય"
                    isWakeWordActive -> "“કેમ છો પરમાર” બોલો — પરમાર સાંભળી રહી છે"
                    wakeWordEnabled -> "“કેમ છો પરમાર” વેક-અપ સ્ટેન્ડબાય"
                    else -> "“કેમ છો પરમાર” વોઈસ વેક-અપ બંધ છે (ચાલુ કરવા ટૅપ કરો)"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (isWakeWordActive) auraColor else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyCompanionHero(
    voiceState: VoiceInteractionState,
    audioAmplitude: Float,
    activeEmotion: DetectedEmotion,
    voiceName: String,
    onOrbClick: () -> Unit,
    onStarterClick: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(8.dp))
            TaraOrb(
                voiceState = voiceState,
                amplitude = audioAmplitude,
                emotion = activeEmotion,
                size = 188.dp,
                onClick = onOrbClick,
                modifier = Modifier.testTag("hero_tara_orb")
            )
        }

        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "કેમ છો? હું પરમાર છું ♥",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "તમારી લાગણીઓ સમજનાર અને $voiceName ના મધુર અવાજમાં પ્રેમાળ સલાહ આપનાર તમારી AI સખી.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onOrbClick,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("start_live_call_hero_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "લાઈવ વોઈસ કૉલ શરૂ કરો",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "અથવા અહીંથી વાતચીત શરૂ કરો",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(starterPrompts) { starter ->
            Card(
                onClick = { onStarterClick(starter.prompt) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("starter_prompt_${starter.title.hashCode()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = starter.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = starter.prompt,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageUi,
    isSpeaking: Boolean,
    onReplay: () -> Unit,
    onStopSpeaking: () -> Unit
) {
    val isUser = message.isFromUser
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            Image(
                painter = painterResource(id = R.drawable.img_tara_orb_1796050013292),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 4.dp, end = 8.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .border(1.dp, message.emotion.auraColor.copy(alpha = 0.7f), CircleShape)
            )
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = if (isUser) 22.dp else 6.dp,
                topEnd = if (isUser) 6.dp else 22.dp,
                bottomStart = 22.dp,
                bottomEnd = 22.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = if (isUser) null else BorderStroke(
                1.dp,
                message.emotion.auraColor.copy(alpha = 0.35f)
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                if (!isUser && !message.userEmotionLabel.isNullOrBlank()) {
                    Text(
                        text = "લાગણી: ${message.userEmotionLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = message.emotion.auraColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                if (!message.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = message.imageUri,
                        contentDescription = "શેર કરેલો ફોટો",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                if (!isUser && !message.isStreaming) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { if (isSpeaking) onStopSpeaking() else onReplay() },
                            label = {
                                Text(
                                    text = if (isSpeaking) "અવાજ બંધ કરો" else "અવાજમાં સાંભળો",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_replay_voice),
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = message.emotion.auraColor.copy(alpha = 0.14f),
                                labelColor = message.emotion.auraColor,
                                leadingIconContentColor = message.emotion.auraColor
                            ),
                            border = BorderStroke(1.dp, message.emotion.auraColor.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("replay_voice_chip")
                        )
                    }
                } else if (!isUser && message.isStreaming) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.8.dp,
                            color = message.emotion.auraColor
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "લખી રહી છું...",
                            style = MaterialTheme.typography.labelSmall,
                            color = message.emotion.auraColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveVoiceStatusPill(
    voiceState: VoiceInteractionState,
    partialTranscript: String,
    emotion: DetectedEmotion,
    onStop: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, emotion.auraColor.copy(alpha = 0.6f)),
        shadowElevation = 6.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                tint = emotion.auraColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = when {
                    voiceState == VoiceInteractionState.LISTENING && partialTranscript.isNotBlank() -> partialTranscript
                    voiceState == VoiceInteractionState.LISTENING -> stringResource(R.string.status_listening)
                    voiceState == VoiceInteractionState.THINKING -> stringResource(R.string.status_thinking)
                    else -> stringResource(R.string.status_speaking)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp)
            )
            if (voiceState == VoiceInteractionState.LISTENING || voiceState == VoiceInteractionState.SPEAKING) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = stringResource(R.string.cd_stop_speaking),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(20.dp)
                        .clickable { onStop() }
                )
            }
        }
    }
}

@Composable
private fun BottomInputDock(
    inputText: String,
    onInputChange: (String) -> Unit,
    attachedImageUri: Uri?,
    voiceState: VoiceInteractionState,
    onRemoveImage: () -> Unit,
    onPickPhoto: () -> Unit,
    onSend: () -> Unit,
    onMicClick: () -> Unit,
    onLiveCallClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            AnimatedVisibility(visible = attachedImageUri != null) {
                attachedImageUri?.let { uri ->
                    Box(
                        modifier = Modifier
                            .padding(bottom = 8.dp, start = 4.dp)
                            .size(72.dp)
                    ) {
                        AsyncImage(
                            model = uri,
                            contentDescription = "પસંદ કરેલો ફોટો",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        )
                        Surface(
                            onClick = onRemoveImage,
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.7f),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "ફોટો દૂર કરો",
                                tint = Color.White,
                                modifier = Modifier.padding(3.dp)
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onPickPhoto,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("attach_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_attach_photo),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.input_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field")
                )

                Spacer(modifier = Modifier.width(6.dp))

                if (inputText.isNotBlank() || attachedImageUri != null) {
                    FilledIconButton(
                        onClick = onSend,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.cd_send_button)
                        )
                    }
                } else {
                    FilledIconButton(
                        onClick = onMicClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (voiceState == VoiceInteractionState.LISTENING) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            contentColor = if (voiceState == VoiceInteractionState.LISTENING) {
                                MaterialTheme.colorScheme.onError
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            }
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_mic_button")
                    ) {
                        Icon(
                            imageVector = if (voiceState == VoiceInteractionState.LISTENING) {
                                Icons.Default.Stop
                            } else {
                                Icons.Default.Mic
                            },
                            contentDescription = stringResource(R.string.cd_mic_button)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    FilledIconButton(
                        onClick = onLiveCallClick,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("live_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = stringResource(R.string.cd_live_call_button)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(
    onGrant: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.mic_permission_rationale),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onGrant) {
                Text(stringResource(R.string.mic_permission_grant))
            }
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "બંધ કરો")
            }
        }
    }
}

@Composable
private fun NoticeBanner(
    message: String,
    isError: Boolean = false,
    onDismiss: () -> Unit
) {
    Surface(
        color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "સૂચના બંધ કરો",
                    tint = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
