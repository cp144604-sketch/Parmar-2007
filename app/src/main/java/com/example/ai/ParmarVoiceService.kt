package com.example.ai

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ChatMessageUi
import com.example.data.ChatRepository
import com.example.data.DetectedEmotion
import com.example.data.PreferencesRepository
import com.example.data.TaraDatabase
import com.example.data.UserPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val TAG = "ParmarVoiceService"
private const val CHANNEL_ID = "parmar_voice_channel"
private const val NOTIFICATION_ID = 7001

object ParmarBackgroundState {
    private val _isServiceRunning = MutableStateFlow(false)
    val isServiceRunning: StateFlow<Boolean> = _isServiceRunning.asStateFlow()

    private val _isBackgroundListening = MutableStateFlow(false)
    val isBackgroundListening: StateFlow<Boolean> = _isBackgroundListening.asStateFlow()

    internal fun setRunning(running: Boolean) {
        _isServiceRunning.value = running
    }

    internal fun setListening(listening: Boolean) {
        _isBackgroundListening.value = listening
    }
}

class ParmarVoiceService : Service() {

    companion object {
        const val ACTION_START_STANDBY = "com.example.action.START_STANDBY"
        const val ACTION_RESUME_BACKGROUND_WAKE = "com.example.action.RESUME_BACKGROUND_WAKE"
        const val ACTION_PAUSE_BACKGROUND_WAKE = "com.example.action.PAUSE_BACKGROUND_WAKE"
        const val ACTION_ASK_NOW = "com.example.action.ASK_NOW"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val EXTRA_ACTIVE_SESSION_ID = "extra_active_session_id"

        fun startStandby(context: Context, activeSessionId: Long?) {
            val intent = Intent(context, ParmarVoiceService::class.java).apply {
                action = ACTION_START_STANDBY
                activeSessionId?.let { putExtra(EXTRA_ACTIVE_SESSION_ID, it) }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendCommand(context: Context, action: String, activeSessionId: Long? = null) {
            val intent = Intent(context, ParmarVoiceService::class.java).apply {
                this.action = action
                activeSessionId?.let { putExtra(EXTRA_ACTIVE_SESSION_ID, it) }
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to send command $action to service", e)
            }
        }

        fun stop(context: Context) {
            try {
                context.stopService(Intent(context, ParmarVoiceService::class.java))
            } catch (_: Exception) {
            }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var prefsRepository: PreferencesRepository
    private lateinit var chatRepository: ChatRepository
    private lateinit var aiService: TaraAiService
    private lateinit var voicePlayer: VoicePlayer
    private lateinit var speechInput: SpeechInputManager

    private var isAppInForeground = true
    private var isBusyHandlingQuery = false
    private var currentSessionId: Long? = null
    private var wakeRestartJob: Job? = null
    private var queryJob: Job? = null
    private var wakeErrorStreak = 0

    override fun onCreate() {
        super.onCreate()
        prefsRepository = PreferencesRepository(applicationContext)
        chatRepository = ChatRepository(TaraDatabase.getInstance(applicationContext).chatDao())
        aiService = TaraAiService()
        voicePlayer = VoicePlayer(applicationContext)
        speechInput = SpeechInputManager(applicationContext)
        createNotificationChannel()
        ParmarBackgroundState.setRunning(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.hasExtra(EXTRA_ACTIVE_SESSION_ID) == true) {
            val id = intent.getLongExtra(EXTRA_ACTIVE_SESSION_ID, -1L)
            if (id > 0L) currentSessionId = id
        }

        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopAllListeningAndSpeech()
                ParmarBackgroundState.setRunning(false)
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START_STANDBY -> {
                isAppInForeground = true
                if (!promoteToForeground("“કેમ છો પરમાર” લોક સ્ક્રીન અને બેકગ્રાઉન્ડમાં તૈયાર છે")) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                pauseBackgroundRecognizer()
            }

            ACTION_PAUSE_BACKGROUND_WAKE -> {
                isAppInForeground = true
                pauseBackgroundRecognizer()
                updateNotification("પરમાર સક્રિય છે — એપમાં વાતચીત ચાલુ છે")
            }

            ACTION_RESUME_BACKGROUND_WAKE -> {
                isAppInForeground = false
                if (!promoteToForeground("“કેમ છો પરમાર” બોલો — લોક સ્ક્રીન પર પણ સાંભળી રહી છું")) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                wakeErrorStreak = 0
                startBackgroundWakeLoop()
            }

            ACTION_ASK_NOW -> {
                isAppInForeground = false
                if (!promoteToForeground("હું સાંભળી રહી છું... બોલો ને ♥")) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                triggerActiveListenInService()
            }

            else -> {
                // System restarted STICKY service after app closure
                isAppInForeground = false
                if (!promoteToForeground("“કેમ છો પરમાર” બોલો — બેકગ્રાઉન્ડમાં તૈયાર છું")) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startBackgroundWakeLoop()
            }
        }

        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // App was swiped/closed by user: seamlessly continue wake-word listening in background
        isAppInForeground = false
        wakeErrorStreak = 0
        updateNotification("એપ બંધ છે છતાં “કેમ છો પરમાર” માટે સાંભળી રહી છું ♥")
        startBackgroundWakeLoop()
    }

    private fun promoteToForeground(statusText: String): Boolean {
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "RECORD_AUDIO not granted; cannot start microphone foreground service.")
            return false
        }

        return try {
            val notification = buildNotification(statusText)
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                Log.e(TAG, "Foreground service start not allowed from background", e)
            } else {
                Log.e(TAG, "Failed starting microphone foreground service", e)
            }
            false
        }
    }

