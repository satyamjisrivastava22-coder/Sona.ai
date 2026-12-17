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
            text = "SONA AI v3.1 • READY (${memoryDb.getRecentFacts().size} Memories)"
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
            text = "Memory"
            setBackgroundColor(Color.rgb(28, 28, 40))
            setTextColor(Color.WHITE)
            setOnClickListener { showMemoryDialog() }
        }

        btnRow.addView(modeBtn)
        btnRow.addView(micBtn)
        btnRow.addView(memBtn)
        btnRow.addView(sendBtn)

        root.addView(header)
        root.addView(statusText)
        root.addView(orbView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(replyText)
        root.addView(input)
        root.addView(btnRow)

        setContentView(root)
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
        memoryDb.saveFact(msg)

        val taskResult = TaskExecutor.tryExecute(this, msg)
        val reply = if (taskResult != null) {
            taskResult
        } else if (ultronMode) {
            "Task save kar liya: $msg. YouTube, WhatsApp, Instagram, Settings ya Alarm kholne ke liye seedha bolo."
        } else {
            val lower = msg.lowercase()
            when {
                lower.contains("love") || lower.contains("pyar") -> "Aww, mujhe bhi tumse baat karke bahut achha lagta hai jaan."
                lower.contains("miss") || lower.contains("yaad") -> "Main to hamesha tumhare paas hi hu, jab mann kare bula lena."
                lower.contains("good morning") -> "Good morning jaan! Aaj ka din tumhara super productive ho."
                lower.contains("good night") -> "Good night sweetheart, aaram se sona. Kal phir baat karenge."
                else -> "Hmm jaan, suna maine! Ye baat yaad rakhungi: $msg"
            }
        }

        replyText.text = reply
        statusText.text = "SONA • ${memoryDb.getRecentFacts().size} Memories Saved"
        voice.speak(reply)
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

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }
}
