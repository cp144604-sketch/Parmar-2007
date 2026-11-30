package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ParmarBackgroundState
import com.example.ai.ParmarVoiceService
import com.example.ai.SpeechInputManager
import com.example.ai.TaraAiService
import com.example.ai.VoicePlayer
import com.example.data.ChatMessageUi
import com.example.data.ChatRepository
import com.example.data.DetectedEmotion
import com.example.data.PreferencesRepository
import com.example.data.SessionEntity
import com.example.data.TaraDatabase
import com.example.data.TaraPersonaStyle
import com.example.data.TaraVoiceProfile
import com.example.data.UserPreferences
import com.example.data.VoiceInteractionState
import com.example.data.VoiceLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

private const val TAG = "TaraViewModel"

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

class TaraViewModel(application: Application) : AndroidViewModel(application) {

    private val database = TaraDatabase.getInstance(application)
    private val chatRepository = ChatRepository(database.chatDao())
    private val prefsRepository = PreferencesRepository(application)
    private val aiService = TaraAiService()
    private val voicePlayer = VoicePlayer(application)
    private val speechInput = SpeechInputManager(application)

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _voiceState = MutableStateFlow(VoiceInteractionState.IDLE)
    val voiceState: StateFlow<VoiceInteractionState> = _voiceState.asStateFlow()

    private val _isWakeWordActive = MutableStateFlow(false)
    val isWakeWordActive: StateFlow<Boolean> = _isWakeWordActive.asStateFlow()

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    private val _streamingMessage = MutableStateFlow<ChatMessageUi?>(null)

    private val _activeEmotion = MutableStateFlow(DetectedEmotion.WARM)
    val activeEmotion: StateFlow<DetectedEmotion> = _activeEmotion.asStateFlow()

    private val _userMoodLabel = MutableStateFlow<String?>(null)
    val userMoodLabel: StateFlow<String?> = _userMoodLabel.asStateFlow()

    private val _attachedImageUri = MutableStateFlow<Uri?>(null)
    val attachedImageUri: StateFlow<Uri?> = _attachedImageUri.asStateFlow()

    private val _isLiveCallActive = MutableStateFlow(false)
    val isLiveCallActive: StateFlow<Boolean> = _isLiveCallActive.asStateFlow()

    private val _handsFreeEnabled = MutableStateFlow(true)
    val handsFreeEnabled: StateFlow<Boolean> = _handsFreeEnabled.asStateFlow()

    private val _statusNotice = MutableStateFlow<String?>(null)
    val statusNotice: StateFlow<String?> = _statusNotice.asStateFlow()

    private val _previewingVoice = MutableStateFlow<TaraVoiceProfile?>(null)
    val previewingVoice: StateFlow<TaraVoiceProfile?> = _previewingVoice.asStateFlow()

    val isBackgroundServiceRunning: StateFlow<Boolean> = ParmarBackgroundState.isServiceRunning
    val partialTranscript: StateFlow<String> = speechInput.partialTranscript

