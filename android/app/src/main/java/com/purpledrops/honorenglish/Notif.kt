package com.purpledrops.honorenglish

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object Notif {
    const val CH = "quiet"
    const val ID = 7

    fun createChannel(c: Context) {
        val ch = NotificationChannel(CH, "Running quietly", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Keeps Englishify running. Silent. You can hide it and Englishify keeps working."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun build(c: Context, line: String): Notification {
        val pi = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Englishify is on")
            .setContentText(line)
            .setContentIntent(pi)
            .setOngoing(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .apply {
                // Android 12+ can defer the quiet foreground notice. Android 11 has no such API.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED)
                }
            }
            .build()
    }

    fun update(c: Context, line: String) {
        try { c.getSystemService(NotificationManager::class.java).notify(ID, build(c, line)) } catch (_: Exception) {}
    }
}
