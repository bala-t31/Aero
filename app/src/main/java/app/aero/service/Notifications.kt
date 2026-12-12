package app.aero.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.aero.MainActivity
import app.aero.R
import app.aero.update.AppUpdate
import app.aero.update.UpdateActionReceiver

object Notifications {
    const val CHANNEL_RAIN = "aero_rain"
    const val CHANNEL_ALERTS = "aero_alerts"
    const val CHANNEL_SUMMARY = "aero_summary"
    const val CHANNEL_UPDATES = "aero_updates"
    private const val ID_RAIN = 100
    private const val ID_ALERT_BASE = 110
    private const val ID_SUMMARY = 150
    private const val ID_UPDATE = 200

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_RAIN, "Rain soon", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "A heads-up when rain is about to start where you are."
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Weather alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Heavy rain, storms, extreme heat and bad air. Made by Aero from the forecast — not official warnings."
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SUMMARY, "Morning summary", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Today's weather once a morning, if you turn it on."
                setShowBadge(false)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "App updates", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Pops up when a new version of Aero is ready."
            },
        )
    }

    fun rainSoon(context: Context, title: String, text: String) =
        post(context, ID_RAIN, simple(context, CHANNEL_RAIN, title, text, NotificationCompat.PRIORITY_HIGH))

    fun alert(context: Context, key: String, title: String, text: String) =
        post(context, ID_ALERT_BASE + (key.hashCode() and 0x1F), simple(context, CHANNEL_ALERTS, title, text, NotificationCompat.PRIORITY_HIGH))

    fun summary(context: Context, title: String, text: String) =
        post(context, ID_SUMMARY, simple(context, CHANNEL_SUMMARY, title, text, NotificationCompat.PRIORITY_DEFAULT))

    private fun simple(context: Context, channel: String, title: String, text: String, priority: Int): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_aero)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .setPriority(priority)
            .build()

    fun updateAvailable(context: Context, update: AppUpdate) {
        val download = PendingIntent.getBroadcast(
            context, 1,
            Intent(context, UpdateActionReceiver::class.java).setAction(UpdateActionReceiver.ACTION_DOWNLOAD),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_aero)
            .setContentTitle("Aero ${update.version} is here")
            .setContentText("Tap to update — it only takes a moment.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(releaseSummary(update)))
            .setContentIntent(download)
            .addAction(0, "Update now", download)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .build()
        post(context, ID_UPDATE, n)
    }

    fun updateReady(context: Context, update: AppUpdate, installIntent: Intent) {
        val install = PendingIntent.getActivity(
            context, 2, installIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_aero)
            .setContentTitle("Aero ${update.version} is ready")
            .setContentText("Tap to install.")
            .setContentIntent(install)
            .addAction(0, "Install", install)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        post(context, ID_UPDATE, n)
    }

    /** First few lines of the release notes, cleaned of markdown. */
    fun releaseSummary(update: AppUpdate): String {
        val lines = update.notes.lines()
            .map { it.trim().removePrefix("*").removePrefix("-").removePrefix("#").trim() }
            .filter { it.isNotEmpty() && !it.startsWith("http") && !it.contains("Full Changelog") && !it.startsWith("What's Changed") }
            .take(3)
        return if (lines.isEmpty()) "Tap to update — it only takes a moment." else lines.joinToString("\n")
    }

    @SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, notification: Notification) {
        if (!canPost(context)) return
        NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun canPost(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