    val preferences: StateFlow<UserPreferences> = prefsRepository.userPreferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = UserPreferences()
        )

    val sessions: StateFlow<List<SessionEntity>> = chatRepository.sessions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    @Suppress("OPT_IN_USAGE")
    private val persistedMessages: StateFlow<List<ChatMessageUi>> = _activeSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else chatRepository.observeMessages(id)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val messages: StateFlow<List<ChatMessageUi>> = combine(
        persistedMessages,
        _streamingMessage
    ) { saved, streaming ->
        if (streaming != null) saved + streaming else saved
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val audioAmplitude: StateFlow<Float> = combine(
        _voiceState,
        speechInput.rmsLevel,
        voicePlayer.playbackAmplitude
    ) { state, micRms, playAmp ->
        when (state) {
            VoiceInteractionState.LISTENING -> micRms
            VoiceInteractionState.SPEAKING -> playAmp
            else -> 0f
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0f
    )

    private var activeGenerationJob: Job? = null
    private var activeSpeechJob: Job? = null
    private var wakeRestartJob: Job? = null
    private var isAppForeground = false
    private var wakeErrorStreak = 0

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                syncBackgroundServiceState(prefs)
                if (prefs.wakeWordEnabled) {
                    maybeStartWakeWordListening()
                } else {
                    stopWakeWordListening()
                }
            }
        }
    }

    fun hasMicPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            getApplication(),
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun onAppForeground() {
        isAppForeground = true
        wakeErrorStreak = 0
        val prefs = preferences.value
        if (prefs.wakeWordEnabled && prefs.backgroundLockScreenEnabled && hasMicPermission()) {
            ParmarVoiceService.startStandby(getApplication(), _activeSessionId.value)
            ParmarVoiceService.sendCommand(
                getApplication(),
                ParmarVoiceService.ACTION_PAUSE_BACKGROUND_WAKE,
                _activeSessionId.value
            )
        }
        maybeStartWakeWordListening()
    }

    fun onAppBackground() {
        isAppForeground = false
        stopWakeWordListening()
        val prefs = preferences.value
        if (prefs.wakeWordEnabled && prefs.backgroundLockScreenEnabled && hasMicPermission() && !_isLiveCallActive.value) {
            ParmarVoiceService.sendCommand(
                getApplication(),
                ParmarVoiceService.ACTION_RESUME_BACKGROUND_WAKE,
                _activeSessionId.value
            )
        }
    }

    fun onMicPermissionGranted() {
        wakeErrorStreak = 0
        syncBackgroundServiceState(preferences.value)
        maybeStartWakeWordListening()
    }

    private fun syncBackgroundServiceState(prefs: UserPreferences) {
        if (!isAppForeground) return
        if (prefs.wakeWordEnabled && prefs.backgroundLockScreenEnabled && hasMicPermission()) {
            ParmarVoiceService.startStandby(getApplication(), _activeSessionId.value)
        } else {
            ParmarVoiceService.stop(getApplication())
        }
    }

    fun attachImage(uri: Uri?) {
        _attachedImageUri.value = uri
    }

    fun clearStatusNotice() {
        _statusNotice.value = null
    }

    fun startNewChat() {
        stopAllAudioAndGeneration()
        _activeSessionId.value = null
        _activeEmotion.value = DetectedEmotion.WARM
        _userMoodLabel.value = null
        _attachedImageUri.value = null
        _aiState.value = AiUiState.Idle
        maybeStartWakeWordListening()
    }

    fun selectSession(sessionId: Long) {
        stopAllAudioAndGeneration()
        _activeSessionId.value = sessionId
        _aiState.value = AiUiState.Idle
        maybeStartWakeWordListening()
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            if (_activeSessionId.value == sessionId) {
                startNewChat()
            }
            chatRepository.deleteSession(sessionId)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            startNewChat()
            chatRepository.clearAllSessions()
        }
    }

    fun toggleLiveCall(active: Boolean) {
        _isLiveCallActive.value = active
        if (active) {
            stopWakeWordListening()
        } else {
            speechInput.stopListening()
            voicePlayer.stop()
            if (_voiceState.value == VoiceInteractionState.LISTENING ||
                _voiceState.value == VoiceInteractionState.SPEAKING
            ) {
                _voiceState.value = VoiceInteractionState.IDLE
            }
            maybeStartWakeWordListening()
        }
    }

    fun setHandsFreeEnabled(enabled: Boolean) {
        _handsFreeEnabled.value = enabled
    }

    fun sendMessage(
        rawText: String,
        fromVoiceInput: Boolean = false,
        followUpListenAfterReply: Boolean = false
    ) {
        val text = rawText.trim()
        val imageUri = _attachedImageUri.value
        if (text.isEmpty() && imageUri == null) return

        stopWakeWordListening()
        _attachedImageUri.value = null
        _statusNotice.value = null
        activeGenerationJob?.cancel()
        activeSpeechJob?.cancel()
        voicePlayer.stop()

        activeGenerationJob = viewModelScope.launch {
            _aiState.value = AiUiState.Loading
            _voiceState.value = VoiceInteractionState.THINKING

            try {
                val sessionId = _activeSessionId.value ?: chatRepository.createSession(
                    title = text.ifBlank { "ફોટો વાતચીત" }.take(36)
                ).also { newId ->
                    _activeSessionId.value = newId
                }

                val historyBeforeSend = chatRepository.getMessagesOnce(sessionId)

                val userMsg = ChatMessageUi(
                    sessionId = sessionId,
                    isFromUser = true,
                    text = text.ifBlank { "આ ફોટો જુઓ ને પરમાર" },
                    imageUri = imageUri?.toString(),
                    timestamp = System.currentTimeMillis()
                )
                chatRepository.addMessage(userMsg)

                val bitmap = imageUri?.let { decodeScaledBitmap(it) }
                val prefs = preferences.value

                var latestText = ""
                var latestEmotion = _activeEmotion.value
                var latestUserMood: String? = null
                var latestCue: String? = null

                aiService.streamReply(
                    userMessage = userMsg.text,
                    history = historyBeforeSend,
                    attachedBitmap = bitmap,
                    personaStyle = prefs.personaStyle,
                    language = prefs.language
                ).collect { update ->
                    latestText = update.text
                    latestEmotion = update.emotion
                    latestUserMood = update.userEmotionLabel
                    latestCue = update.ttsStyleCue

                    _activeEmotion.value = latestEmotion
                    if (!latestUserMood.isNullOrBlank()) {
                        _userMoodLabel.value = latestUserMood
                    }

                    _aiState.value = AiUiState.Streaming(latestText)
                    _streamingMessage.value = ChatMessageUi(
                        id = -1L,
                        sessionId = sessionId,
                        isFromUser = false,
                        text = latestText,
                        emotion = latestEmotion,
                        userEmotionLabel = latestUserMood,
                        ttsStyleCue = latestCue,
                        isStreaming = true
                    )
                }

                _streamingMessage.value = null

                if (latestText.isBlank()) {
                    _aiState.value = AiUiState.Error("પરમાર તરફથી જવાબ મળ્યો નહીં, કૃપા કરીને ફરી પ્રયાસ કરો.")
                    _voiceState.value = VoiceInteractionState.IDLE
                    maybeStartWakeWordListening()
                    return@launch
                }

                val savedReply = ChatMessageUi(
                    sessionId = sessionId,
                    isFromUser = false,
                    text = latestText,
                    emotion = latestEmotion,
                    userEmotionLabel = latestUserMood,
                    ttsStyleCue = latestCue,
                    timestamp = System.currentTimeMillis()
                )
                chatRepository.addMessage(savedReply)

                val sessionTitle = historyBeforeSend.firstOrNull { it.isFromUser }?.text?.take(36)
                    ?: userMsg.text.take(36)
                chatRepository.updateSessionSummary(
                    sessionId = sessionId,
                    title = sessionTitle,
                    emotion = latestEmotion,
                    snippet = latestText
                )

                _aiState.value = AiUiState.Success(latestText)

                val shouldSpeak = prefs.autoSpeakEnabled || fromVoiceInput || _isLiveCallActive.value
                if (shouldSpeak) {
                    val shouldContinueListening =
                        (_isLiveCallActive.value && _handsFreeEnabled.value) || followUpListenAfterReply
                    speakMessageInternal(
                        text = latestText,
                        emotion = latestEmotion,
                        styleCue = latestCue,
                        continueListeningAfter = shouldContinueListening
                    )
                } else {
                    _voiceState.value = VoiceInteractionState.IDLE
                    maybeStartWakeWordListening()
                }
            } catch (e: TimeoutCancellationException) {
                _streamingMessage.value = null
                Log.e(TAG, "Gemini stream timed out", e)
                _aiState.value = AiUiState.Error("જવાબ આપવામાં સમય લાગ્યો (Timeout). કૃપા કરીને ફરી પ્રયાસ કરો.")
                _voiceState.value = VoiceInteractionState.IDLE
                maybeStartWakeWordListening()
            } catch (e: CancellationException) {
                _streamingMessage.value = null
                throw e
            } catch (e: Exception) {
                _streamingMessage.value = null
                Log.e(TAG, "Failed generating Parmar reply", e)
                _aiState.value = AiUiState.Error(
                    e.localizedMessage ?: "AI સાથે કનેક્ટ થવામાં મુશ્કેલી આવી. ઇન્ટરનેટ તપાસો."
                )
                _voiceState.value = VoiceInteractionState.IDLE
                maybeStartWakeWordListening()
            }
        }
    }

    fun startVoiceListening() {
        stopWakeWordListening()
        _statusNotice.value = null
        voicePlayer.stop()
        activeSpeechJob?.cancel()

        if (!speechInput.isAvailable()) {
            _statusNotice.value = "આ ડિવાઇસ પર Google સ્પીચ રેકગ્નિશન ઉપલબ્ધ નથી. તમે ટાઇપ કરીને વાત કરી શકો છો."
            _voiceState.value = VoiceInteractionState.IDLE
            return
        }

        _voiceState.value = VoiceInteractionState.LISTENING
        val localeTag = preferences.value.language.speechLocaleTag

        speechInput.startListening(
            localeTag = localeTag,
            onFinalResult = { spokenText ->
                _voiceState.value = VoiceInteractionState.THINKING
                sendMessage(spokenText, fromVoiceInput = true)
            },
            onError = { errMsg ->
                _voiceState.value = VoiceInteractionState.IDLE
                _statusNotice.value = errMsg
                maybeStartWakeWordListening()
            }
        )
    }

    fun stopVoiceListening() {
        speechInput.stopListening()
        if (_voiceState.value == VoiceInteractionState.LISTENING) {
            _voiceState.value = VoiceInteractionState.IDLE
        }
        maybeStartWakeWordListening()
    }

    fun replayMessageVoice(message: ChatMessageUi) {
        if (message.text.isBlank()) return
        stopWakeWordListening()
        activeSpeechJob?.cancel()
        speechInput.stopListening()
        voicePlayer.stop()

        activeSpeechJob = viewModelScope.launch {
            speakMessageInternal(
                text = message.text,
                emotion = message.emotion,
                styleCue = message.ttsStyleCue,
                continueListeningAfter = false
            )
        }
    }

    fun stopSpeaking() {
        activeSpeechJob?.cancel()
        voicePlayer.stop()
        _previewingVoice.value = null
        if (_voiceState.value == VoiceInteractionState.SPEAKING) {
            _voiceState.value = VoiceInteractionState.IDLE
        }
        maybeStartWakeWordListening()
    }

    fun interruptAndListen() {
        stopSpeaking()
        startVoiceListening()
    }

    fun previewVoiceProfile(profile: TaraVoiceProfile) {
        stopWakeWordListening()
        activeSpeechJob?.cancel()
        voicePlayer.stop()
        _previewingVoice.value = profile

        activeSpeechJob = viewModelScope.launch {
            _voiceState.value = VoiceInteractionState.SPEAKING
            val prefs = preferences.value
            val pcm = if (prefs.useGeminiNaturalVoice) {
                aiService.synthesizeFemaleVoice(
                    text = profile.samplePhrase,
                    voiceProfile = profile,
                    styleCue = "Say warmly, naturally, and affectionately in a real young woman's voice",
                    emotion = DetectedEmotion.WARM
                )
            } else null

            val played = if (pcm != null) {
                voicePlayer.playPcmBytes(pcm, prefs.speechRate)
            } else {
                voicePlayer.speakWithDeviceFallback(
                    text = profile.samplePhrase,
                    localeTag = prefs.language.speechLocaleTag,
                    speechRate = prefs.speechRate
                )
            }

            if (!played) {
                _statusNotice.value = "અવાજ ચલાવવામાં મુશ્કેલી આવી."
            }
            _previewingVoice.value = null
            _voiceState.value = VoiceInteractionState.IDLE
            maybeStartWakeWordListening()
        }
    }

    private fun maybeStartWakeWordListening() {
        val prefs = preferences.value
        if (!isAppForeground ||
            !prefs.wakeWordEnabled ||
            !hasMicPermission() ||
            !speechInput.isAvailable() ||
            _isLiveCallActive.value ||
            _voiceState.value != VoiceInteractionState.IDLE
        ) {
            if (_isWakeWordActive.value && (_voiceState.value != VoiceInteractionState.IDLE || !prefs.wakeWordEnabled || !isAppForeground)) {
                stopWakeWordListening()
            }
            return
        }

        if (_isWakeWordActive.value) return
        _isWakeWordActive.value = true
        launchWakeCycle()
    }

    private fun launchWakeCycle() {
        val prefs = preferences.value
        if (!isAppForeground ||
            !prefs.wakeWordEnabled ||
            !hasMicPermission() ||
            _isLiveCallActive.value ||
            _voiceState.value != VoiceInteractionState.IDLE
        ) {
            _isWakeWordActive.value = false
            return
        }

        speechInput.startWakeWordListening(
            localeTag = prefs.language.speechLocaleTag,
            onWakeDetected = { trailingCommand ->
                _isWakeWordActive.value = false
                wakeErrorStreak = 0
                playWakeChime()
                if (trailingCommand.isNotBlank()) {
                    // User said e.g. "કેમ છો પરમાર, મને એક સલાહ આપો"
                    sendMessage(
                        rawText = trailingCommand,
                        fromVoiceInput = true,
                        followUpListenAfterReply = false
                    )
                } else {
                    // User said "કેમ છો પરમાર" -> Greet warmly like Gemini and auto-listen for their question!
                    sendMessage(
                        rawText = "કેમ છો પરમાર",
                        fromVoiceInput = true,
                        followUpListenAfterReply = true
                    )
                }
            },
            onCycleEnded = { shouldBackoffLonger ->
                if (!isAppForeground ||
                    !preferences.value.wakeWordEnabled ||
                    _isLiveCallActive.value ||
                    _voiceState.value != VoiceInteractionState.IDLE
                ) {
                    _isWakeWordActive.value = false
                    return@startWakeWordListening
                }
                if (shouldBackoffLonger) {
                    wakeErrorStreak++
                } else {
                    wakeErrorStreak = 0
                }
                if (wakeErrorStreak >= 5) {
                    _isWakeWordActive.value = false
                    _statusNotice.value = "“કેમ છો પરમાર” વેક-અપ થોડું રોકાયું છે, ફરી ચાલુ કરવા માઇક પર ટૅપ કરો."
                    return@startWakeWordListening
                }
                wakeRestartJob?.cancel()
                wakeRestartJob = viewModelScope.launch {
                    delay(if (shouldBackoffLonger) 1400L else 450L)
                    if (_isWakeWordActive.value &&
                        isAppForeground &&
                        preferences.value.wakeWordEnabled &&
                        _voiceState.value == VoiceInteractionState.IDLE
                    ) {
                        launchWakeCycle()
                    }
                }
            },
            onFatalError = { msg ->
                _isWakeWordActive.value = false
                _statusNotice.value = msg
            }
        )
    }

    private fun stopWakeWordListening() {
        wakeRestartJob?.cancel()
        if (_isWakeWordActive.value) {
            _isWakeWordActive.value = false
            speechInput.stopListening()
        }
    }

    private fun playWakeChime() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 130)
            viewModelScope.launch {
                delay(200L)
                try {
                    tone.release()
                } catch (_: Exception) {
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to play wake chime", e)
        }
    }

    private suspend fun speakMessageInternal(
        text: String,
        emotion: DetectedEmotion,
        styleCue: String?,
        continueListeningAfter: Boolean
    ) {
        val prefs = preferences.value
        _voiceState.value = VoiceInteractionState.SPEAKING

        try {
            val pcmBytes = if (prefs.useGeminiNaturalVoice) {
                aiService.synthesizeFemaleVoice(
                    text = text,
                    voiceProfile = prefs.voiceProfile,
                    styleCue = styleCue,
                    emotion = emotion
                )
            } else {
                null
            }

            val completed = if (pcmBytes != null) {
                voicePlayer.playPcmBytes(pcmBytes, prefs.speechRate)
            } else {
                voicePlayer.speakWithDeviceFallback(
                    text = text,
                    localeTag = prefs.language.speechLocaleTag,
                    speechRate = prefs.speechRate
                )
            }

            _voiceState.value = VoiceInteractionState.IDLE

            if (completed && continueListeningAfter && isAppForeground) {
                delay(350L)
                if (_voiceState.value == VoiceInteractionState.IDLE) {
                    startVoiceListening()
                }
            } else {
                maybeStartWakeWordListening()
            }
        } catch (e: CancellationException) {
            _voiceState.value = VoiceInteractionState.IDLE
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Error during voice playback", e)
            _voiceState.value = VoiceInteractionState.IDLE
            maybeStartWakeWordListening()
        }
    }

    private fun stopAllAudioAndGeneration() {
        stopWakeWordListening()
        activeGenerationJob?.cancel()
        activeSpeechJob?.cancel()
        _streamingMessage.value = null
        speechInput.stopListening()
        voicePlayer.stop()
        _voiceState.value = VoiceInteractionState.IDLE
    }

    private suspend fun decodeScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val resolver = getApplication<Application>().contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val maxDim = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1024) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode attached image", e)
            null
        }
    }

    fun updateVoiceProfile(profile: TaraVoiceProfile) {
        viewModelScope.launch { prefsRepository.setVoiceProfile(profile) }
    }

    fun updatePersonaStyle(style: TaraPersonaStyle) {
        viewModelScope.launch { prefsRepository.setPersonaStyle(style) }
    }

    fun updateLanguage(language: VoiceLanguage) {
        viewModelScope.launch { prefsRepository.setLanguage(language) }
    }

    fun updateAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setAutoSpeak(enabled) }
    }

    fun updateUseGeminiVoice(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setUseGeminiVoice(enabled) }
    }

    fun updateSpeechRate(rate: Float) {
        viewModelScope.launch { prefsRepository.setSpeechRate(rate) }
    }

    fun updateWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setWakeWordEnabled(enabled) }
    }

    fun updateBackgroundLockScreenEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepository.setBackgroundLockScreenEnabled(enabled) }
    }

    override fun onCleared() {
        super.onCleared()
        stopWakeWordListening()
        speechInput.stopListening()
        voicePlayer.release()
    }
}
