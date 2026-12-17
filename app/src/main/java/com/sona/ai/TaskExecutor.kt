package com.sona.ai

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.Settings

object TaskExecutor {
    fun tryExecute(context: Context, input: String): String? {
        val lower = input.lowercase()
        return when {
            lower.contains("youtube") && (lower.contains("open") || lower.contains("khol")) -> {
                launchApp(context, "com.google.android.youtube", "YouTube")
            }
            lower.contains("whatsapp") && (lower.contains("open") || lower.contains("khol")) -> {
                launchApp(context, "com.whatsapp", "WhatsApp")
            }
            lower.contains("instagram") && (lower.contains("open") || lower.contains("khol")) -> {
                launchApp(context, "com.instagram.android", "Instagram")
            }
            lower.contains("settings") && (lower.contains("open") || lower.contains("khol")) -> {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                "Settings khol diya hai."
            }
            lower.contains("alarm") -> {
                val intent = Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                "Alarm screen khol diya hai. Time bata dena!"
            }
            else -> null
        }
    }

    private fun launchApp(context: Context, pkg: String, name: String): String {
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
        return if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "$name khol diya jaan."
        } else {
            "$name phone mein install nahi mila."
        }
    }
}
