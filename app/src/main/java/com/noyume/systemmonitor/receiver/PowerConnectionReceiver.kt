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
 * - "Charging animation" is on: the bright animation opens, also with the
 *   phone screen off. That is what the user expects from a charger: the screen
 *   lights up and shows the growing number.
 * - Only "AOD on charge" is on: the calm AOD screen opens instead.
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

        // The animation goes first: it is the bright screen the user waits for
        // when the cable goes in, and it hands over to the AOD by itself when
        // "then open the AOD" is on. Without the animation the AOD opens.
        val screen = if (settings.chargingAnimation) {
            ChargingActivity::class.java
        } else {
            AodActivity::class.java
        }
        val id = if (aod && screen == AodActivity::class.java) {
            ScreenLauncher.ID_AOD
        } else {
            ScreenLauncher.ID_CHARGING
        }
        val title = context.getString(if (id == ScreenLauncher.ID_AOD) R.string.quick_aod else R.string.charging_title)

        // Light the screen first: with the phone in a pocket the user must see
        // the animation at once, and a dark start can be dropped by the system.
        wakeScreen(context)

        // The app in front, or "Поверх других окон": the screen opens at once,
        // no notification and no tap needed. Without the permission the full
        // screen notification is the only path Android allows, so it goes out
        // as well — the opened screen dismisses it itself.
        val opened = start(context, screen)
        if (!opened || (!AppVisible.isVisible && !Settings.canDrawOverlays(context))) {
            ScreenLauncher.open(context, screen, id, title)
        }
    }

    /** True when the start call went through. The system may still drop it. */
    private fun start(context: Context, screen: Class<*>): Boolean = runCatching {
        val intent = if (screen == AodActivity::class.java) {
            AodActivity.launchIntent(context)
        } else {
            Intent(context, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }.isSuccess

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
