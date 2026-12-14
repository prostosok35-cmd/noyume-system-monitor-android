package com.noyume.systemmonitor.monitor

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlin.math.abs

/** How the phone is connected to power. */
enum class PlugType { NONE, AC, USB, WIRELESS, OTHER }

/**
 * One reading of the battery.
 *
 * - Level, temperature, voltage and the charging state come from ACTION_BATTERY_CHANGED.
 * - Level with decimals comes from charge_counter / charge_full when the phone shows them.
 * - Current is the magnitude in amperes. The sign of the driver is dropped on purpose:
 *   direction comes from [isCharging], because drivers disagree about the sign.
 * - Current driver values come in microamperes on most phones and in milliamperes on some.
 *   A value too small to be microamperes is treated as milliamperes.
 *   [com.noyume.systemmonitor.monitor.BatteryEngine] corrects the rest against charge_counter.
 */
data class BatteryStatus(
    val levelPercent: Int?,
    val temperatureCelsius: Float?,
    val voltageVolts: Float?,
    val currentAmperes: Float?,
    val powerWatts: Float?,
    val isCharging: Boolean,
    val levelFraction: Double? = null,
    val plugged: PlugType = PlugType.NONE,
    val chargeType: String? = null,
    val chargeCounterMicroAh: Long? = null,
    val chargeFullMicroAh: Long? = null,
    val chargeFullDesignMicroAh: Long? = null,
    val cycleCount: Int? = null,
    val technology: String? = null
)

object BatteryMonitor {

    fun read(context: Context): BatteryStatus {
        val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent: Intent? = context.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val wholeLevel = if (rawLevel >= 0 && scale > 0) {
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

        val plugged = when (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> PlugType.AC
            BatteryManager.BATTERY_PLUGGED_USB -> PlugType.USB
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> PlugType.WIRELESS
            0 -> PlugType.NONE
            else -> PlugType.OTHER
        }

        // Public API first. Sysfs is only a fallback for the values that
        // BatteryManager does not report on this phone.
        val dir = Sysfs.batteryDir()
        val full = Sysfs.microAmpHours(dir, "charge_full", "charge_full_now")
        val design = Sysfs.microAmpHours(dir, "charge_full_design", "charge_full_design_uah")
        val counter = readChargeCounter(batteryManager, dir, full)
        val cycles = Sysfs.firstLong(dir, "cycle_count", "cycle_counts")
            ?.takeIf { it in 0..10_000 }
            ?.toInt()
        val technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

        // Level with decimals: counter / full of the same battery node.
        val fraction = when {
            counter != null && full != null ->
                (counter.toDouble() / full * 100.0).coerceIn(0.0, 100.0)
            counter != null && design != null && counter <= design * 1.05 ->
                (counter.toDouble() / design * 100.0).coerceIn(0.0, 100.0)
            else -> wholeLevel?.toDouble()
        }

        val currentAmperes = readCurrentAmperes(batteryManager, dir)
        val powerWatts = if (voltage != null && currentAmperes != null) {
            voltage * currentAmperes
        } else {
            null
        }

        return BatteryStatus(
            levelPercent = wholeLevel ?: fraction?.toInt(),
            temperatureCelsius = temperature,
            voltageVolts = voltage,
            currentAmperes = currentAmperes,
            powerWatts = powerWatts,
            isCharging = isCharging,
            levelFraction = fraction,
            plugged = plugged,
            chargeType = readChargeType(dir, plugged),
            chargeCounterMicroAh = counter,
            chargeFullMicroAh = full,
            chargeFullDesignMicroAh = design,
            cycleCount = cycles,
            technology = technology
        )
    }

    /**
     * Charge left in microampere-hours.
     * BatteryManager reports it on most phones without any file access.
     * Some drivers answer in milliampere-hours instead, so the full charge
     * decides the unit: a counter 500 times smaller than the full charge is not
     * microampere-hours.
     */
    private fun readChargeCounter(
        batteryManager: BatteryManager?,
        dir: java.io.File?,
        fullMicroAh: Long?
    ): Long? {
        val raw = batteryManager
            ?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it > 0L }
            ?: Sysfs.firstLong(dir, "charge_counter")
            ?.takeIf { it > 0L }
            ?: return null

        val tooSmall = if (fullMicroAh != null) raw < fullMicroAh / 500 else raw < 20_000L
        return if (tooSmall) raw * 1000L else raw
    }

    /**
     * Current magnitude in amperes from BatteryManager, then from sysfs.
     * Values below 10 000 are read as milliamperes, values above as microamperes:
     * 10 000 µA (10 mA) and 10 000 mA (10 A) are both impossible for a phone.
     */
    private fun readCurrentAmperes(
        batteryManager: BatteryManager?,
        dir: java.io.File?
    ): Float? {
        val fromSystem = batteryManager
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE && it != 0 }
            ?.toLong()
        val raw = fromSystem ?: Sysfs.firstLong(dir, "current_now", "current_avg")
        if (raw == null || raw == 0L) return null

        val micro = if (abs(raw) > 10_000L) abs(raw) else abs(raw) * 1000L
        // More than 20 A on a phone means a broken value.
        if (micro > 20_000_000L) return null
        return (micro / 1_000_000.0).toFloat()
    }

    /**
     * "super", "fast", "normal", "slow", "trickle" or null.
     * Resolution between fast and normal comes from the current, see BatteryEngine.
     */
    private fun readChargeType(dir: java.io.File?, plugged: PlugType): String? {
        val raw = Sysfs.firstText(
            dir,
            "charge_type",
            "charging_type",
            "real_type",
            "chg_type",
            "constant_charge_current_max"
        )?.lowercase()
        if (raw != null) {
            return when {
                raw.contains("super") || raw.contains("ultra") -> "super"
                raw.contains("fast") || raw.contains("quick") || raw.contains("turbo") -> "fast"
                raw.contains("trickle") || raw.contains("maintenance") -> "trickle"
                raw.contains("slow") -> "slow"
                raw.contains("standard") || raw.contains("normal") || raw.contains("adaptive") ->
                    "normal"
                else -> null
            }
        }
        return when (plugged) {
            PlugType.WIRELESS -> "wireless"
            else -> null
        }
    }
}
