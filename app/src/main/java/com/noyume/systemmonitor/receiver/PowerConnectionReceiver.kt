package com.noyume.systemmonitor.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.Settings
import com.noyume.systemmonitor.AppVisible
import com.noyume.systemmonitor.AodActivity
import com.noyume.systemmonitor.ChargingActivity
import com.noyume.systemmonitor.Diag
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
 * The POWER_CONNECTED broadcast is not sent to a manifest receiver while the
 * app is in the background (Android 8 and newer), so the same [handle] is also
 * called from the monitoring service poll, which sees the new charger by itself.
 *
 * Android 10 and newer blocks a screen start from the background. While the app
 * is in front the screen opens at once. Otherwise a full screen notification
 * does it, see [ScreenLauncher].
 */
class PowerConnectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_POWER_CONNECTED) return
        Diag.log("Зарядка: пришло событие системы")
        handle(context, pluggedType(context))
    }

    private fun pluggedType(context: Context): PlugType {
        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        return when (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> PlugType.AC
            BatteryManager.BATTERY_PLUGGED_USB -> PlugType.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> PlugType.WIRELESS
            0 -> PlugType.NONE
            else -> PlugType.OTHER
        }
    }

    companion object {

        /** One cable must not open the screen twice from the event and the poll. */
        private var lastOpenAt = 0L

        /** A new charger: open the charging screen when the settings ask for it. */
        fun handle(context: Context, plugged: PlugType) {
            if (plugged == PlugType.NONE) return
            val settings = SettingsStore.current(context)
            val overlay = Settings.canDrawOverlays(context)
            val fullScreen = ScreenLauncher.allowed(context)
            Diag.log(
                "Зарядка: анимация=${onOff(settings.chargingAnimation)}, " +
                    "AOD=${onOff(settings.autoAodOnCharge)}, " +
                    "поверх окон=${onOff(overlay)}, фуллэкран=${onOff(fullScreen)}"
            )
            if (!settings.autoAodOnCharge && !settings.chargingAnimation) return

            val aod = settings.autoAodOnCharge
            if (!aod && !settings.chargingWireless && plugged == PlugType.WIRELESS) return

            val now = SystemClock.elapsedRealtime()
            if (now - lastOpenAt < DEDUPE_MS) {
                Diag.log("Зарядка: повтор пропущен")
                return
            }
            lastOpenAt = now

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
            val title = context.getString(
                if (id == ScreenLauncher.ID_AOD) R.string.quick_aod else R.string.charging_title
            )

            // Light the screen first: with the phone in a pocket the user must see
            // the animation at once, and a dark start can be dropped by the system.
            wakeScreen(context)

            // The app in front, or "Поверх других окон": the screen opens at once,
            // no notification and no tap needed. Without the permission the full
            // screen notification is the only path Android allows, so it goes out
            // as well — the opened screen dismisses it itself.
            val visible = AppVisible.isVisible
            val opened = start(context, screen)
            Diag.log(
                "Зарядка: окно ${if (screen == ChargingActivity::class.java) "анимации" else "AOD"}, " +
                    "приложение впереди=${onOff(visible)}, прямой вызов=${onOff(opened)}"
            )
            if (!opened || (!visible && !overlay)) {
                ScreenLauncher.open(context, screen, id, title)
                Diag.log("Зарядка: отправлен полноэкранный вызов")
            }
        }

        private const val DEDUPE_MS = 3_000L

        private fun onOff(value: Boolean): String = if (value) "вкл" else "выкл"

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
    }
}
