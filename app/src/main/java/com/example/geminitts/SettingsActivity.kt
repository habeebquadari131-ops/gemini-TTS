package com.example.geminitts

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.textfield.TextInputEditText

class SettingsActivity : AppCompatActivity() {

    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val prefs = getSharedPreferences(VoiceCatalog.PREFS_NAME, MODE_PRIVATE)
        val editApiKey = findViewById<TextInputEditText>(R.id.editApiKey)
        val spinnerVoice = findViewById<Spinner>(R.id.spinnerVoice)
        val spinnerModel = findViewById<Spinner>(R.id.spinnerModel)
        val btnSave = findViewById<Button>(R.id.btnSave)
        val btnTest = findViewById<Button>(R.id.btnTest)
        val btnOpenTtsSettings = findViewById<Button>(R.id.btnOpenTtsSettings)
        val txtStatus = findViewById<TextView>(R.id.txtStatus)

        editApiKey.setText(prefs.getString(VoiceCatalog.KEY_API_KEY, ""))

        val voiceLabels = VoiceCatalog.voices.map { it.displayName }
        spinnerVoice.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, voiceLabels)
        val savedVoiceId = prefs.getString(VoiceCatalog.KEY_VOICE_ID, VoiceCatalog.voices.first().id)
        val voiceIndex = VoiceCatalog.voices.indexOfFirst { it.id == savedVoiceId }.coerceAtLeast(0)
        spinnerVoice.setSelection(voiceIndex)

        spinnerModel.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, VoiceCatalog.models)
        val savedModel = prefs.getString(VoiceCatalog.KEY_MODEL, VoiceCatalog.DEFAULT_MODEL)
        val modelIndex = VoiceCatalog.models.indexOf(savedModel).coerceAtLeast(0)
        spinnerModel.setSelection(modelIndex)

        fun saveCurrentPrefs() {
            val selectedVoice = VoiceCatalog.voices[spinnerVoice.selectedItemPosition]
            val selectedModel = VoiceCatalog.models[spinnerModel.selectedItemPosition]
            prefs.edit()
                .putString(VoiceCatalog.KEY_API_KEY, editApiKey.text?.toString()?.trim().orEmpty())
                .putString(VoiceCatalog.KEY_VOICE_ID, selectedVoice.id)
                .putString(VoiceCatalog.KEY_MODEL, selectedModel)
                .putString(VoiceCatalog.KEY_LAST_ERROR, "")
                .apply()
        }

        btnSave.setOnClickListener {
            saveCurrentPrefs()
            txtStatus.text = "Saved! Now select Gemini TalkBack TTS in Android TTS Settings."
        }

        btnTest.setOnClickListener {
            saveCurrentPrefs()
            val selectedVoice = VoiceCatalog.voices[spinnerVoice.selectedItemPosition]
            txtStatus.text = "Initializing TTS test..."
            tts?.shutdown()
            tts = TextToSpeech(this, { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            runOnUiThread {
                                txtStatus.text = "Speaking with ${selectedVoice.displayName}..."
                            }
                        }

                        override fun onDone(utteranceId: String?) {
                            runOnUiThread {
                                txtStatus.text = "Success! ${selectedVoice.displayName} spoke."
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            val err = prefs.getString(VoiceCatalog.KEY_LAST_ERROR, "Unknown error")
                            runOnUiThread {
                                txtStatus.text = "Speech failed: $err"
                            }
                        }
                    })
                    tts?.language = selectedVoice.locale
                    val voiceObj = tts?.voices?.firstOrNull { it.name == selectedVoice.id }
                    if (voiceObj != null) {
                        tts?.voice = voiceObj
                    }
                    tts?.speak(
                        "TalkBack is ready with ${selectedVoice.displayName}.",
                        TextToSpeech.QUEUE_FLUSH,
                        null,
                        "test_utterance"
                    )
                } else {
                    txtStatus.text = "TTS init failed (code $status). Set Gemini TalkBack TTS as Preferred Engine first."
                }
            }, packageName)
        }

        btnOpenTtsSettings.setOnClickListener {
            try {
                startActivity(Intent("com.android.settings.TTS_SETTINGS"))
            } catch (_: Exception) {
                startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }
}
