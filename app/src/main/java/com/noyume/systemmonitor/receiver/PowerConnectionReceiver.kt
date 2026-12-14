package com.noyume.systemmonitor.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(context)) {
            return
        }

        val aod = settings.autoAodOnCharge
        if (!aod && !settings.chargingWireless && pluggedType(context) == PlugType.WIRELESS) return

        val screen = if (aod) AodActivity::class.java else ChargingActivity::class.java
        val id = if (aod) ScreenLauncher.ID_AOD else ScreenLauncher.ID_CHARGING
        val title = context.getString(if (aod) R.string.quick_aod else R.string.charging_title)

        if (AppVisible.isVisible) {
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
