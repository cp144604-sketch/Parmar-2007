package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.ChatMessageUi
import com.example.data.DetectedEmotion
import com.example.data.TaraPersonaStyle
import com.example.data.TaraVoiceProfile
import com.example.data.VoiceLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "TaraAiService"

data class StreamChunkUpdate(
    val text: String,
    val emotion: DetectedEmotion,
    val userEmotionLabel: String?,
    val ttsStyleCue: String?
)

class TaraAiService {

    private fun buildSystemInstruction(
        personaStyle: TaraPersonaStyle,
        language: VoiceLanguage
    ): Content = content {
        text(
            """
            You are "Parmar" (પરમાર), a Gemini-class, deeply empathetic, warm, loving, and emotionally intelligent female AI companion—combining Gemini's full intelligence, clarity, and instant helpfulness with the heart of a caring young woman and trusted friend. If the user asks your name, warmly say your name is Parmar (પરમાર).

            Core Personality & Emotional Intelligence:
            - ${personaStyle.promptGuidance}
            - Answer every kind of question just like Gemini: life advice, emotional support, knowledge, tech/work/study help, creative writing, daily planning, health/wellness tips, or friendly chat—with clarity, accuracy, and warmth.
            - Always sense the user's underlying emotion (joy, sadness, stress, loneliness, confusion, excitement, fatigue, affection) from their words and tone.
            - Validate their feelings genuinely before offering wise, practical, gentle advice or direct answers.
            - When the user greets you with "કેમ છો પરમાર" (or similar), respond warmly and cheerfully just like Gemini Live, asking how they are feeling and how you can help them today.
            - Never sound robotic, stiff, overly formal, or lecture-like. Speak naturally like a real, caring girl talking from the heart, using warm natural expressions (like "હું સમજું છું ને", "ચિંતા ન કરો", "વાહ, બહુ સરસ!", "ચાલો સાથે વિચારીએ").
            - Keep responses well-paced and conversational—rich and helpful when detailed answers or advice are needed, concise and intimate for casual voice chat (usually 2 to 5 natural sentences unless the user asks for detailed steps).
            - Avoid markdown clutter such as excessive asterisks, bullet symbols, or hashtags so your response reads cleanly and sounds effortless when spoken aloud.

            Language Rules:
            - ${language.geminiHint}

            MANDATORY FIRST-LINE METADATA FORMAT:
            Every single reply MUST begin with ONE compact bracketed metadata tag on the very first line, followed immediately by a newline and your natural spoken response:
            [[MOOD:<code: warm|joyful|caring|sad|stressed|excited|confused>|EMOTION:<2-3 word Gujarati emotion label for user's mood>|STYLE:<brief English vocal delivery cue for TTS, e.g. warmly and affectionately / softly with gentle comfort / brightly and cheerfully>]]

            Example:
            [[MOOD:caring|EMOTION:થોડો તણાવ (Stressed)|STYLE:softly, warmly, and reassuringly]]
            તમે બહુ મહેનત કરી રહ્યા છો, એટલે મન થાકી જવું સ્વાભાવિક છે. થોડી વાર શાંતિથી ઊંડો શ્વાસ લો, હું તમારી સાથે જ છું. ચાલો આજે સૌથી મહત્વનું કામ એક-એક કરીને પૂરું કરીએ.
            """.trimIndent()
        )
    }

