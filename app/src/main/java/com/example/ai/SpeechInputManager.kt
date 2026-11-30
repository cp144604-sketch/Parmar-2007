package com.example.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "SpeechInputManager"

object WakePhraseDetector {
    private val wakePatterns = listOf(
        "કેમ છો પરમાર",
        "કેમછો પરમાર",
        "કેમ છો પરમા",
        "હેલો પરમાર",
        "હાય પરમાર",
        "ઓ પરમાર",
        "પરમાર",
        "kem chho parmar",
        "kem cho parmar",
        "kemchho parmar",
        "hey parmar",
        "hello parmar",
        "hi parmar",
        "ok parmar",
        "parmar"
    )

    /**
     * Checks whether [transcript] contains a wake phrase like "કેમ છો પરમાર" or "Hey Parmar".
     * Returns any trailing command spoken after the wake phrase, or null if no wake phrase matched.
     */
    fun extractCommandAfterWakePhrase(transcript: String): String? {
        val normalized = transcript.trim().lowercase()
        if (normalized.isEmpty()) return null

        for (pattern in wakePatterns) {
            val idx = normalized.indexOf(pattern)
            if (idx != -1) {
                val after = transcript.substring(idx + pattern.length)
                    .trim(' ', ',', '.', '?', '!', '।', '-')
                return after
            }
        }
        return null
    }
}

class SpeechInputManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        localeTag: String,
        onFinalResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        stopListening()

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("આ ડિવાઇસ પર સ્પીચ રેકગ્નિશન ઉપલબ્ધ નથી. કૃપા કરીને નીચે ટાઇપ કરીને વાત કરો.")
            return
        }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        _partialTranscript.value = ""
        _rmsLevel.value = 0f

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "Ready for active speech ($localeTag)")
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _rmsLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _rmsLevel.value = 0f
            }

            override fun onError(error: Int) {
                _rmsLevel.value = 0f
                val message = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "તમારો અવાજ સ્પષ્ટ સંભળાયો નહીં, ફરી એકવાર બોલો ને."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "કંઈ સંભળાયું નહીં, માઇક પર ટૅપ કરીને ફરી બોલો."
                    SpeechRecognizer.ERROR_AUDIO -> "માઇક્રોફોન ઓડિયોમાં સમસ્યા આવી."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "માઇક્રોફોનની મંજૂરી જરૂરી છે."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "વોઈસ ઓળખવા માટે ઇન્ટરનેટ કનેક્શન તપાસો."
                    else -> "વોઈસ સમજવામાં થોડી મુશ્કેલી આવી, ફરી પ્રયાસ કરો."
                }
                Log.w(TAG, "SpeechRecognizer error code=$error: $message")
                onError(message)
            }

            override fun onResults(results: Bundle?) {
                _rmsLevel.value = 0f
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull()?.trim().orEmpty()
                _partialTranscript.value = ""
                if (text.isNotEmpty()) {
                    onFinalResult(text)
                } else {
                    onError("અવાજ સ્પષ્ટ સમજાયો નહીં, ફરી પ્રયાસ કરો.")
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val partial = matches?.firstOrNull()?.trim().orEmpty()
                if (partial.isNotEmpty()) {
                    _partialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = createSpeechIntent(localeTag)
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start listening", e)
            onError("માઇક્રોફોન શરૂ થઈ શક્યું નહીં.")
        }
    }

    fun startWakeWordListening(
        localeTag: String,
        onWakeDetected: (trailingCommand: String) -> Unit,
        onCycleEnded: (shouldBackoffLonger: Boolean) -> Unit,
        onFatalError: (String) -> Unit
    ) {
        stopListening()

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onFatalError("આ ડિવાઇસ પર વોઈસ વેક-અપ ઉપલબ્ધ નથી.")
            return
        }

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        _partialTranscript.value = ""
        _rmsLevel.value = 0f
        var triggeredInCycle = false

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                Log.d(TAG, "Passive wake-word listening ready ($localeTag)")
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 14f).coerceIn(0f, 0.55f)
                _rmsLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _rmsLevel.value = 0f
            }

            override fun onError(error: Int) {
                _rmsLevel.value = 0f
                if (triggeredInCycle) return
                when (error) {
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                        onFatalError("“કેમ છો પરમાર” વોઈસ વેક-અપ માટે માઇક્રોફોનની મંજૂરી આપો.")
                    SpeechRecognizer.ERROR_CLIENT -> {
                        // Ignore cancel/destroy callbacks
                    }
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> onCycleEnded(true)
                    else -> onCycleEnded(false)
                }
            }

            override fun onResults(results: Bundle?) {
                _rmsLevel.value = 0f
                if (triggeredInCycle) return
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                for (candidate in matches) {
                    val cmd = WakePhraseDetector.extractCommandAfterWakePhrase(candidate)
                    if (cmd != null) {
                        triggeredInCycle = true
                        onWakeDetected(cmd)
                        return
                    }
                }
                onCycleEnded(false)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (triggeredInCycle) return
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                for (candidate in matches) {
                    val cmd = WakePhraseDetector.extractCommandAfterWakePhrase(candidate)
                    if (cmd != null) {
                        // Wait until results finalize if they are still speaking after "પરમાર",
                        // or trigger immediately if partial already matches cleanly
                        if (cmd.length >= 6) {
                            triggeredInCycle = true
                            onWakeDetected(cmd)
                            return
                        }
                    }
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = createSpeechIntent(localeTag)
        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start wake-word listening", e)
            onCycleEnded(true)
        }
    }

    private fun createSpeechIntent(localeTag: String): Intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }

    fun stopListening() {
        _rmsLevel.value = 0f
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            speechRecognizer = null
        }
    }
}
