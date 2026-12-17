package com.sona.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

class SonaVoice(
    private val context: Context,
    private val onStartSpeaking: () -> Unit = {},
    private val onDoneSpeaking: () -> Unit = {}
) : TextToSpeech.OnInitListener {

    enum class VoiceProfile(val label: String) {
        SONA("Sona (Female)"),
        ULTRON("Ultron (Deep)"),
        JARVIS("Jarvis (Smart)")
    }

    private var tts: TextToSpeech? = null
    private var isReady = false
    private val prefs = context.getSharedPreferences("sona_voice_prefs", Context.MODE_PRIVATE)

    var currentProfile: VoiceProfile = try {
        VoiceProfile.valueOf(
            prefs.getString("voice_profile", VoiceProfile.SONA.name) ?: VoiceProfile.SONA.name
        )
    } catch (e: Exception) {
        VoiceProfile.SONA
    }

    init {
        tts = TextToSpeech(context, this, "com.google.android.tts")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("hi", "IN")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { onStartSpeaking() }
                override fun onDone(utteranceId: String?) { onDoneSpeaking() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { onDoneSpeaking() }
            })
            applyProfile(currentProfile)
            isReady = true
        }
    }

    fun setVoiceProfile(profile: VoiceProfile) {
        currentProfile = profile
        prefs.edit().putString("voice_profile", profile.name).apply()
        if (isReady) {
            applyProfile(profile)
        }
    }

    private fun applyProfile(profile: VoiceProfile) {
        val engine = tts ?: return
        val hiVoices = engine.voices?.filter {
            it.locale.language == "hi" && it.locale.country == "IN"
        } ?: emptyList()

        val femaleVoice = hiVoices.firstOrNull {
            it.name.contains("hia", ignoreCase = true) ||
            it.name.contains("hif", ignoreCase = true) ||
            it.name.contains("female", ignoreCase = true)
        } ?: hiVoices.firstOrNull()

        val maleVoice = hiVoices.firstOrNull {
            it.name.contains("hib", ignoreCase = true) ||
            it.name.contains("hid", ignoreCase = true) ||
            it.name.contains("male", ignoreCase = true)
        } ?: hiVoices.lastOrNull()

        when (profile) {
            VoiceProfile.SONA -> {
                femaleVoice?.let { engine.voice = it }
                engine.setPitch(1.12f)
                engine.setSpeechRate(0.95f)
            }
            VoiceProfile.ULTRON -> {
                maleVoice?.let { engine.voice = it }
                engine.setPitch(0.78f)
                engine.setSpeechRate(0.92f)
            }
            VoiceProfile.JARVIS -> {
                maleVoice?.let { engine.voice = it }
                engine.setPitch(0.96f)
                engine.setSpeechRate(1.04f)
            }
        }
    }

    fun speak(text: String) {
        if (!isReady || text.isBlank()) return
        val cleanText = text.replace("*", "").replace("#", "")
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "sona_${System.currentTimeMillis()}")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
    }
}
