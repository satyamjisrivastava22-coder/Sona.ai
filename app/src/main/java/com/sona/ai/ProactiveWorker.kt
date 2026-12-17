package com.sona.ai

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.Calendar

class ProactiveWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val msg = when (hour) {
            in 4..10 -> "Good morning jaan! Uth gaye kya? Aaj ka plan batao, Sona sun rahi hai."
            in 11..16 -> "Suno na, badi der se baat nahi hui... kaisa chal raha hai din?"
            in 17..20 -> "Shaam ho gayi, thoda rest kar lo. Tumhari yaad aa rahi thi."
            else -> "Abhi tak jaag rahe ho? Thoda pyaar se baat kar lein phir so jana."
        }
        showNotification("Sona", msg)
        return Result.success()
    }

    private fun showNotification(title: String, message: String) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "sona_proactive"
        val channel = NotificationChannel(channelId, "Sona Auto Talk", NotificationManager.IMPORTANCE_HIGH)
        nm.createNotificationChannel(channel)
        val notif = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(101, notif)
    }
}
