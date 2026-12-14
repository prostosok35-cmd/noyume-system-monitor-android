package com.noyume.systemmonitor.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.Settings
import com.noyume.systemmonitor.AppVisible
import com.noyume.systemmonitor.AodActivity
import com.noyume.systemmonitor.ChargingActivity
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.PlugType
import com.noyume.systemmonitor.service.ScreenLauncher

/**
 * Reacts to a new charger.
 *
 * - "AOD on charge" is on: the AOD screen opens.
 * - Otherwise the charging animation opens, as on the phones that show one in
 *   the dark: the screen turns on for it, also over the lock screen.
 *
 * Android 10 and newer blocks a screen start from the background. While the app
 * is in front the screen opens at once. Otherwise a full screen notification
 * does it, see [ScreenLauncher].
 */
class PowerConnectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_POWER_CONNECTED) return

        val settings = SettingsStore.current(context)
        if (!settings.autoAodOnCharge && !settings.chargingAnimation) return
        // No permission checks here: with the app in the background the screen
        // opens through the full screen notification anyway, and without the
        // permission the notification still shows up, so the user can tap it.

        val aod = settings.autoAodOnCharge
        if (!aod && !settings.chargingWireless && pluggedType(context) == PlugType.WIRELESS) return

        // Both features are on: the bright animation runs first (5–15 seconds,
        // as chosen), then it hands over to the calm AOD. When the screen is
        // dark the AOD opens at once: the phone already sleeps.
        val screen = if (aod && settings.chargingAnimation && isScreenOn(context)) {
            ChargingActivity::class.java
        } else if (aod) {
            AodActivity::class.java
        } else {
            ChargingActivity::class.java
        }
        val id = if (aod && screen == AodActivity::class.java) {
            ScreenLauncher.ID_AOD
        } else {
            ScreenLauncher.ID_CHARGING
        }
        val title = context.getString(if (id == ScreenLauncher.ID_AOD) R.string.quick_aod else R.string.charging_title)

        if (AppVisible.isVisible) {
            start(context, screen)
        } else if (Settings.canDrawOverlays(context)) {
            // "Поверх других окон" lets the screen open at once, by itself:
            // light it up and start the activity, no notification and no tap.
            wakeScreen(context)
            start(context, screen)
        } else {
            ScreenLauncher.open(context, screen, id, title)
        }
    }

    private fun start(context: Context, screen: Class<*>) {
        try {
            context.startActivity(Intent(context, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            // The system can block a screen start. The user can open the app instead.
        }
    }

    /** Pulls the screen out of sleep at once. The lock lets it go by itself. */
    private fun wakeScreen(context: Context) {
        val power = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            ?: return
        @Suppress("DEPRECATION")
        val lock = power.newWakeLock(
            android.os.PowerManager.FULL_WAKE_LOCK or
                android.os.PowerManager.ACQUIRE_CAUSES_WAKEUP or
                android.os.PowerManager.ON_AFTER_RELEASE,
            "noyume:charge"
        )
        runCatching { lock.acquire(2_000L) }
    }

    private fun isScreenOn(context: Context): Boolean =
        (context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager)
            ?.isInteractive ?: true

    private fun pluggedType(context: Context): PlugType? {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return when (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> PlugType.AC
            BatteryManager.BATTERY_PLUGGED_USB -> PlugType.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> PlugType.WIRELESS
            0 -> PlugType.NONE
            else -> PlugType.OTHER
        }
    }
}