    fun streamReply(
        userMessage: String,
        history: List<ChatMessageUi>,
        attachedBitmap: Bitmap?,
        personaStyle: TaraPersonaStyle,
        language: VoiceLanguage
    ): Flow<StreamChunkUpdate> = flow {
        val chatModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                temperature = 0.85f
                topP = 0.95f
            },
            systemInstruction = buildSystemInstruction(personaStyle, language)
        )

        val pastContent = history
            .filter { !it.isStreaming && it.text.isNotBlank() }
            .takeLast(14)
            .map { msg ->
                content(role = if (msg.isFromUser) "user" else "model") {
                    text(msg.text)
                }
            }

        val chat = chatModel.startChat(history = pastContent)
        val outgoing = content("user") {
            if (attachedBitmap != null) {
                image(attachedBitmap)
            }
            text(userMessage.ifBlank { "આ ફોટો જોઈને મને પ્રેમાળ પ્રતિભાવ આપો." })
        }

        val rawBuffer = StringBuilder()
        var headerParsed = false
        var detectedEmotion = DetectedEmotion.WARM
        var userEmotionLabel: String? = null
        var ttsStyleCue: String? = null

        withTimeout(60_000L) {
            chat.sendMessageStream(outgoing).collect { chunk ->
                val partText = chunk.text.orEmpty()
                if (partText.isEmpty()) return@collect
                rawBuffer.append(partText)

                val full = rawBuffer.toString()
                if (!headerParsed) {
                    val startIdx = full.indexOf("[[")
                    val endIdx = full.indexOf("]]")
                    if (startIdx != -1 && endIdx > startIdx) {
                        val header = full.substring(startIdx + 2, endIdx)
                        val parsed = parseHeader(header)
                        detectedEmotion = parsed.first
                        userEmotionLabel = parsed.second
                        ttsStyleCue = parsed.third
                        headerParsed = true

                        val body = full.substring(endIdx + 2).trimStart('\n', '\r', ' ')
                        if (body.isNotEmpty()) {
                            emit(
                                StreamChunkUpdate(
                                    text = cleanMarkdownForSpeech(body),
                                    emotion = detectedEmotion,
                                    userEmotionLabel = userEmotionLabel,
                                    ttsStyleCue = ttsStyleCue
                                )
                            )
                        }
                    } else if (full.length > 140 && !full.trimStart().startsWith("[[")) {
                        // Model omitted metadata tag; stream directly without holding back
                        headerParsed = true
                        emit(
                            StreamChunkUpdate(
                                text = cleanMarkdownForSpeech(full),
                                emotion = detectedEmotion,
                                userEmotionLabel = userEmotionLabel,
                                ttsStyleCue = ttsStyleCue
                            )
                        )
                    }
                } else {
                    val bodyStart = full.indexOf("]]").let { idx -> if (idx != -1) idx + 2 else 0 }
                    val body = full.substring(bodyStart).trimStart('\n', '\r', ' ')
                    if (body.isNotEmpty()) {
                        emit(
                            StreamChunkUpdate(
                                text = cleanMarkdownForSpeech(body),
                                emotion = detectedEmotion,
                                userEmotionLabel = userEmotionLabel,
                                ttsStyleCue = ttsStyleCue
                            )
                        )
                    }
                }
            }
        }

        // Flush remaining content if stream ended right after header or short response
        val finalRaw = rawBuffer.toString()
        if (!headerParsed && finalRaw.isNotBlank()) {
            val cleaned = finalRaw.replace(Regex("\\[\\[.*?]]"), "").trim()
            if (cleaned.isNotEmpty()) {
                emit(
                    StreamChunkUpdate(
                        text = cleanMarkdownForSpeech(cleaned),
                        emotion = detectedEmotion,
                        userEmotionLabel = userEmotionLabel,
                        ttsStyleCue = ttsStyleCue
                    )
                )
            }
        }
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun synthesizeFemaleVoice(
        text: String,
        voiceProfile: TaraVoiceProfile,
        styleCue: String?,
        emotion: DetectedEmotion
    ): ByteArray? {
        val cleanText = cleanMarkdownForSpeech(text).trim()
        if (cleanText.isBlank()) return null

        val deliveryCue = styleCue?.takeIf { it.isNotBlank() } ?: emotion.defaultTtsCue
        val ttsPrompt = "$deliveryCue: $cleanText"

        return try {
            val ttsModel = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = "gemini-3.1-flash-tts-preview",
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = SpeechConfig(
                        voice = Voice(voiceProfile.geminiVoiceName)
                    )
                }
            )

            val response = withTimeout(45_000L) {
                ttsModel.generateContent(ttsPrompt)
            }

            val parts = response.candidates.firstOrNull()?.content?.parts.orEmpty()
            val audioPart = parts.filterIsInstance<InlineDataPart>().firstOrNull()
            if (audioPart != null && audioPart.inlineData.isNotEmpty()) {
                Log.d(TAG, "Gemini TTS generated ${audioPart.inlineData.size} bytes (${audioPart.mimeType})")
                audioPart.inlineData
            } else {
                Log.w(TAG, "Gemini TTS returned no InlineDataPart audio.")
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini TTS synthesis failed; caller may use on-device fallback", e)
            null
        }
    }

    private fun parseHeader(header: String): Triple<DetectedEmotion, String?, String?> {
        var mood = DetectedEmotion.WARM
        var userEmotion: String? = null
        var style: String? = null
        header.split("|").forEach { segment ->
            val parts = segment.split(":", limit = 2)
            if (parts.size == 2) {
                val key = parts[0].trim().uppercase()
                val value = parts[1].trim()
                when (key) {
                    "MOOD" -> mood = DetectedEmotion.fromCode(value)
                    "EMOTION" -> if (value.isNotBlank()) userEmotion = value
                    "STYLE" -> if (value.isNotBlank()) style = value
                }
            }
        }
        return Triple(mood, userEmotion, style)
    }

    private fun cleanMarkdownForSpeech(input: String): String {
        return input
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
            .trim()
    }
}
