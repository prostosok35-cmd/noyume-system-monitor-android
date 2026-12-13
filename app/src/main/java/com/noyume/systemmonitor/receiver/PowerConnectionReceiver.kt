package com.noyume.systemmonitor.receiver

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import com.noyume.systemmonitor.AodActivity
import com.noyume.systemmonitor.ChargingActivity
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.PlugType

/**
 * Reacts to a new charger.
 *
 * - "AOD on charge" is on: the AOD screen opens, as before.
 * - Otherwise the charging animation opens, but only when the screen is on and
 *   unlocked: a locked phone must not light up for a picture.
 *
 * Android 10 and newer allow a background screen start only when the app may
 * draw over other apps, so the overlay permission is checked first.
 */
class PowerConnectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_POWER_CONNECTED) return

        val settings = SettingsStore.current(context)
        if (!settings.autoAodOnCharge && !settings.chargingAnimation) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(context)) {
            return
        }

        if (settings.autoAodOnCharge) {
            start(context, AodActivity::class.java)
            return
        }

        if (!settings.chargingWireless && pluggedType(context) == PlugType.WIRELESS) return

        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (power?.isInteractive != true) return

        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (keyguard?.isKeyguardLocked == true) return

        start(context, ChargingActivity::class.java)
    }

    private fun start(context: Context, screen: Class<*>) {
        try {
            context.startActivity(Intent(context, screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            // The system can block a screen start. The user can open the app instead.
        }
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
