package com.example.data

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.EmotionCaring
import com.example.ui.theme.EmotionExcited
import com.example.ui.theme.EmotionJoyful
import com.example.ui.theme.EmotionReflective
import com.example.ui.theme.EmotionSadComfort
import com.example.ui.theme.EmotionStressedCalm
import com.example.ui.theme.EmotionWarm

enum class TaraVoiceProfile(
    val geminiVoiceName: String,
    val gujaratiTitle: String,
    val subtitle: String,
    val samplePhrase: String
) {
    SULAFAT(
        geminiVoiceName = "Sulafat",
        gujaratiTitle = "સુલફત • હૂંફાળો અને પ્રેમાળ",
        subtitle = "Warm & Affectionate (વાસ્તવિક મીઠો સ્ત્રી અવાજ)",
        samplePhrase = "નમસ્તે! હું પરમાર છું. તમારી દરેક વાત અને લાગણી સમજવા હું હંમેશા તમારી સાથે છું."
    ),
    VINDEMIATRIX(
        geminiVoiceName = "Vindemiatrix",
        gujaratiTitle = "વિન્ડેમિયાટ્રિક્સ • કોમળ અને શાંત",
        subtitle = "Gentle & Soothing (મનને શાંતિ આપતો કોમળ અવાજ)",
        samplePhrase = "ચિંતા ન કરશો, ઊંડો શ્વાસ લો. આપણે સાથે મળીને બધું સરખું કરી લેશું."
    ),
    LEDA(
        geminiVoiceName = "Leda",
        gujaratiTitle = "લેડા • યુવાન અને મિત્રતાભર્યો",
        subtitle = "Youthful & Friendly (સખી જેવો તાજગીભર્યો અવાજ)",
        samplePhrase = "અરે વાહ! આ સાંભળીને મને બહુ આનંદ થયો. ચાલો આગળ શું કરવું એ વિચારીએ!"
    ),
    ZEPHYR(
        geminiVoiceName = "Zephyr",
        gujaratiTitle = "ઝેફિર • તેજસ્વી અને ખુશમિજાજ",
        subtitle = "Bright & Cheerful (ઉત્સાહથી ભરેલો મધુર અવાજ)",
        samplePhrase = "તમારો દિવસ શુભ અને ખુશીઓથી ભરેલો રહે! બોલો આજે શું વાત કરવી છે?"
    )
}

enum class TaraPersonaStyle(
    val gujaratiTitle: String,
    val description: String,
    val promptGuidance: String
) {
    LOVING_FRIEND(
        gujaratiTitle = "પ્રેમાળ સખી",
        description = "લાગણીશીલ, હૂંફાળી અને દિલથી વાત કરનારી ખાસ દોસ્ત",
        promptGuidance = "Speak like a deeply caring, affectionate, emotionally attentive best friend who uses warm Gujarati expressions naturally and makes the user feel truly heard and cherished."
    ),
    WISE_ADVISOR(
        gujaratiTitle = "સમજદાર સલાહકાર",
        description = "જીવન, કારકિર્દી અને સંબંધોમાં સ્પષ્ટ અને હૂંફાળી સલાહ",
        promptGuidance = "Combine gentle emotional warmth with clear, thoughtful, practical life advice—helping the user find clarity step by step without sounding cold or robotic."
    ),
    CALM_COMPANION(
        gujaratiTitle = "શાંત અને દિલાસો આપનાર",
        description = "તણાવ, એકલતા કે ઉદાસીમાં મન હળવું કરનારી સાથી",
        promptGuidance = "Be exceptionally soothing, patient, and comforting. Validate feelings softly, offer grounding calm, and speak with tender reassurance."
    )
}

enum class VoiceLanguage(
    val label: String,
    val speechLocaleTag: String,
    val geminiHint: String
) {
    AUTO("સ્વયં (ગુજરાતી મુખ્ય)", "gu-IN", "Reply primarily in natural, sweet Gujarati unless the user explicitly writes or speaks in Hindi or English, in which case mirror their language warmly."),
    GUJARATI("ગુજરાતી", "gu-IN", "Always reply in natural, conversational, loving Gujarati."),
    HINDI("हिन्दी", "hi-IN", "Always reply in natural, conversational, warm Hindi."),
    ENGLISH("English", "en-IN", "Always reply in warm, natural, empathetic English.")
}

enum class DetectedEmotion(
    val code: String,
    val gujaratiLabel: String,
    val auraColor: Color,
    val defaultTtsCue: String
) {
    WARM("warm", "હૂંફાળો સંવાદ", EmotionWarm, "Say warmly and affectionately in a natural young woman's voice"),
    JOYFUL("joyful", "ખુશી અને આનંદ", EmotionJoyful, "Say happily and cheerfully with a gentle smile in your voice"),
    CARING("caring", "પ્રેમ અને સંભાળ", EmotionCaring, "Say tenderly and lovingly with deep warmth"),
    SAD("sad", "દિલાસો અને સહાનુભૂતિ", EmotionSadComfort, "Say softly, gently, and with deep empathy and comfort"),
    STRESSED("stressed", "શાંતિ અને હળવાશ", EmotionStressedCalm, "Say calmly, soothingly, and reassuringly"),
    EXCITED("excited", "ઉત્સાહ", EmotionExcited, "Say brightly and enthusiastically with warm energy"),
    CONFUSED("confused", "માર્ગદર્શન અને સ્પષ્ટતા", EmotionReflective, "Say clearly, thoughtfully, and reassuringly");

    companion object {
        fun fromCode(raw: String?): DetectedEmotion {
            val normalized = raw?.trim()?.lowercase() ?: return WARM
            return entries.firstOrNull { it.code == normalized } ?: WARM
        }
    }
}

data class UserPreferences(
    val voiceProfile: TaraVoiceProfile = TaraVoiceProfile.SULAFAT,
    val personaStyle: TaraPersonaStyle = TaraPersonaStyle.LOVING_FRIEND,
    val language: VoiceLanguage = VoiceLanguage.AUTO,
    val autoSpeakEnabled: Boolean = true,
    val useGeminiNaturalVoice: Boolean = true,
    val speechRate: Float = 1.0f,
    val wakeWordEnabled: Boolean = true,
    val backgroundLockScreenEnabled: Boolean = true
)

data class ChatMessageUi(
    val id: Long = 0L,
    val sessionId: Long,
    val isFromUser: Boolean,
    val text: String,
    val emotion: DetectedEmotion = DetectedEmotion.WARM,
    val userEmotionLabel: String? = null,
    val ttsStyleCue: String? = null,
    val imageUri: String? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false
)

enum class VoiceInteractionState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}
