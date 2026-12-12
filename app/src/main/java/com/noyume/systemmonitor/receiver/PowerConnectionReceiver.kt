package com.noyume.systemmonitor.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.noyume.systemmonitor.AodActivity
import com.noyume.systemmonitor.data.SettingsStore

/**
 * Opens the AOD screen when the charger is connected.
 * Only when the user turned this on and allowed windows over other apps:
 * Android 10 and newer allow a background screen start only in that case.
 */
class PowerConnectionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_POWER_CONNECTED) return
        if (!SettingsStore.autoAodOnCharge(context)) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !Settings.canDrawOverlays(context)) {
            return
        }

        try {
            context.startActivity(
                Intent(context, AodActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
            // The system can block a screen start. The user can open AOD from the app.
        }
    }
}