    private fun startBackgroundWakeLoop() {
        if (isAppInForeground || isBusyHandlingQuery) return
        if (!speechInput.isAvailable()) return

        serviceScope.launch {
            val prefs = prefsRepository.userPreferences.first()
            if (!prefs.wakeWordEnabled || !prefs.backgroundLockScreenEnabled) {
                pauseBackgroundRecognizer()
                return@launch
            }

            ParmarBackgroundState.setListening(true)
            speechInput.startWakeWordListening(
                localeTag = prefs.language.speechLocaleTag,
                onWakeDetected = { trailingCommand ->
                    ParmarBackgroundState.setListening(false)
                    wakeErrorStreak = 0
                    playWakeChime()
                    if (trailingCommand.isNotBlank()) {
                        handleBackgroundPrompt(trailingCommand, listenFollowUp = false)
                    } else {
                        handleBackgroundPrompt("કેમ છો પરમાર", listenFollowUp = true)
                    }
                },
                onCycleEnded = { shouldBackoffLonger ->
                    ParmarBackgroundState.setListening(false)
                    if (isAppInForeground || isBusyHandlingQuery) return@startWakeWordListening
                    if (shouldBackoffLonger) wakeErrorStreak++ else wakeErrorStreak = 0
                    if (wakeErrorStreak >= 6) {
                        updateNotification("વોઈસ સ્ટેન્ડબાય — વાત કરવા 'વાત કરો' ટૅપ કરો")
                        return@startWakeWordListening
                    }
                    wakeRestartJob?.cancel()
                    wakeRestartJob = serviceScope.launch {
                        delay(if (shouldBackoffLonger) 1800L else 500L)
                        startBackgroundWakeLoop()
                    }
                },
                onFatalError = { msg ->
                    ParmarBackgroundState.setListening(false)
                    updateNotification(msg)
                }
            )
        }
    }

    private fun triggerActiveListenInService() {
        wakeRestartJob?.cancel()
        queryJob?.cancel()
        voicePlayer.stop()
        speechInput.stopListening()
        isBusyHandlingQuery = true
        ParmarBackgroundState.setListening(true)
        updateNotification("હું સાંભળી રહી છું... દિલથી બોલો ♥")

        serviceScope.launch {
            val prefs = prefsRepository.userPreferences.first()
            speechInput.startListening(
                localeTag = prefs.language.speechLocaleTag,
                onFinalResult = { spoken ->
                    ParmarBackgroundState.setListening(false)
                    handleBackgroundPrompt(spoken, listenFollowUp = false)
                },
                onError = { errMsg ->
                    ParmarBackgroundState.setListening(false)
                    isBusyHandlingQuery = false
                    updateNotification(errMsg)
                    if (!isAppInForeground) {
                        serviceScope.launch {
                            delay(900L)
                            startBackgroundWakeLoop()
                        }
                    }
                }
            )
        }
    }

