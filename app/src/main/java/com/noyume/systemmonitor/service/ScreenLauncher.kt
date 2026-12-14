package com.noyume.systemmonitor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.noyume.systemmonitor.R

/**
 * Turns the screen on and opens one of our screens while the app is in the background.
 *
 * Android 10 and newer blocks a normal screen start from the background: the system
 * drops the call and nothing happens. A full screen notification is the way Android
 * allows for this case. It lights the screen and opens the activity over the lock
 * screen, the same way a call screen does.
 *
 * The notification is cancelled as soon as the activity opens.
 */
object ScreenLauncher {

    const val ID_AOD = 2101
    const val ID_CHARGING = 2102

    private const val CHANNEL = "noyume_screens"

    /**
     * False on Android 14 and newer until the user allows full screen notifications.
     * Without it the notification works as a usual one and opens nothing by itself.
     */
    fun allowed(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(NotificationManager::class.java) ?: return true
        return runCatching { manager.canUseFullScreenIntent() }.getOrDefault(true)
    }

    /** Lights the screen and opens [target] over the lock screen. */
    fun open(context: Context, target: Class<*>, id: Int, title: String) {
        ensureChannel(context)

        val intent = Intent(context, target)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_battery)
            .setContentTitle(title)
            .setContentText(context.getString(R.string.screen_open_hint))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setFullScreenIntent(pending, true)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setSilent(true)
            .setTimeoutAfter(15_000L)
            .build()

        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    /** The screen is open, so the notification is not needed. */
    fun dismiss(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    private fun ensureChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL,
            context.getString(R.string.screen_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        context.getSystemService(NotificationManager::class.java)
            ?.createNotificationChannel(channel)
    }
}
