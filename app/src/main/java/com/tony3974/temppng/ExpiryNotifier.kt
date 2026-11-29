package com.tony3974.temppng

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.io.File
import java.util.concurrent.TimeUnit

fun photoStore(context: Context) =
    // noBackupFilesDir: private to the app, and never copied to a cloud backup or a new phone.
    PhotoStore(File(context.noBackupFilesDir, "photos"))

/**
 * "Photos expire soon" notifications, set for the next warning due. Exact alarms need a
 * special permission, so two inexact ones are used: one that is punctual while the phone is
 * awake, and one that still arrives (possibly late) while it's asleep. Whichever comes first
 * sends the warning, and the other then finds nothing to do.
 */
object ExpiryNotifier {
    private const val CHANNEL = "expiry"
    private const val ACTION_WARN = "com.tony3974.temppng.WARN"
    private const val ACTION_WARN_ASLEEP = "com.tony3974.temppng.WARN_ASLEEP"
    private val WINDOW_MS = TimeUnit.MINUTES.toMillis(10)

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Sets or cancels the alarms to match the photos and settings as they are now. */
    fun schedule(context: Context) {
        val settings = SettingsStore(context).load()
        val alarms = context.getSystemService(AlarmManager::class.java)
        fun alarm(action: String) = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ExpiryReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val awake = alarm(ACTION_WARN)
        val asleep = alarm(ACTION_WARN_ASLEEP)
        // With notifications blocked an overdue warning could never be sent, and its alarm
        // would be set again and again.
        val next = if (settings.notifyExpiry && canNotify(context)) {
            nextWarning(
                photoStore(context).list().map { it.takenAt },
                settings.lifetime.millis,
                warnedUpTo(context, settings),
                System.currentTimeMillis(),
            )
        } else {
            null
        }
        if (next == null) {
            alarms.cancel(awake)
            alarms.cancel(asleep)
        } else {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, next, WINDOW_MS, awake)
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, asleep)
        }
    }

    fun onBroadcast(context: Context, action: String?) {
        if (action == ACTION_WARN || action == ACTION_WARN_ASLEEP) warn(context)
        // Alarms are forgotten when the phone restarts or the app is updated.
        schedule(context)
    }

    @Synchronized
    private fun warn(context: Context) {
        val settings = SettingsStore(context).load()
        if (!settings.notifyExpiry || !canNotify(context)) return
        val now = System.currentTimeMillis()
        val due = dueForWarning(
            photoStore(context).list().map { it.takenAt },
            settings.lifetime.millis,
            warnedUpTo(context, settings),
            now,
        )
        if (due.isEmpty()) return
        post(context, due.size, due.min() + settings.lifetime.millis - now)
        prefs(context).edit {
            putLong("upTo", due.max())
            putString("lifetime", settings.lifetime.name)
        }
    }

    private fun post(context: Context, count: Int, firstLeft: Long) {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.channel_expiry),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle(
                context.resources.getQuantityString(R.plurals.expiring_soon, count, count),
            )
            .setContentText(context.getString(R.string.expiring_detail, timeLeftLabel(firstLeft)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(1, notification)
        } catch (_: SecurityException) {
            // Permission was withdrawn a moment ago.
        }
    }

    /** Starts over when the lifetime changes, since every photo's expiry time moves. */
    private fun warnedUpTo(context: Context, settings: AppSettings): Long {
        val prefs = prefs(context)
        return if (prefs.getString("lifetime", null) == settings.lifetime.name) {
            prefs.getLong("upTo", 0)
        } else {
            0
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences("warnings", Context.MODE_PRIVATE)
}

class ExpiryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        ExpiryNotifier.onBroadcast(context, intent.action)
}
