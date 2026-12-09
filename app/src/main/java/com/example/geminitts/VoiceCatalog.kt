package com.example.geminitts

import android.speech.tts.Voice
import java.util.Locale

data class GeminiVoiceOption(
    val id: String,
    val displayName: String,
    val prebuiltVoiceName: String,
    val bcp47Language: String,
    val locale: Locale,
    val styleHint: String
)

object VoiceCatalog {
    const val PREFS_NAME = "gemini_tts_prefs"
    const val KEY_API_KEY = "api_key"
    const val KEY_VOICE_ID = "selected_voice_id"
    const val KEY_MODEL = "selected_model"
    const val KEY_LAST_ERROR = "last_error"

    const val DEFAULT_MODEL = "gemini-3.8-flash-lite-tts"

    val models = listOf(
        "gemini-3.8-flash-lite-tts",
        "gemini-3.8-flash-tts",
        "gemini-3.1-flash-tts-preview",
        "gemini-2.5-flash-tts"
    )

    val voices = listOf(
        GeminiVoiceOption(
            id = "en-in-kore-female",
            displayName = "English (India) - Female (Kore)",
            prebuiltVoiceName = "Kore",
            bcp47Language = "en-IN",
            locale = Locale("en", "IN"),
            styleHint = "Clear, natural Indian English screen reader voice"
        ),
        GeminiVoiceOption(
            id = "en-in-leda-female",
            displayName = "English (India) - Female (Leda)",
            prebuiltVoiceName = "Leda",
            bcp47Language = "en-IN",
            locale = Locale("en", "IN"),
            styleHint = "Warm, natural Indian English screen reader voice"
        ),
        GeminiVoiceOption(
            id = "en-in-charon-male",
            displayName = "English (India) - Male (Charon)",
            prebuiltVoiceName = "Charon",
            bcp47Language = "en-IN",
            locale = Locale("en", "IN"),
            styleHint = "Clear, informative Indian English screen reader voice"
        ),
        GeminiVoiceOption(
            id = "en-in-orus-male",
            displayName = "English (India) - Male (Orus)",
            prebuiltVoiceName = "Orus",
            bcp47Language = "en-IN",
            locale = Locale("en", "IN"),
            styleHint = "Steady, natural Indian English screen reader voice"
        ),
        GeminiVoiceOption(
            id = "en-us-aoede-female",
            displayName = "English (US) - Female (Aoede)",
            prebuiltVoiceName = "Aoede",
            bcp47Language = "en-US",
            locale = Locale.US,
            styleHint = "Clear, friendly US English screen reader voice"
        ),
        GeminiVoiceOption(
            id = "en-us-zephyr-female",
            displayName = "English (US) - Female (Zephyr)",
            prebuiltVoiceName = "Zephyr",
            bcp47Language = "en-US",
            locale = Locale.US,
            styleHint = "Bright, natural US English screen reader voice"
        ),
        GeminiVoiceOption(
            id = "en-us-orus-male",
            displayName = "English (US) - Male (Orus)",
            prebuiltVoiceName = "Orus",
            bcp47Language = "en-US",
            locale = Locale.US,
            styleHint = "Clear, steady US English screen reader voice"
        ),
        GeminiVoiceOption(
            id = "en-us-puck-male",
            displayName = "English (US) - Male (Puck)",
            prebuiltVoiceName = "Puck",
            bcp47Language = "en-US",
            locale = Locale.US,
            styleHint = "Natural, upbeat US English screen reader voice"
        )
    )

    fun findById(id: String?): GeminiVoiceOption {
        return voices.firstOrNull { it.id == id } ?: voices.first()
    }

    fun toAndroidVoices(): List<Voice> {
        return voices.map { option ->
            Voice(
                option.id,
                option.locale,
                Voice.QUALITY_VERY_HIGH,
                Voice.LATENCY_NORMAL,
                true,
                emptySet()
            )
        }
    }
}
