package com.noyume.systemmonitor.monitor

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

/**
 * Reads battery level, temperature, voltage, current and power.
 *
 * - Level, temperature and voltage come from the sticky ACTION_BATTERY_CHANGED broadcast.
 * - Current comes from BatteryManager.BATTERY_PROPERTY_CURRENT_NOW in microamperes.
 *   Some devices do not report it. Then current and power are null.
 * - The current sign follows the device driver: negative = discharging, positive = charging.
 *   Power is voltage * current, so it has the same sign.
 */
data class BatteryStatus(
    val levelPercent: Int?,
    val temperatureCelsius: Float?,
    val voltageVolts: Float?,
    val currentAmperes: Float?,
    val powerWatts: Float?,
    val isCharging: Boolean
)

object BatteryMonitor {

    fun read(context: Context): BatteryStatus {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent: Intent? = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        val level: Int?
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        level = if (rawLevel >= 0 && scale > 0) {
            (rawLevel * 100f / scale).toInt()
        } else {
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                ?.takeIf { it in 0..100 }
        }

        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
            ?.takeIf { it > 0 }
            ?.let { it / 1000f }

        val temperature = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?.takeIf { it != Int.MIN_VALUE }
            ?.let { it / 10f }

        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        // Current in microamperes, positive when charging.
        val currentMicroAmps = batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE }
        val currentAmperes = currentMicroAmps?.let { it / 1_000_000f }

        val powerWatts = if (voltage != null && currentAmperes != null) {
            voltage * currentAmperes
        } else {
            null
        }

        return BatteryStatus(
            levelPercent = level,
            temperatureCelsius = temperature,
            voltageVolts = voltage,
            currentAmperes = currentAmperes,
            powerWatts = powerWatts,
            isCharging = isCharging
        )
    }
}
