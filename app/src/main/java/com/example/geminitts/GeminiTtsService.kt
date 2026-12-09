package com.example.geminitts

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.speech.tts.Voice
import android.util.Base64
import android.util.LruCache
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

class GeminiTtsService : TextToSpeechService() {

    private val stopRequested = AtomicBoolean(false)
    private val activeConnection = AtomicReference<HttpURLConnection?>(null)

    @Volatile
    private var currentVoiceId: String = VoiceCatalog.voices.first().id

    data class AudioPayload(val pcmBytes: ByteArray, val sampleRate: Int)

    private val audioCache = object : LruCache<String, AudioPayload>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: AudioPayload): Int {
            return value.pcmBytes.size
        }
    }

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences(VoiceCatalog.PREFS_NAME, MODE_PRIVATE)
        currentVoiceId = prefs.getString(VoiceCatalog.KEY_VOICE_ID, VoiceCatalog.voices.first().id)
            ?: VoiceCatalog.voices.first().id
    }

    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?): Int {
        val normLang = lang?.lowercase(Locale.ROOT) ?: return TextToSpeech.LANG_NOT_SUPPORTED
        if (normLang != "eng" && normLang != "en") {
            return TextToSpeech.LANG_NOT_SUPPORTED
        }
        val normCountry = country?.uppercase(Locale.ROOT).orEmpty()
        return when (normCountry) {
            "IND", "IN", "USA", "US" -> TextToSpeech.LANG_COUNTRY_AVAILABLE
            "" -> TextToSpeech.LANG_AVAILABLE
            else -> TextToSpeech.LANG_AVAILABLE
        }
    }

    override fun onGetLanguage(): Array<String> {
        val voice = getSelectedVoice()
        val country = if (voice.bcp47Language == "en-IN") "IND" else "USA"
        return arrayOf("eng", country, "")
    }

    override fun onLoadLanguage(lang: String?, country: String?, variant: String?): Int {
        return onIsLanguageAvailable(lang, country, variant)
    }

    override fun onGetVoices(): List<Voice> {
        return VoiceCatalog.toAndroidVoices()
    }

    override fun onIsValidVoiceName(voiceName: String?): Int {
        return if (VoiceCatalog.voices.any { it.id == voiceName }) {
            TextToSpeech.SUCCESS
        } else {
            TextToSpeech.ERROR
        }
    }

    override fun onLoadVoice(voiceName: String?): Int {
        if (voiceName != null && VoiceCatalog.voices.any { it.id == voiceName }) {
            currentVoiceId = voiceName
            return TextToSpeech.SUCCESS
        }
        return TextToSpeech.ERROR
    }

    override fun onGetDefaultVoiceNameFor(lang: String?, country: String?, variant: String?): String {
        val normCountry = country?.uppercase(Locale.ROOT).orEmpty()
        return if (normCountry == "USA" || normCountry == "US") {
            "en-us-aoede-female"
        } else {
            "en-in-kore-female"
        }
    }

    override fun onStop() {
        stopRequested.set(true)
        activeConnection.getAndSet(null)?.disconnect()
    }

    override fun onSynthesizeText(request: SynthesisRequest?, callback: SynthesisCallback?) {
        if (request == null || callback == null) return
        val text = request.charSequenceText?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            callback.start(24000, AudioFormat.ENCODING_PCM_16BIT, 1)
            callback.done()
            return
        }

        stopRequested.set(false)

        val prefs = getSharedPreferences(VoiceCatalog.PREFS_NAME, MODE_PRIVATE)
        val apiKey = prefs.getString(VoiceCatalog.KEY_API_KEY, "")?.trim().orEmpty()
        if (apiKey.isEmpty()) {
            saveError("API key is empty.")
            callback.error()
            return
        }

        val model = prefs.getString(VoiceCatalog.KEY_MODEL, VoiceCatalog.DEFAULT_MODEL)
            ?: VoiceCatalog.DEFAULT_MODEL
        val voiceOption = VoiceCatalog.findById(request.voiceName ?: getSelectedVoice().id)
        val cacheKey = "$model|${voiceOption.id}|$text"

        try {
            val payload = audioCache.get(cacheKey) ?: synthesizeWithGemini(apiKey, model, voiceOption, text)?.also {
                if (it.pcmBytes.isNotEmpty() && it.pcmBytes.size <= 1024 * 1024) {
                    audioCache.put(cacheKey, it)
                }
            }

            if (stopRequested.get() || payload == null) {
                callback.error()
                return
            }

            saveError("")
            val pcmBytes = payload.pcmBytes
            callback.start(payload.sampleRate, AudioFormat.ENCODING_PCM_16BIT, 1)
            // Keep chunk size even (2-byte aligned for 16-bit PCM)
            val maxChunk = (callback.maxBufferSize.coerceAtLeast(4096)) and 1.inv()
            var offset = 0
            while (offset < pcmBytes.size && !stopRequested.get()) {
                val remaining = (pcmBytes.size - offset) and 1.inv()
                if (remaining <= 0) break
                val len = min(maxChunk, remaining)
                val status = callback.audioAvailable(pcmBytes, offset, len)
                if (status != TextToSpeech.SUCCESS) {
                    break
                }
                offset += len
            }
            callback.done()
        } catch (e: Exception) {
            saveError("Exception: ${e.message}")
            callback.error()
        } finally {
            activeConnection.set(null)
        }
    }

    private fun saveError(msg: String) {
        getSharedPreferences(VoiceCatalog.PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(VoiceCatalog.KEY_LAST_ERROR, msg)
            .apply()
    }

    private fun getSelectedVoice(): GeminiVoiceOption {
        val prefs = getSharedPreferences(VoiceCatalog.PREFS_NAME, MODE_PRIVATE)
        val savedId = prefs.getString(VoiceCatalog.KEY_VOICE_ID, currentVoiceId)
        return VoiceCatalog.findById(savedId)
    }

    private fun synthesizeWithGemini(
        apiKey: String,
        model: String,
        voice: GeminiVoiceOption,
        text: String
    ): AudioPayload? {
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 20000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("x-goog-api-key", apiKey)
        }
        activeConnection.set(conn)

        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().apply {
                        put(JSONObject().apply {
                            put("text", text)
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().apply { put("AUDIO") })
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voice.prebuiltVoiceName)
                        })
                    })
                    put("languageCode", voice.bcp47Language)
                })
            })
        }

        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
            writer.write(payload.toString())
            writer.flush()
        }

        val code = conn.responseCode
        if (code !in 200..299) {
            val errStream = conn.errorStream ?: conn.inputStream
            val errBody = errStream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            saveError("HTTP $code: ${errBody.take(300)}")
            return null
        }

        val responseText = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use {
            it.readText()
        }

        val json = JSONObject(responseText)
        val candidates = json.optJSONArray("candidates") ?: run {
            saveError("No candidates in response: ${responseText.take(250)}")
            return null
        }
        if (candidates.length() == 0) {
            saveError("Empty candidates in response.")
            return null
        }
        val parts = candidates.getJSONObject(0)
            .optJSONObject("content")
            ?.optJSONArray("parts") ?: run {
            saveError("No audio parts in response.")
            return null
        }

        for (i in 0 until parts.length()) {
            val inlineData = parts.getJSONObject(i).optJSONObject("inlineData")
            if (inlineData != null) {
                val b64 = inlineData.optString("data", "")
                val mime = inlineData.optString("mimeType", "")
                if (b64.isNotEmpty()) {
                    val raw = Base64.decode(b64, Base64.DEFAULT)
                    val parsedRate = parseRateFromMime(mime) ?: 24000
                    return extractCleanPcm(raw, parsedRate)
                }
            }
        }
        saveError("Audio data missing in response.")
        return null
    }

    private fun parseRateFromMime(mime: String): Int? {
        val match = Regex("rate=(\\d+)").find(mime) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private fun extractCleanPcm(bytes: ByteArray, defaultRate: Int): AudioPayload {
        // Check for RIFF/WAVE header and extract exact "data" chunk + sample rate
        if (bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'A'.code.toByte() &&
            bytes[10] == 'V'.code.toByte() &&
            bytes[11] == 'E'.code.toByte()
        ) {
            var sampleRate = defaultRate
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(bytes, pos + 4, 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .int
                val dataStart = pos + 8
                if (chunkId == "fmt " && chunkSize >= 16 && dataStart + 8 <= bytes.size) {
                    sampleRate = ByteBuffer.wrap(bytes, dataStart + 4, 4)
                        .order(ByteOrder.LITTLE_ENDIAN)
                        .int
                } else if (chunkId == "data" && chunkSize > 0) {
                    val end = min(bytes.size, dataStart + chunkSize)
                    val evenEnd = dataStart + ((end - dataStart) and 1.inv())
                    return AudioPayload(bytes.copyOfRange(dataStart, evenEnd), sampleRate)
                }
                val next = dataStart + chunkSize + (chunkSize and 1)
                if (next <= pos) break
                pos = next
            }
            val fallbackEnd = 44 + ((bytes.size - 44) and 1.inv())
            return AudioPayload(bytes.copyOfRange(44, fallbackEnd), sampleRate)
        }

        // Raw 16-bit PCM: ensure even byte length
        val evenLen = bytes.size and 1.inv()
        val clean = if (evenLen == bytes.size) bytes else bytes.copyOf(evenLen)
        return AudioPayload(clean, defaultRate)
    }
}
