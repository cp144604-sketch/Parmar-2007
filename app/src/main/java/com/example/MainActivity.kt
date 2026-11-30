package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ai.configureAppCheck
import com.example.ui.TaraViewModel
import com.example.ui.screens.CompanionScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveVoiceScreen
import com.example.ui.screens.PersonaSettingsScreen
import com.example.ui.theme.TaraAiTheme

object TaraRoutes {
    const val COMPANION = "companion"
    const val LIVE_VOICE = "live_voice"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before rendering UI or creating ViewModels
        configureAppCheck(this, intent)

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        enableEdgeToEdge()
        setContent {
            TaraAiTheme(darkTheme = true) {
                TaraApp()
            }
        }
    }
}

@Composable
fun TaraApp(viewModel: TaraViewModel = viewModel()) {
    val navController = rememberNavController()

    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val audioAmplitude by viewModel.audioAmplitude.collectAsStateWithLifecycle()
    val activeEmotion by viewModel.activeEmotion.collectAsStateWithLifecycle()
    val userMoodLabel by viewModel.userMoodLabel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
    val attachedImageUri by viewModel.attachedImageUri.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val handsFreeEnabled by viewModel.handsFreeEnabled.collectAsStateWithLifecycle()
    val statusNotice by viewModel.statusNotice.collectAsStateWithLifecycle()
    val previewingVoice by viewModel.previewingVoice.collectAsStateWithLifecycle()
    val isWakeWordActive by viewModel.isWakeWordActive.collectAsStateWithLifecycle()
    val isBackgroundServiceRunning by viewModel.isBackgroundServiceRunning.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onAppForeground()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.onAppBackground()
    }

    NavHost(
        navController = navController,
        startDestination = TaraRoutes.COMPANION
    ) {
        composable(TaraRoutes.COMPANION) {
            CompanionScreen(
                messages = messages,
                aiState = aiState,
                voiceState = voiceState,
                audioAmplitude = audioAmplitude,
                activeEmotion = activeEmotion,
                userMoodLabel = userMoodLabel,
                partialTranscript = partialTranscript,
                attachedImageUri = attachedImageUri,
                preferences = preferences,
                statusNotice = statusNotice,
                isWakeWordActive = isWakeWordActive,
                isBackgroundServiceRunning = isBackgroundServiceRunning,
                onSendMessage = { viewModel.sendMessage(it) },
                onAttachImage = { viewModel.attachImage(it) },
                onStartListening = { viewModel.startVoiceListening() },
                onStopListening = { viewModel.stopVoiceListening() },
                onStopSpeaking = { viewModel.stopSpeaking() },
                onReplayMessage = { viewModel.replayMessageVoice(it) },
                onToggleAutoSpeak = { viewModel.updateAutoSpeak(it) },
                onToggleWakeWord = { viewModel.updateWakeWordEnabled(it) },
                onMicPermissionGranted = { viewModel.onMicPermissionGranted() },
                onNewChat = { viewModel.startNewChat() },
                onOpenLiveCall = {
                    viewModel.toggleLiveCall(true)
                    navController.navigate(TaraRoutes.LIVE_VOICE)
                },
                onOpenHistory = { navController.navigate(TaraRoutes.HISTORY) },
                onOpenSettings = { navController.navigate(TaraRoutes.SETTINGS) },
                onDismissNotice = { viewModel.clearStatusNotice() }
            )
        }

        composable(TaraRoutes.LIVE_VOICE) {
            LiveVoiceScreen(
                voiceState = voiceState,
                audioAmplitude = audioAmplitude,
                activeEmotion = activeEmotion,
                userMoodLabel = userMoodLabel,
                partialTranscript = partialTranscript,
                latestReply = messages.lastOrNull { !it.isFromUser },
                handsFreeEnabled = handsFreeEnabled,
                statusNotice = statusNotice,
                onToggleHandsFree = { viewModel.setHandsFreeEnabled(it) },
                onStartListening = { viewModel.startVoiceListening() },
                onStopListening = { viewModel.stopVoiceListening() },
                onInterruptAndListen = { viewModel.interruptAndListen() },
                onEndCall = {
                    viewModel.toggleLiveCall(false)
                    navController.popBackStack()
                }
            )
        }

        composable(TaraRoutes.HISTORY) {
            HistoryScreen(
                sessions = sessions,
                onSelectSession = { sessionId ->
                    viewModel.selectSession(sessionId)
                    navController.popBackStack()
                },
                onDeleteSession = { viewModel.deleteSession(it) },
                onClearAll = { viewModel.clearAllHistory() },
                onBack = { navController.popBackStack() }
            )
        }

        composable(TaraRoutes.SETTINGS) {
            PersonaSettingsScreen(
                preferences = preferences,
                previewingVoice = previewingVoice,
                onSelectVoice = { viewModel.updateVoiceProfile(it) },
                onPreviewVoice = { viewModel.previewVoiceProfile(it) },
                onStopPreview = { viewModel.stopSpeaking() },
                onSelectPersona = { viewModel.updatePersonaStyle(it) },
                onSelectLanguage = { viewModel.updateLanguage(it) },
                onToggleAutoSpeak = { viewModel.updateAutoSpeak(it) },
                onToggleGeminiVoice = { viewModel.updateUseGeminiVoice(it) },
                onToggleWakeWord = { viewModel.updateWakeWordEnabled(it) },
                onToggleBackgroundLockScreen = { viewModel.updateBackgroundLockScreenEnabled(it) },
                onSpeechRateChange = { viewModel.updateSpeechRate(it) },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
