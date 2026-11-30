package com.example.ai

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

private const val TAG = "VoicePlayer"

class VoicePlayer(context: Context) {

    private val appContext = context.applicationContext
    private var audioTrack: AudioTrack? = null
    @Volatile
    private var isStoppedManually = false

    private var androidTts: TextToSpeech? = null
    private var isTtsReady = false
    private val ttsInitDeferred = CompletableDeferred<Boolean>()

    private val _playbackAmplitude = MutableStateFlow(0f)
    val playbackAmplitude: StateFlow<Float> = _playbackAmplitude.asStateFlow()

    init {
        androidTts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isTtsReady = true
                configureFemaleSystemVoice(Locale.forLanguageTag("gu-IN"))
                ttsInitDeferred.complete(true)
            } else {
                Log.w(TAG, "Android TextToSpeech initialization failed with status $status")
                ttsInitDeferred.complete(false)
            }
        }
    }

    private fun configureFemaleSystemVoice(locale: Locale) {
        val tts = androidTts ?: return
        val res = tts.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.forLanguageTag("hi-IN"))
        }
        try {
            val voices = tts.voices.orEmpty()
            val preferred = voices.firstOrNull { voice ->
                val langMatch = voice.locale.language == locale.language ||
                    voice.locale.language == "gu" ||
                    voice.locale.language == "hi"
                val name = voice.name.lowercase()
                langMatch && (name.contains("female") || name.contains("-f-") || name.contains("sfg") || name.contains("wavenet-a") || name.contains("wavenet-d"))
            } ?: voices.firstOrNull { voice ->
                voice.locale.language == locale.language || voice.locale.language == "gu"
            }
            if (preferred != null) {
                tts.voice = preferred
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not inspect system TTS voices", e)
        }
        // Slightly warm feminine pitch and natural pacing
        tts.setPitch(1.08f)
        tts.setSpeechRate(0.98f)
    }

    suspend fun playPcmBytes(rawBytes: ByteArray, speechRate: Float = 1.0f): Boolean {
        if (rawBytes.isEmpty()) return false
        isStoppedManually = false

        val pcmBytes = stripWavHeaderIfPresent(rawBytes)
        val baseSampleRate = 24000
        val effectiveSampleRate = (baseSampleRate * speechRate.coerceIn(0.8f, 1.3f)).toInt()

        return withContext(Dispatchers.IO) {
            try {
                stopInternal()
                isStoppedManually = false

                val minBufferSize = AudioTrack.getMinBufferSize(
                    effectiveSampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(effectiveSampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBufferSize * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                audioTrack = track
                track.play()

                val chunkSize = 2048
                var offset = 0
                while (offset < pcmBytes.size && !isStoppedManually) {
                    val count = min(chunkSize, pcmBytes.size - offset)
                    val written = track.write(pcmBytes, offset, count)
                    if (written < 0) break

                    _playbackAmplitude.value = computeNormalizedAmplitude(pcmBytes, offset, count)
                    offset += written
                }

                if (!isStoppedManually) {
                    try {
                        track.stop()
                    } catch (_: IllegalStateException) {
                    }
                }
                track.release()
                if (audioTrack === track) {
                    audioTrack = null
                }
                _playbackAmplitude.value = 0f
                !isStoppedManually
            } catch (e: Exception) {
                Log.e(TAG, "Error playing PCM audio", e)
                _playbackAmplitude.value = 0f
                false
            }
        }
    }

    suspend fun speakWithDeviceFallback(text: String, localeTag: String, speechRate: Float = 1.0f): Boolean {
        val ready = if (ttsInitDeferred.isCompleted) isTtsReady else ttsInitDeferred.await()
        if (!ready) return false
        val tts = androidTts ?: return false

        isStoppedManually = false
        configureFemaleSystemVoice(Locale.forLanguageTag(localeTag))
        tts.setSpeechRate((0.98f * speechRate).coerceIn(0.7f, 1.4f))

        val utteranceDone = CompletableDeferred<Boolean>()
        val utteranceId = "tara_${System.currentTimeMillis()}"

        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                _playbackAmplitude.value = 0.65f
            }

            override fun onDone(id: String?) {
                _playbackAmplitude.value = 0f
                if (!utteranceDone.isCompleted) utteranceDone.complete(true)
            }

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) {
                _playbackAmplitude.value = 0f
                if (!utteranceDone.isCompleted) utteranceDone.complete(false)
            }

            override fun onError(id: String?, errorCode: Int) {
                _playbackAmplitude.value = 0f
                if (!utteranceDone.isCompleted) utteranceDone.complete(false)
            }
        })

        val params = Bundle()
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        return utteranceDone.await()
    }

    fun stop() {
        isStoppedManually = true
        stopInternal()
        try {
            androidTts?.stop()
        } catch (_: Exception) {
        }
        _playbackAmplitude.value = 0f
    }

    private fun stopInternal() {
        try {
            audioTrack?.let { track ->
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.pause()
                    track.flush()
                    track.stop()
                }
                track.release()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed stopping AudioTrack cleanly", e)
        } finally {
            audioTrack = null
        }
    }

    fun release() {
        stop()
        try {
            androidTts?.shutdown()
        } catch (_: Exception) {
        }
        androidTts = null
    }

    private fun stripWavHeaderIfPresent(bytes: ByteArray): ByteArray {
        if (bytes.size > 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        ) {
            return bytes.copyOfRange(44, bytes.size)
        }
        return bytes
    }

    private fun computeNormalizedAmplitude(bytes: ByteArray, offset: Int, length: Int): Float {
        var maxSample = 0
        var i = offset
        val end = offset + length - 1
        while (i < end) {
            val low = bytes[i].toInt() and 0xFF
            val high = bytes[i + 1].toInt()
            val sample = (high shl 8) or low
            val magnitude = abs(sample)
            if (magnitude > maxSample) maxSample = magnitude
            i += 4
        }
        return (maxSample / 18000f).coerceIn(0.15f, 1.0f)
    }
}