    private fun handleBackgroundPrompt(promptText: String, listenFollowUp: Boolean) {
        wakeRestartJob?.cancel()
        queryJob?.cancel()
        isBusyHandlingQuery = true
        updateNotification("પરમાર વિચારી રહી છે...")

        val wakeLock = acquireCpuWakeLock()
        queryJob = serviceScope.launch {
            try {
                val prefs: UserPreferences = prefsRepository.userPreferences.first()
                val sessionId = currentSessionId ?: chatRepository.createSession(
                    title = promptText.take(36)
                ).also { currentSessionId = it }

                val history = chatRepository.getMessagesOnce(sessionId)
                chatRepository.addMessage(
                    ChatMessageUi(
                        sessionId = sessionId,
                        isFromUser = true,
                        text = promptText,
                        timestamp = System.currentTimeMillis()
                    )
                )

                var finalReply = ""
                var finalEmotion = DetectedEmotion.WARM
                var finalUserMood: String? = null
                var finalStyleCue: String? = null

                aiService.streamReply(
                    userMessage = promptText,
                    history = history,
                    attachedBitmap = null,
                    personaStyle = prefs.personaStyle,
                    language = prefs.language
                ).collect { chunk ->
                    finalReply = chunk.text
                    finalEmotion = chunk.emotion
                    finalUserMood = chunk.userEmotionLabel
                    finalStyleCue = chunk.ttsStyleCue
                }

                if (finalReply.isNotBlank()) {
                    chatRepository.addMessage(
                        ChatMessageUi(
                            sessionId = sessionId,
                            isFromUser = false,
                            text = finalReply,
                            emotion = finalEmotion,
                            userEmotionLabel = finalUserMood,
                            ttsStyleCue = finalStyleCue,
                            timestamp = System.currentTimeMillis()
                        )
                    )
                    val title = history.firstOrNull { it.isFromUser }?.text?.take(36) ?: promptText.take(36)
                    chatRepository.updateSessionSummary(
                        sessionId = sessionId,
                        title = title,
                        emotion = finalEmotion,
                        snippet = finalReply
                    )

                    updateNotification("પરમાર: ${finalReply.take(90)}")

                    val pcm = if (prefs.useGeminiNaturalVoice) {
                        aiService.synthesizeFemaleVoice(
                            text = finalReply,
                            voiceProfile = prefs.voiceProfile,
                            styleCue = finalStyleCue,
                            emotion = finalEmotion
                        )
                    } else null

                    if (pcm != null) {
                        voicePlayer.playPcmBytes(pcm, prefs.speechRate)
                    } else {
                        voicePlayer.speakWithDeviceFallback(
                            text = finalReply,
                            localeTag = prefs.language.speechLocaleTag,
                            speechRate = prefs.speechRate
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Background AI response failed", e)
                updateNotification("જવાબ આપવામાં મુશ્કેલી આવી, ફરી “કેમ છો પરમાર” બોલો")
            } finally {
                releaseCpuWakeLock(wakeLock)
                isBusyHandlingQuery = false
                if (!isAppInForeground) {
                    if (listenFollowUp) {
                        delay(350L)
                        triggerActiveListenInService()
                    } else {
                        updateNotification("“કેમ છો પરમાર” બોલો — લોક સ્ક્રીન પર પણ સાંભળી રહી છું")
                        startBackgroundWakeLoop()
                    }
                }
            }
        }
    }

    private fun pauseBackgroundRecognizer() {
        wakeRestartJob?.cancel()
        if (!isBusyHandlingQuery) {
            speechInput.stopListening()
            ParmarBackgroundState.setListening(false)
        }
    }

    private fun stopAllListeningAndSpeech() {
        wakeRestartJob?.cancel()
        queryJob?.cancel()
        isBusyHandlingQuery = false
        ParmarBackgroundState.setListening(false)
        speechInput.stopListening()
        voicePlayer.stop()
    }

    private fun playWakeChime() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 140)
            serviceScope.launch {
                delay(220L)
                try {
                    tone.release()
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to play wake chime in service", e)
        }
    }

    private fun acquireCpuWakeLock(): PowerManager.WakeLock? {
        return try {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ParmarAI::VoiceWakeLock").apply {
                acquire(60_000L)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed acquiring WakeLock", e)
            null
        }
    }

    private fun releaseCpuWakeLock(wakeLock: PowerManager.WakeLock?) {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "પરમાર AI વોઈસ સહાયક",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "લોક સ્ક્રીન અને એપ બંધ હોય ત્યારે પણ “કેમ છો પરમાર” સાંભળવા માટે"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val askNowIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, ParmarVoiceService::class.java).apply { action = ACTION_ASK_NOW },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            12,
            Intent(this, ParmarVoiceService::class.java).apply { action = ACTION_STOP_SERVICE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("પરમાર • Parmar AI")
            .setContentText(statusText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(statusText))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(android.R.drawable.ic_btn_speak_now, "વાત કરો", askNowIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "બંધ કરો", stopIntent)
            .build()
    }

    private fun updateNotification(statusText: String) {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm.notify(NOTIFICATION_ID, buildNotification(statusText))
        } catch (e: Exception) {
            Log.w(TAG, "Unable to update notification", e)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopAllListeningAndSpeech()
        ParmarBackgroundState.setRunning(false)
        voicePlayer.release()
        serviceScope.cancel()
        super.onDestroy()
    }
}
