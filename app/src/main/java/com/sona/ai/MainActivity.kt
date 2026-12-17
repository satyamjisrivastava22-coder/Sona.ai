package com.sona.ai

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var memoryDb: MemoryDb
    private lateinit var voice: SonaVoice
    private lateinit var orbView: SonaOrbView
    private lateinit var statusText: TextView
    private lateinit var replyText: TextView
    private lateinit var brainCardValue: TextView
    private lateinit var moodCardValue: TextView
    private var ultronMode = false
    private var activeAgent: AgentHub.Agent = AgentHub.allAgents.first()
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

        voice = SonaVoice(
            this,
            onStartSpeaking = { runOnUiThread { orbView.setOrbState(SonaOrbView.State.SPEAKING) } },
            onDoneSpeaking = { runOnUiThread { orbView.setOrbState(SonaOrbView.State.IDLE) } }
        )

        val work = PeriodicWorkRequestBuilder<ProactiveWorker>(4, TimeUnit.HOURS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "sona_auto_talk", ExistingPeriodicWorkPolicy.KEEP, work
        )

        drawerLayout = DrawerLayout(this)

        val mainScreen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(236, 241, 245))
            setPadding(32, 36, 32, 24)
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 4, 4, 20)
        }

        val menuBtn = TextView(this).apply {
            text = "☰"
            textSize = 24f
            setTextColor(Color.rgb(40, 50, 60))
            setPadding(8, 8, 24, 8)
            setOnClickListener { drawerLayout.openDrawer(Gravity.START) }
        }

        val titleText = TextView(this).apply {
            text = "Sona"
            textSize = 24f
            setTextColor(Color.rgb(28, 38, 48))
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val bellBtn = TextView(this).apply {
            text = "🔔"
            textSize = 18f
            setPadding(16, 8, 8, 8)
            setOnClickListener {
                Toast.makeText(
                    this@MainActivity,
                    "Sona ready hai! ${memoryDb.getRecentFacts().size} yaadein saved hain.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        topBar.addView(menuBtn)
        topBar.addView(titleText)
        topBar.addView(bellBtn)
        mainScreen.addView(topBar)

        val creatorBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg(Color.rgb(225, 236, 244), 36f)
            setPadding(28, 22, 28, 22)
        }

        creatorBanner.addView(TextView(this).apply {
            text = "Created by Satyam Srivastava ji"
            textSize = 13.5f
            setTextColor(Color.rgb(30, 45, 60))
            paint.isFakeBoldText = true
        })

        statusText = TextView(this).apply {
            text = "Agent: ${activeAgent.name} • ${memoryDb.getRecentFacts().size} Memories"
            textSize = 11f
            setTextColor(Color.rgb(95, 110, 125))
        }
        creatorBanner.addView(statusText)
        mainScreen.addView(creatorBanner)

        val greetingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 28, 4, 8)
        }

        val greetingLeft = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greet = when {
            hour < 12 -> "Good morning,"
            hour < 17 -> "Good afternoon,"
            else -> "Good evening,"
        }

        greetingLeft.addView(TextView(this).apply {
            text = greet
            textSize = 20f
            setTextColor(Color.rgb(60, 72, 84))
        })

        greetingLeft.addView(TextView(this).apply {
            text = "satyam"
            textSize = 28f
            setTextColor(Color.rgb(25, 35, 45))
            paint.isFakeBoldText = true
        })

        val modeBadge = TextView(this).apply {
            text = "⚡ Sona"
            textSize = 12.5f
            setTextColor(Color.rgb(40, 50, 60))
            background = cardBg(Color.WHITE, 28f)
            setPadding(24, 14, 24, 14)
            setOnClickListener {
                ultronMode = !ultronMode
                text = if (ultronMode) "⚡ Ultron" else "⚡ Sona"
                statusText.text = if (ultronMode) "Ultron Task Agent Active" else "Agent: ${activeAgent.name}"
                Toast.makeText(
                    this@MainActivity,
                    if (ultronMode) "Ultron Mode ON" else "Sona Mode ON",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        greetingRow.addView(greetingLeft)
        greetingRow.addView(modeBadge)
        mainScreen.addView(greetingRow)

        orbView = SonaOrbView(this)
        val orbContainer = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        orbContainer.addView(orbView, LinearLayout.LayoutParams(520, 520))

        replyText = TextView(this).apply {
            text = "Hey, main Sona hu. Kaho, aaj kaise yaad kiya?"
            textSize = 13.5f
            setTextColor(Color.rgb(55, 65, 78))
            gravity = Gravity.CENTER
            setPadding(16, 4, 16, 12)
            maxLines = 4
        }
        orbContainer.addView(replyText)
        mainScreen.addView(orbContainer)

        val pillsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 16)
        }

        fun makePill(label: String, prompt: String): TextView {
            return TextView(this).apply {
                text = label
                textSize = 13f
                setTextColor(Color.rgb(35, 45, 58))
                gravity = Gravity.CENTER
                background = cardBg(Color.WHITE, 40f)
                setPadding(16, 20, 16, 20)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(8, 0, 8, 0)
                }
                setOnClickListener { handleUserMessage(prompt) }
            }
        }

        pillsRow.addView(makePill("♪ Gaane", "Koi achha gaana suggest karo"))
        pillsRow.addView(makePill("📖 Padhai", "Aaj padhai ka short plan batao"))
        pillsRow.addView(makePill("✎ Journal", "Aaj ka din kaisa raha note karo"))
        mainScreen.addView(pillsRow)

        val cardsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 18)
        }

        fun makeInfoCard(title: String, valueView: TextView, sub: String): LinearLayout {
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = cardBg(Color.rgb(245, 248, 250), 34f)
                setPadding(22, 18, 22, 18)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(8, 0, 8, 0)
                }
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 11f
                    setTextColor(Color.rgb(110, 125, 140))
                })
                addView(valueView)
                addView(TextView(this@MainActivity).apply {
                    text = sub
                    textSize = 10.5f
                    setTextColor(Color.rgb(100, 115, 130))
                })
            }
        }

        brainCardValue = TextView(this).apply {
            text = "Auto"
            textSize = 18f
            setTextColor(Color.rgb(25, 35, 45))
            paint.isFakeBoldText = true
            setPadding(0, 4, 0, 2)
        }

        val dayNum = SimpleDateFormat("dd", Locale.getDefault()).format(Date())
        val dayStr = SimpleDateFormat("EEE, MMM", Locale.getDefault()).format(Date())
        val dateVal = TextView(this).apply {
            text = dayNum
            textSize = 18f
            setTextColor(Color.rgb(25, 35, 45))
            paint.isFakeBoldText = true
            setPadding(0, 4, 0, 2)
        }

        moodCardValue = TextView(this).apply {
            text = "Badiya"
            textSize = 17f
            setTextColor(Color.rgb(25, 35, 45))
            paint.isFakeBoldText = true
            setPadding(0, 4, 0, 2)
        }

        cardsRow.addView(makeInfoCard("• Brain", brainCardValue, "Online/Offline"))
        cardsRow.addView(makeInfoCard("□ Aaj", dateVal, dayStr))
        cardsRow.addView(makeInfoCard("♥ Mood", moodCardValue, "Sab badhiya"))
        mainScreen.addView(cardsRow)

        val inputBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = cardBg(Color.WHITE, 46f)
            setPadding(28, 8, 16, 8)
        }

        val input = EditText(this).apply {
            hint = "Sona se kuch bhi poochho..."
            setHintTextColor(Color.rgb(140, 150, 160))
            setTextColor(Color.rgb(25, 35, 45))
            background = null
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val sendBtn = TextView(this).apply {
            text = ">"
            textSize = 20f
            setTextColor(Color.rgb(30, 40, 50))
            paint.isFakeBoldText = true
            setPadding(24, 14, 24, 14)
            setOnClickListener {
                val msg = input.text.toString().trim()
                if (msg.isNotEmpty()) {
                    input.text.clear()
                    handleUserMessage(msg)
                }
            }
        }

        inputBar.addView(input)
        inputBar.addView(sendBtn)
        mainScreen.addView(inputBar)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(8, 20, 8, 4)
        }

        fun navItem(label: String, active: Boolean = false, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                textSize = 11.5f
                gravity = Gravity.CENTER
                setTextColor(if (active) Color.rgb(20, 70, 115) else Color.rgb(80, 95, 110))
                if (active) {
                    background = cardBg(Color.rgb(135, 205, 245), 32f)
                }
                setPadding(12, 16, 12, 16)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { onClick() }
            }
        }

        val micCenterBtn = TextView(this).apply {
            text = "🎤"
            textSize = 22f
            gravity = Gravity.CENTER
            background = cardBg(Color.rgb(120, 200, 240), 100f)
            layoutParams = LinearLayout.LayoutParams(120, 120).apply {
                setMargins(12, 0, 12, 0)
            }
            setOnClickListener { startVoiceInput() }
        }

        bottomBar.addView(navItem("Home", true) {})
        bottomBar.addView(navItem("Agents") { showAgentsDialog() })
        bottomBar.addView(micCenterBtn)
        bottomBar.addView(navItem("Yaadein") { showMemoryDialog() })
        bottomBar.addView(navItem("Menu") { drawerLayout.openDrawer(Gravity.START) })
        mainScreen.addView(bottomBar)

        val drawerScroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(240, 244, 248))
            layoutParams = DrawerLayout.LayoutParams(720, DrawerLayout.LayoutParams.MATCH_PARENT, Gravity.START)
        }
        val drawerMenu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 64, 36, 40)
        }

        drawerMenu.addView(TextView(this).apply {
            text = "Sona"
            textSize = 22f
            setTextColor(Color.rgb(25, 35, 45))
            paint.isFakeBoldText = true
        })
        drawerMenu.addView(TextView(this).apply {
            text = "Created by Satyam Srivastava ji"
            textSize = 12f
            setTextColor(Color.rgb(100, 115, 130))
            setPadding(0, 4, 0, 28)
        })

        fun addDrawerItem(label: String, action: () -> Unit) {
            val tv = TextView(this).apply {
                text = label
                textSize = 14.5f
                setTextColor(Color.rgb(35, 45, 55))
                background = cardBg(Color.WHITE, 28f)
                setPadding(28, 24, 28, 24)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 8, 0, 8) }
                setOnClickListener {
                    drawerLayout.closeDrawer(Gravity.START)
                    action()
                }
            }
            drawerMenu.addView(tv)
        }

        fun addSectionTitle(title: String) {
            drawerMenu.addView(TextView(this).apply {
                text = title
                textSize = 11f
                setTextColor(Color.rgb(120, 135, 150))
                setPadding(12, 24, 0, 8)
            })
        }

        addSectionTitle("HOME")
        addDrawerItem("🏠  Home") {}
        addDrawerItem("🤖  145+ AI Agents") { showAgentsDialog() }
        addDrawerItem("🔑  API Keys (Safe Storage)") { showApiKeysDialog() }
        addDrawerItem("🧠  Sona Memory Vault") { showMemoryDialog() }
        addDrawerItem("🔊  Voice: Sona / Ultron / Jarvis") { showVoiceDialog() }

        addSectionTitle("KAAM-KAAJ")
        addDrawerItem("🌐  Browser") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com")))
        }
        addDrawerItem("♿  Accessibility") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addDrawerItem("⚙  Settings") {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
        addDrawerItem("⚡  Switch Sona / Ultron") {
            ultronMode = !ultronMode
            modeBadge.text = if (ultronMode) "⚡ Ultron" else "⚡ Sona"
            statusText.text = if (ultronMode) "Ultron Task Agent Active" else "Agent: ${activeAgent.name}"
        }

        addSectionTitle("AUR")
        addDrawerItem("ℹ  About Sona") {
            AlertDialog.Builder(this)
                .setTitle("Sona AI")
                .setMessage("Created by Satyam Srivastava ji\n\nHybrid Online (Gemini/Claude/Groq/OpenRouter Auto) + Offline Memory + 145+ AI Agents.")
                .setPositiveButton("OK", null)
                .show()
        }

        drawerScroll.addView(drawerMenu)
        drawerLayout.addView(mainScreen)
        drawerLayout.addView(drawerScroll)

        setContentView(drawerLayout)
        Toast.makeText(this, "Created by Satyam Srivastava ji", Toast.LENGTH_SHORT).show()
        voice.speak("Hey, main Sona hu. Kaho, aaj kaise yaad kiya?")
    }

    private fun cardBg(color: Int, radius: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
        }
    }

    private fun startVoiceInput() {
        orbView.setOrbState(SonaOrbView.State.LISTENING)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Bolo, Sona sun rahi hai...")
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
            statusText.text = "Task Done • ${memoryDb.getRecentFacts().size} Memories"
            voice.speak(taskResult)
            return
        }

        val recentMemories = memoryDb.getRecentFacts(15)
        val systemPrompt = if (ultronMode) {
            "Tum Ultron ho, ek smart task & automation AI agent. Hamesha short, clear aur helpful Hinglish mein jawab dena."
        } else {
            activeAgent.prompt
        }

        statusText.text = "Sona soch rahi hai..."

        Thread {
            val aiResult = ApiRouter.askBrain(this, msg, systemPrompt, recentMemories)

            runOnUiThread {
                val (reply, source) = if (aiResult != null) {
                    if (aiResult.second != "API Error") {
                        memoryDb.saveFact("Q: $msg | A: ${aiResult.first}")
                    }
                    Pair(aiResult.first, aiResult.second)
                } else {
                    memoryDb.saveFact(msg)
                    val offlineReply = findOfflineReply(msg, recentMemories)
                    Pair(offlineReply, "Offline")
                }

                brainCardValue.text = when {
                    source.contains("Gemini") -> "Gemini"
                    source.contains("Groq") -> "Groq"
                    source.contains("Claude") -> "Claude"
                    source.contains("OpenRouter") -> "OpenRtr"
                    else -> source.take(8)
                }
                replyText.text = reply
                statusText.text = "$source • ${memoryDb.getRecentFacts().size} Memories"
                if (source != "API Error") {
                    voice.speak(reply)
                }
            }
        }.start()
    }

    private fun findOfflineReply(msg: String, memories: List<String>): String {
        val lower = msg.lowercase()
        val match = memories.firstOrNull {
            it.contains(" | A: ") && it.lowercase().contains(lower.take(12))
        }
        if (match != null) return match.substringAfter(" | A: ").trim()

        if (ultronMode) {
            return "Offline mode mein hu. Task save kar liya: $msg. YouTube, WhatsApp, Instagram, Settings ya Alarm kholne ke liye seedha bolo."
        }

        return when {
            lower.contains("love") || lower.contains("pyar") -> "Aww, mujhe bhi tumse baat karke bahut achha lagta hai."
            lower.contains("miss") || lower.contains("yaad") -> "Main to hamesha tumhare paas hi hu, jab mann kare bula lena."
            lower.contains("good morning") -> "Good morning! Aaj ka din tumhara super productive ho."
            lower.contains("good night") -> "Good night, aaram se sona. Kal phir baat karenge."
            else -> "Hmm, abhi offline hu par ye baat yaad rakhungi: $msg"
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
                statusText.text = "Sona AI • 0 Memories Saved"
            }
            .show()
    }

    private fun showAgentsDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 12)
        }

        val searchInput = EditText(this).apply {
            hint = "Agent dhundho (e.g. UPSC, Gym, Coding)..."
        }
        layout.addView(searchInput)

        val scroll = ScrollView(this)
        val listLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(listLayout)
        layout.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 900
        ))

        val dialog = AlertDialog.Builder(this)
            .setTitle("145+ AI Agents")
            .setView(layout)
            .setNegativeButton("Close", null)
            .create()

        fun renderList(query: String) {
            listLayout.removeAllViews()
            AgentHub.search(query).forEach { agent ->
                val item = TextView(this).apply {
                    text = "${agent.name}\n${agent.category}"
                    textSize = 13.5f
                    setPadding(20, 18, 20, 18)
                    setTextColor(
                        if (agent.id == activeAgent.id) Color.rgb(20, 100, 180)
                        else Color.rgb(35, 45, 55)
                    )
                    setOnClickListener {
                        activeAgent = agent
                        ultronMode = false
                        statusText.text = "Agent: ${agent.name}"
                        Toast.makeText(this@MainActivity, "${agent.name} active!", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    }
                }
                listLayout.addView(item)
            }
        }

        renderList("")
        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderList(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        dialog.show()
    }

    private fun showVoiceDialog() {
        val profiles = SonaVoice.VoiceProfile.values()
        val names = profiles.map { it.label }.toTypedArray()
        val currentIdx = profiles.indexOf(voice.currentProfile).coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("Voice Chuno (Free Unlimited)")
            .setSingleChoiceItems(names, currentIdx) { dialog, which ->
                val selected = profiles[which]
                voice.setVoiceProfile(selected)
                Toast.makeText(this, "${selected.label} activate ho gayi!", Toast.LENGTH_SHORT).show()
                voice.speak("Hey, main ${selected.label.substringBefore(" ")} hu. Ab main aise hi baat karungi.")
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showApiKeysDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }

        val geminiInput = EditText(this).apply {
            hint = "Gemini API Key (AQ. ya AIza.)"
            setText(ApiRouter.getKey(this@MainActivity, ApiRouter.KEY_GEMINI))
        }
        val claudeInput = EditText(this).apply {
            hint = "Claude API Key (Optional)"
            setText(ApiRouter.getKey(this@MainActivity, ApiRouter.KEY_CLAUDE))
        }
        val groqInput = EditText(this).apply {
            hint = "Groq API Key (Meta Llama - Free)"
            setText(ApiRouter.getKey(this@MainActivity, ApiRouter.KEY_GROQ))
        }
        val openRouterInput = EditText(this).apply {
            hint = "OpenRouter API Key (Backup)"
            setText(ApiRouter.getKey(this@MainActivity, ApiRouter.KEY_OPENROUTER))
        }
        val elevenInput = EditText(this).apply {
            hint = "ElevenLabs API Key (Ultra Realistic Voice)"
            setText(ApiRouter.getKey(this@MainActivity, ApiRouter.KEY_ELEVENLABS))
        }

        layout.addView(geminiInput)
        layout.addView(claudeInput)
        layout.addView(groqInput)
        layout.addView(openRouterInput)
        layout.addView(elevenInput)

        AlertDialog.Builder(this)
            .setTitle("API Keys (Ek ya Multiple Daalein)")
            .setView(layout)
            .setPositiveButton("Save") { _, _ ->
                ApiRouter.saveKeys(
                    this,
                    geminiInput.text.toString(),
                    claudeInput.text.toString(),
                    groqInput.text.toString(),
                    openRouterInput.text.toString(),
                    elevenInput.text.toString()
                )
                statusText.text = "API Keys Saved Locally"
                Toast.makeText(this, "Keys save ho gayi!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        voice.shutdown()
        super.onDestroy()
    }
}
