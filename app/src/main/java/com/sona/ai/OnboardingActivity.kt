package com.sona.ai

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class OnboardingActivity : AppCompatActivity() {

    private lateinit var rootContainer: LinearLayout
    private lateinit var voice: SonaVoice
    private var step = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("sona_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("onboarding_done", false)) {
            startMainAndService()
            return
        }

        voice = SonaVoice(this)

        rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 12, 24))
            setPadding(40, 60, 40, 48)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        setContentView(rootContainer)
        showStep(0)
    }

    private fun showStep(s: Int) {
        step = s
        rootContainer.removeAllViews()

        when (s) {
            0 -> showOrbIntro()
            1 -> showApiKeyStep()
            2 -> showPermissionsStep()
            3 -> showBackgroundStep()
        }
    }

    private fun showOrbIntro() {
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val skip = TextView(this).apply {
            text = "Chhodo"
            setTextColor(Color.rgb(160, 175, 200))
            textSize = 14f
            setOnClickListener { showStep(1) }
        }
        top.addView(skip)
        rootContainer.addView(top)

        val spacer = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        }
        rootContainer.addView(spacer)

        val orb = SonaOrbView(this)
        orb.setOnClickListener {
            voice.speak("Namaste Satyam! Main Sona hoon, tumhari apni AI. Tum jo kahoge, main yaad rakhungi.")
        }
        rootContainer.addView(orb, LinearLayout.LayoutParams(520, 520))

        val title = TextView(this).apply {
            text = "Sona"
            textSize = 36f
            setTextColor(Color.WHITE)
            letterSpacing = 0.25f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 8)
        }
        val sub = TextView(this).apply {
            text = "Tumhari AI. Tumhari awaaz.\nCreated by Satyam Srivastava ji"
            textSize = 14f
            setTextColor(Color.rgb(175, 190, 215))
            gravity = Gravity.CENTER
            setPadding(0, 4, 0, 48)
        }
        rootContainer.addView(title)
        rootContainer.addView(sub)

        val startBtn = makePrimaryButton("→  Chalo, shuru karte hain") {
            showStep(1)
        }
        rootContainer.addView(startBtn)

        rootContainer.postDelayed({
            voice.speak("Namaste! Main Sona hoon, tumhari AI dost. Mujhe start karne ke liye neeche button dabao.")
        }, 700)
    }

    private fun showApiKeyStep() {
        rootContainer.addView(TextView(this).apply {
            text = "Ab mujhe zinda karo"
            textSize = 24f
            setTextColor(Color.WHITE)
            paint.isFakeBoldText = true
            setPadding(0, 20, 0, 16)
        })

        rootContainer.addView(TextView(this).apply {
            text = "1. Neeche 'Free key lo' dabao (Google AI Studio).\n2. Create API key karke copy karo.\n3. Yahan paste karke save karo."
            textSize = 13.5f
            setTextColor(Color.rgb(185, 200, 220))
            setPadding(0, 0, 0, 32)
        })

        val getBtn = makeSecondaryButton("↗  Free key lo") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey")))
        }
        rootContainer.addView(getBtn)

        val keyInput = EditText(this).apply {
            hint = "Apni Gemini API key yahan daalo"
            setHintTextColor(Color.GRAY)
            setTextColor(Color.WHITE)
            background = cardBg(Color.rgb(22, 30, 48), 28f)
            setPadding(28, 28, 28, 28)
            setText(ApiRouter.getKey(this@OnboardingActivity, ApiRouter.KEY_GEMINI))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 24, 0, 16) }
        }
        rootContainer.addView(keyInput)

        val pasteBtn = makeSecondaryButton("📋  Paste karo") {
            val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cb.primaryClip?.getItemAt(0)?.text?.toString()
            if (!clip.isNullOrBlank()) {
                keyInput.setText(clip.trim())
            } else {
                Toast.makeText(this, "Clipboard khali hai", Toast.LENGTH_SHORT).show()
            }
        }
        rootContainer.addView(pasteBtn)

        val spacer = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        }
        rootContainer.addView(spacer)

        val saveBtn = makePrimaryButton("→  Save karke aage badho") {
            val key = keyInput.text.toString().trim()
            if (key.isNotEmpty()) {
                ApiRouter.saveKeys(
                    this,
                    key,
                    ApiRouter.getKey(this, ApiRouter.KEY_CLAUDE),
                    ApiRouter.getKey(this, ApiRouter.KEY_GROQ),
                    ApiRouter.getKey(this, ApiRouter.KEY_OPENROUTER),
                    ApiRouter.getKey(this, ApiRouter.KEY_ELEVENLABS)
                )
            }
            showStep(2)
        }
        rootContainer.addView(saveBtn)

        val skipBtn = TextView(this).apply {
            text = "Abhi skip karo"
            setTextColor(Color.rgb(150, 165, 190))
            textSize = 13f
            setPadding(0, 20, 0, 0)
            setOnClickListener { showStep(2) }
        }
        rootContainer.addView(skipBtn)
    }

    private fun showPermissionsStep() {
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            )
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        list.addView(TextView(this).apply {
            text = "Bas ye permissions de do"
            textSize = 23f
            setTextColor(Color.WHITE)
            paint.isFakeBoldText = true
            setPadding(0, 12, 0, 12)
        })
        list.addView(TextView(this).apply {
            text = "Taaki Sona tumhari awaaz sun sake aur notifications de sake."
            textSize = 13.5f
            setTextColor(Color.rgb(180, 195, 215))
            setPadding(0, 0, 0, 24)
        })

        fun addPermRow(title: String, desc: String) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = cardBg(Color.rgb(20, 28, 44), 28f)
                setPadding(28, 22, 28, 22)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 10, 0, 10) }
            }
            row.addView(TextView(this).apply {
                text = title
                setTextColor(Color.WHITE)
                textSize = 15f
                paint.isFakeBoldText = true
            })
            row.addView(TextView(this).apply {
                text = desc
                setTextColor(Color.rgb(160, 175, 195))
                textSize = 12.5f
            })
            list.addView(row)
        }

        addPermRow("🎤  Microphone", "Sona se baat karne ke liye zaroori hai.")
        addPermRow("🔔  Notifications", "Background alerts aur reminders ke liye.")
        addPermRow("📞  Phone / Apps", "Call, WhatsApp aur YouTube commands ke liye.")

        scroll.addView(list)
        rootContainer.addView(scroll)

        rootContainer.addView(makePrimaryButton("✓  Sab allow karo") {
            val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            ActivityCompat.requestPermissions(this, perms.toTypedArray(), 3001)
            showStep(3)
        })

        rootContainer.addView(TextView(this).apply {
            text = "→  Aage badho"
            setTextColor(Color.rgb(165, 185, 215))
            textSize = 14f
            setPadding(0, 22, 0, 0)
            setOnClickListener { showStep(3) }
        })
    }

    private fun showBackgroundStep() {
        rootContainer.addView(TextView(this).apply {
            text = "Aakhiri kadam"
            textSize = 24f
            setTextColor(Color.WHITE)
            paint.isFakeBoldText = true
            setPadding(0, 12, 0, 12)
        })
        rootContainer.addView(TextView(this).apply {
            text = "Inhe on karne se screen off hone par bhi Sona background mein active rahegi."
            textSize = 13.5f
            setTextColor(Color.rgb(180, 195, 215))
            setPadding(0, 0, 0, 28)
        })

        rootContainer.addView(makeSecondaryButton("🔋  Battery Optimisation band karo") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                    val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } else {
                    Toast.makeText(this, "Pehle se off hai!", Toast.LENGTH_SHORT).show()
                }
            }
        })

        rootContainer.addView(makeSecondaryButton("📱  Dusre apps ke upar dikhna") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } else {
                Toast.makeText(this, "Permission pehle se ON hai!", Toast.LENGTH_SHORT).show()
            }
        })

        val spacer = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(1, 0, 1f)
        }
        rootContainer.addView(spacer)

        rootContainer.addView(makePrimaryButton("✓  Ho gaya (Start Sona)") {
            getSharedPreferences("sona_prefs", Context.MODE_PRIVATE)
                .edit()
                .putBoolean("onboarding_done", true)
                .apply()
            startMainAndService()
        })
    }

    private fun startMainAndService() {
        val svcIntent = Intent(this, SonaBackgroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.startForegroundService(this, svcIntent)
        } else {
            startService(svcIntent)
        }
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun makePrimaryButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 15f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            background = cardBg(Color.rgb(215, 45, 75), 40f)
            setPadding(24, 30, 24, 30)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 14, 0, 0) }
            setOnClickListener { onClick() }
        }
    }

    private fun makeSecondaryButton(label: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.rgb(220, 230, 245))
            textSize = 14f
            gravity = Gravity.CENTER
            background = cardBg(Color.rgb(26, 36, 56), 34f)
            setPadding(24, 28, 24, 28)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 12, 0, 12) }
            setOnClickListener { onClick() }
        }
    }

    private fun cardBg(color: Int, radius: Float): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
        }
    }

    override fun onDestroy() {
        if (::voice.isInitialized) voice.shutdown()
        super.onDestroy()
    }
}
