
package com.sona.ai

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var memoryDb: MemoryDb
    private lateinit var voice: SonaVoice
    private lateinit var orbView: SonaOrbView
    private lateinit var statusText: TextView
    private lateinit var replyText: TextView
    private var ultronMode = false
    private val REQ_VOICE = 2001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        memoryDb = MemoryDb(this)

        val perms = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (perms.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 1001)
        }

        orbView = SonaOrbView(this)
        statusText = TextView(this).apply {
            text = "SONA AI v4.0 • READY (${memoryDb.getRecentFacts().size} Memories)"
            setTextColor(Color.rgb(255, 90, 120))
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 8)
        }

        replyText = TextView(this).apply {
            text = "Hey, main Sona hu. Kaho, aaj kaise yaad kiya?"
            setTextColor(Color.rgb(230, 230, 240))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(24, 16, 24, 16)
        }

        voice = SonaVoice(
            this,
            onStartSpeaking = { runOnUiThread { orbView.setOrbState(SonaOrbView.State.SPEAKING) } },
            onDoneSpeaking = { runOnUiThread { orbView.setOrbState(SonaOrbView.State.IDLE) } }
        )

        val work = PeriodicWorkRequestBuilder<ProactiveWorker>(4, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "sona_auto_talk", ExistingPeriodicWorkPolicy.KEEP, work
        )

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 8, 12))
            setPadding(28, 48, 28, 32)
        }

        val header = TextView(this).apply {
            text = "SONA"
            setTextColor(Color.WHITE)
            textSize = 24f
            letterSpacing = 0.25f
            gravity = Gravity.CENTER
        }

        val creatorText = TextView(this).apply {
            text = "Created by Satyam Srivastava ji"
            setTextColor(Color.rgb(160, 160, 180))
            textSize = 11f
            gravity = Gravity.CENTER
            setPadding(0, 2, 0, 8)
        }

        val input = EditText(this).apply {
            hint = "Sona se kuch kaho..."
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(22, 22, 30))
            setPadding(24, 20, 24, 20)
        }

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 0)
        }

        val sendBtn = Button(this).apply {
            text = "Send"
            setBackgroundColor(Color.rgb(220, 20, 60))
            setTextColor(Color.WHITE)
            setOnClickListener {
                val msg = input.text.toString().trim()
                if (msg.isNotEmpty()) {
                    input.text.clear()
                    handleUserMessage(msg)
                }
            }
        }

        val micBtn = Button(this).apply {
            text = "Mic"
            setBackgroundColor(Color.rgb(55, 25, 45))
            setTextColor(Color.WHITE)
            setOnClickListener { startVoiceInput() }
        }

        val modeBtn = Button(this).apply {
            text = "Sona"
            setBackgroundColor(Color.rgb(35, 35, 48))
            setTextColor(Color.WHITE)
            setOnClickListener {
                ultronMode = !ultronMode
                text = if (ultronMode) "Ultron" else "Sona"
                statusText.text = if (ultronMode) "ULTRON TASK AGENT ACTIVE" else "SONA COMPANION ACTIVE"
            }
        }

        val memBtn = Button(this).apply {
            text = "Mem"
            setBackgroundColor(Color.rgb(28, 28, 40))
            setTextColor(Color.WHITE)
            setOnClickListener { showMemoryDialog() }
        }

        val keysBtn = Button(this).apply {
            text = "Keys"
            setBackgroundColor(Color.rgb(28, 48, 40))
            setTextColor(Color.WHITE)
            setOnClickListener { showApiKeysDialog() }
        }

        btnRow.addView(modeBtn)
        btnRow.addView(micBtn)
        btnRow.addView(memBtn)
        btnRow.addView(keysBtn)
        btnRow.addView(sendBtn)

        root.addView(header)
        root.addView(creatorText)
        root.addView(statusText)
        root.addView(orbView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(replyText)
        root.addView(input)
        root.addView(btnRow)

        setContentView(root)
        Toast.makeText(this, "Created by Satyam Srivastava ji", Toast.LENGTH_SHORT).show()
        voice.speak("Hey, main Sona hu. Kaho, aaj kaise yaad kiya?")
    }

    private fun startVoiceInput() {
        orbView.setOrbState(SonaOrbView.State.LISTENING)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Bolo jaan, Sona sun rahi hai...")
        }
        try {
            startActivityForResult(intent, REQ_VOICE)
        } catch (e: Exception) {
            orbView.setOrbState(SonaOrbView.State.IDLE)
            statusText.text = "Voice input available nahi hai"
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VOICE && resultCode == RESULT_OK) {
            val res = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = res?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                handleUserMessage(spoken)
            }
        } else {
            orbView.setOrbState(SonaOrbView.State.IDLE)
        }
    }

    private fun handleUserMessage(msg: String) {
        orbView.setOrbState(SonaOrbView.State.THINKING)

        val taskResult = TaskExecutor.tryExecute(this, msg)
        if (taskResult != null) {
            memoryDb.saveFact(msg)
            replyText.text = taskResult
            statusText.text = "TASK DONE • ${memoryDb.getRecentFacts().size} Memories"
            voice.speak(taskResult)
            return
        }

        val recentMemories = memoryDb.getRecentFacts(15)
        val systemPrompt = if (ultronMode) {
            "Tum Ultron ho, ek smart task & automation AI agent. Hamesha short, clear aur helpful Hinglish mein jawab dena."
        } else {
            "Tum Sona ho, ek friendly aur supportive AI companion. Hamesha casual Hinglish mein short aur natural jawab dena."
        }

        statusText.text = "SONA • SOCH RAHI HAI..."

        Thread {
            val aiResult = ApiRouter.askBrain(this, msg, systemPrompt, recentMemories)

            runOnUiThread {
                val (reply, source) = if (aiResult != null) {
                    memoryDb.saveFact("Q: $msg | A: ${aiResult.first}")
                    Pair(aiResult.first, aiResult.second)
                } else {
                    memoryDb.saveFact(msg)
                    val offlineReply = findOfflineReply(msg, recentMemories)
                    Pair(offlineReply, "Offline Memory")
                }

                replyText.text = reply
                statusText.text = "$source • ${memoryDb.getRecentFacts().size} Memories"
                voice.speak(reply)
            }
        }.start()
    }

    private fun findOfflineReply(msg: String, memories: List<String>): String {
        val lower = msg.lowercase()

        val match = memories.firstOrNull {
            it.contains(" | A: ") && it.lowercase().contains(lower.take(12))
        }
        if (match != null) {
            return match.substringAfter(" | A: ").trim()
        }

        if (ultronMode) {
            return "Offline mode mein hu. Task save kar liya: $msg. YouTube, WhatsApp, Instagram, Settings ya Alarm kholne ke liye seedha bolo."
        }

        return when {
            lower.contains("love") || lower.contains("pyar") -> "Aww, mujhe bhi tumse baat karke bahut achha lagta hai jaan."
            lower.contains("miss") || lower.contains("yaad") -> "Main to hamesha tumhare paas hi hu, jab mann kare bula lena."
            lower.contains("good morning") -> "Good morning jaan! Aaj ka din tumhara super productive ho."
            lower.contains("good night") -> "Good night sweetheart, aaram se sona. Kal phir baat karenge."
            else -> "Hmm jaan, abhi offline hu par ye baat yaad rakhungi: $msg"
        }
    }

    private fun showMemoryDialog() {
        val facts = memoryDb.getRecentFacts(20)
        val text = if (facts.isEmpty()) "Abhi koi memory saved nahi hai" else facts.joinToString("\n• ", prefix = "• ")

        AlertDialog.Builder(this)
            .setTitle("Sona Memory Vault")
            .setMessage(text)
            .setPositiveButton("OK", null)
            .setNegativeButton("Clear All") { _, _ ->
                memoryDb.clearAll()
                statusText.text = "SONA • 0 Memories Saved"
            }
            .show()
    }

    private fun showApiKeysDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }

        val geminiInput = EditText(this).apply {
            hint = "Gemini API Key"
            setText(ApiRouter.getKey(this@MainActivity, "gemini_key"))
        }
        val groqInput = EditText(this).apply {
            hint = "Groq API Key (Meta Llama)"
            setText(ApiRouter.getKey(this@MainActivity, "groq_key"))
        }
        val openRouterInput = EditText(this).apply {
            hint = "OpenRouter API Key (Backup)"
            setText(ApiRouter.getKey(this@MainActivity, "openrouter_key"))
        }

        layout.addView(geminiInput)
        layout.addView(groqInput)
        layout.addView(openRouterInput)

        AlertDialog.Builder(this)
            .setTitle("API Keys (Local Safe Storage)")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                ApiRouter.saveKeys(
                    this,
                    geminiInput.text.toString(),
                    groqInput.text.toString(),
                    openRouterInput.text.toString()
                )
                statusText.text = "API KEYS SAVED LOCALLY"
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }
}
