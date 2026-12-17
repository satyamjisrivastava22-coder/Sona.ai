package com.sona.ai

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

class SonaVoice(
    private val context: Context,
    private val onStartSpeaking: () -> Unit = {},
    private val onDoneSpeaking: () -> Unit = {}
) : TextToSpeech.OnInitListener {

    enum class VoiceProfile(val label: String, val elevenVoiceId: String, val openAiVoice: String) {
        SONA("Sona (Realistic Female)", "21m00Tcm4TlvDq8ikWAM", "nova"),
        ULTRON("Ultron (Deep Male)", "pNInz6obpgDQGcFmaJgB", "onyx"),
        JARVIS("Jarvis (Smart Male)", "VR6AewLTigWG4xSOukaG", "echo")
    }

    private var tts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var isReady = false
    private val prefs = context.getSharedPreferences("sona_voice_prefs", Context.MODE_PRIVATE)
    private val cacheDir = File(context.filesDir, "sona_voice_cache").apply { mkdirs() }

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
            applyOfflineProfile(currentProfile)
            isReady = true
        }
    }

    fun setVoiceProfile(profile: VoiceProfile) {
        currentProfile = profile
        prefs.edit().putString("voice_profile", profile.name).apply()
        if (isReady) applyOfflineProfile(profile)
    }

    private fun applyOfflineProfile(profile: VoiceProfile) {
        val engine = tts ?: return
        val hiVoices = engine.voices?.filter {
            it.locale.language == "hi" && it.locale.country == "IN"
        } ?: emptyList()

        val sorted = hiVoices.sortedByDescending { it.quality }
        val bestFemale: Voice? = sorted.firstOrNull {
            !it.isNetworkConnectionRequired && (it.name.contains("hia", true) || it.name.contains("hif", true) || it.name.contains("female", true))
        } ?: sorted.firstOrNull()
        val bestMale: Voice? = sorted.firstOrNull {
            !it.isNetworkConnectionRequired && (it.name.contains("hib", true) || it.name.contains("hid", true) || it.name.contains("male", true))
        } ?: sorted.lastOrNull()

        when (profile) {
            VoiceProfile.SONA -> { bestFemale?.let { engine.voice = it }; engine.setPitch(1.08f); engine.setSpeechRate(0.95f) }
            VoiceProfile.ULTRON -> { bestMale?.let { engine.voice = it }; engine.setPitch(0.76f); engine.setSpeechRate(0.90f) }
            VoiceProfile.JARVIS -> { bestMale?.let { engine.voice = it }; engine.setPitch(0.96f); engine.setSpeechRate(1.03f) }
        }
    }

    fun speak(text: String) {
        if (text.isBlank()) return
        val cleanText = text.replace("*", "").replace("#", "").trim()
        stopAudio()

        val cachedFile = File(cacheDir, "${currentProfile.name}_${hash(cleanText)}.mp3")

        Thread {
            if (cachedFile.exists() && cachedFile.length() > 500) {
                playMp3File(cachedFile)
                return@Thread
            }

            // 1. ElevenLabs Voice
            val elevenKey = ApiRouter.getKey(context, ApiRouter.KEY_ELEVENLABS)
            if (elevenKey.isNotEmpty() && downloadElevenLabs(cleanText, elevenKey, currentProfile.elevenVoiceId, cachedFile)) {
                playMp3File(cachedFile)
                return@Thread
            }

            // 2. OpenAI / ChatGPT Voice
            val openAiKey = ApiRouter.getKey(context, ApiRouter.KEY_OPENAI)
            if (openAiKey.startsWith("sk-") && !openAiKey.startsWith("sk-or-") && !openAiKey.startsWith("sk-ant-")) {
                if (downloadOpenAiTts(cleanText, openAiKey, currentProfile.openAiVoice, cachedFile)) {
                    playMp3File(cachedFile)
                    return@Thread
                }
            }

            // 3. Free Online Hindi MP3
            if (downloadFreeOnlineHindiTts(cleanText, cachedFile)) {
                playMp3File(cachedFile)
                return@Thread
            }

            // 4. Offline Local Hindi Voice
            if (isReady) {
                applyOfflineProfile(currentProfile)
                tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, "sona_${System.currentTimeMillis()}")
            }
        }.start()
    }

    private fun downloadElevenLabs(text: String, apiKey: String, voiceId: String, outFile: File): Boolean {
        return try {
            val conn = (URL("https://api.elevenlabs.io/v1/text-to-speech/$voiceId").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 12000
                setRequestProperty("xi-api-key", apiKey)
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "audio/mpeg")
                doOutput = true
            }
            val body = JSONObject().apply {
                put("text", text.take(400))
                put("model_id", "eleven_multilingual_v2")
            }
            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            if (conn.responseCode !in 200..299) return false
            conn.inputStream.use { inp -> FileOutputStream(outFile).use { out -> inp.copyTo(out) } }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun downloadOpenAiTts(text: String, apiKey: String, voiceName: String, outFile: File): Boolean {
        return try {
            val conn = (URL("https://api.openai.com/v1/audio/speech").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 12000
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
            }
            val body = JSONObject().apply {
                put("model", "tts-1")
                put("input", text.take(400))
                put("voice", voiceName)
            }
            OutputStreamWriter(conn.outputStream).use { it.write(body.toString()) }
            if (conn.responseCode !in 200..299) return false
            conn.inputStream.use { inp -> FileOutputStream(outFile).use { out -> inp.copyTo(out) } }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun downloadFreeOnlineHindiTts(text: String, outFile: File): Boolean {
        return try {
            val encoded = URLEncoder.encode(text.take(180), "UTF-8")
            val conn = (URL("https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=hi&q=$encoded").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 10000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode !in 200..299) return false
            conn.inputStream.use { inp -> FileOutputStream(outFile).use { out -> inp.copyTo(out) } }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun playMp3File(file: File) {
        onStartSpeaking()
        mediaPlayer = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener { onDoneSpeaking(); it.release(); mediaPlayer = null }
            setOnErrorListener { mp, _, _ -> onDoneSpeaking(); mp.release(); mediaPlayer = null; true }
            prepare()
            start()
        }
    }

    private fun hash(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }.take(12)
    }

    private fun stopAudio() {
        try { mediaPlayer?.stop(); mediaPlayer?.release() } catch (_: Exception) {}
        mediaPlayer = null
    }

    fun shutdown() {
        stopAudio()
        tts?.stop()
        tts?.shutdown()
    }
}
