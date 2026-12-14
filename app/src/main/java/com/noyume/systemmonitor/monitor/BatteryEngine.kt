package com.noyume.systemmonitor.monitor

import android.content.Context
import com.noyume.systemmonitor.data.ChargeSession
import com.noyume.systemmonitor.data.ChargeStore
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Words for the charging speed, from a computer USB port to a 160 W charger. */
enum class SpeedClass { SLOW, NORMAL, FAST, VERY_FAST, SUPER_FAST, ULTRA_FAST }

/** Everything the battery screens show, calculated from the raw readings. */
data class BatteryInsights(
    val level: Double? = null,
    val currentMilliAmps: Int? = null,
    val averageMilliAmps: Int? = null,
    val peakMilliAmps: Int? = null,
    val speed: SpeedClass? = null,
    val chargeType: String? = null,
    val ratePercentPerHour: Double? = null,
    val timeToFullMinutes: Long? = null,
    val timeToEmptyMinutes: Long? = null,
    val healthPercent: Int? = null,
    val designCapacityMah: Int? = null,
    val fullCapacityMah: Int? = null,
    val cycleCount: Int? = null,
    val cyclesEstimated: Boolean = false,
    val sessionActive: Boolean = false,
    val sessionMinutes: Long? = null,
    val sessionAddedMah: Int? = null,
    val minCurrentMilliAmps: Int? = null,
    val maxCurrentMilliAmps: Int? = null,
    val minTemperature: Float? = null,
    val maxTemperature: Float? = null,
    val powerWatts: Double? = null,
    val minPowerWatts: Double? = null,
    val maxPowerWatts: Double? = null,
    val minLevel: Double? = null,
    val maxLevel: Double? = null,
    val minVoltage: Float? = null,
    val maxVoltage: Float? = null,
    val technology: String? = null
)

/**
 * Turns raw readings into the values the battery screens need:
 * corrected current, charging speed in words, time to full or empty, health,
 * cycles, per-session minimum and maximum, and the charge sessions themselves.
 *
 * Current correction: drivers return microamperes or milliamperes and apps then show
 * a value 1000 times too big. Here the current is checked against the charge counter
 * and the matching factor is saved for this phone.
 */
object BatteryEngine {

    private const val WINDOW_MS = 15 * 60_000L
    private const val MIN_RATE_SPAN_MS = 3 * 60_000L
    private const val CALIBRATION_MIN_MS = 60_000L
    private const val MAX_ETA_MINUTES = 7L * 24 * 60

    private data class Sample(val at: Long, val level: Double)

    private val samples = ArrayDeque<Sample>()

    private var loaded = false
    private var scale = 1.0
    private var bestMilliAmps = 0

    private var lastCounterMicroAh: Long? = null
    private var lastCounterAt = 0L

    private var sessionActive = false
    private var sessionStartAt = 0L
    private var sessionStartLevel = 0.0
    private var sessionStartCounterMicroAh: Long? = null
    private var sessionPlugged = PlugType.NONE
    private var sessionType: String? = null
    private var sessionCurrentSum = 0.0
    private var sessionCurrentCount = 0
    private var sessionMinCurrent: Int? = null
    private var sessionMaxCurrent: Int? = null
    private var sessionMinTemperature: Float? = null
    private var sessionMaxTemperature: Float? = null
    private var sessionMinPower: Double? = null
    private var sessionMaxPower: Double? = null
    private var sessionMinLevel: Double? = null
    private var sessionMaxLevel: Double? = null
    private var sessionMinVoltage: Float? = null
    private var sessionMaxVoltage: Float? = null

    /** Call once per monitoring tick. Returns the values for the screens. */
    @Synchronized
    fun observe(context: Context, status: BatteryStatus, now: Long = System.currentTimeMillis()): BatteryInsights {
        if (!loaded) {
            loaded = true
            scale = ChargeStore.currentScale(context)
            bestMilliAmps = ChargeStore.bestChargingMilliAmps(context)
        }

        calibrate(context, status, now)

        val currentMa = status.currentAmperes
            ?.let { (it * 1000.0 * scale).roundToInt() }
            ?.takeIf { it in 1..20_000 }

        val level = coulombLevel(context, status, currentMa, now)
            ?: status.levelFraction
            ?: status.levelPercent?.toDouble()

        if (level != null) {
            samples.addLast(Sample(now, level))
            while (samples.isNotEmpty() && now - samples.first().at > WINDOW_MS) {
                samples.removeFirst()
            }
        }

        val rate = ratePercentPerHour(now)
        val designMah = status.chargeFullDesignMicroAh
            ?.let { (it / 1000.0).roundToInt() }
            ?.takeIf { it > 0 }
        val fullMah = status.chargeFullMicroAh
            ?.let { (it / 1000.0).roundToInt() }
            ?.takeIf { it > 0 }
            ?: ChargeStore.estimatedFullMah(context).takeIf { it > 0 }

        // Power from the corrected current: the driver current alone has the wrong unit.
        val power = currentMa?.let { milliamps ->
            status.voltageVolts?.let { volts -> volts * milliamps / 1000.0 }
        } ?: status.powerWatts?.toDouble()

        trackSession(context, status, now, level, currentMa, power, fullMah)

        val average = if (sessionCurrentCount > 0) {
            (sessionCurrentSum / sessionCurrentCount).roundToInt()
        } else {
            currentMa
        }

        val speed = if (status.isCharging) {
            speedClass(currentMa ?: average ?: 0, bestMilliAmps)
        } else {
            null
        }

        val health = healthPercent(fullMah, designMah)
        val cycles = status.cycleCount

        return BatteryInsights(
            level = level,
            currentMilliAmps = currentMa,
            averageMilliAmps = average,
            peakMilliAmps = sessionMaxCurrent ?: currentMa,
            speed = speed,
            chargeType = status.chargeType,
            ratePercentPerHour = rate,
            timeToFullMinutes = timeToFull(status, average, rate, level),
            timeToEmptyMinutes = timeToEmpty(status, average, rate, level),
            healthPercent = health,
            designCapacityMah = designMah,
            fullCapacityMah = fullMah,
            cycleCount = cycles
                ?: designMah?.let { estimatedCycles(context, it) }?.takeIf { it > 0 },
            cyclesEstimated = cycles == null,
            sessionActive = sessionActive,
            sessionMinutes = if (sessionActive) (now - sessionStartAt) / 60_000L else null,
            sessionAddedMah = sessionAddedMah(context, status, level, fullMah),
            minCurrentMilliAmps = sessionMinCurrent,
            maxCurrentMilliAmps = sessionMaxCurrent,
            minTemperature = sessionMinTemperature,
            maxTemperature = sessionMaxTemperature,
            powerWatts = power,
            minPowerWatts = sessionMinPower,
            maxPowerWatts = sessionMaxPower,
            minLevel = sessionMinLevel,
            maxLevel = sessionMaxLevel,
            minVoltage = sessionMinVoltage,
            maxVoltage = sessionMaxVoltage,
            technology = status.technology
        )
    }

    /**
     * Compares the reported current with the charge counter (µAh over time).
     * If they differ about 1000 times, the driver uses the other unit.
     */
    private fun calibrate(context: Context, status: BatteryStatus, now: Long) {
        val counter = status.chargeCounterMicroAh ?: return
        val previous = lastCounterMicroAh
        val previousAt = lastCounterAt
        lastCounterMicroAh = counter
        lastCounterAt = now

        if (previous == null || now - previousAt < CALIBRATION_MIN_MS) return
        val reported = status.currentAmperes?.times(1000.0) ?: return
        if (reported < 20 || !status.isCharging) return

        val seconds = (now - previousAt) / 1000.0
        val measured = abs(counter - previous) / 1000.0 * 3600.0 / seconds
        if (measured < 20.0) return

        // The factor that brings the reported value to the measured one.
        val wanted = measured / reported
        val candidate = listOf(0.001, 1.0, 1000.0).minByOrNull { abs(ln(it) - ln(wanted)) } ?: return
        if (abs(ln(candidate) - ln(wanted)) > ln(2.0)) return

        if (candidate != scale) {
            // Smooth, so one bad sample does not flip the unit.
            val next = if (abs(candidate - scale) / scale > 5.0) candidate else scale * 0.7 + candidate * 0.3
            scale = next
            ChargeStore.setCurrentScale(context, next.coerceAtLeast(0.000_001))
        }
    }

    private fun ratePercentPerHour(now: Long): Double? {
        val oldest = samples.firstOrNull() ?: return null
        val span = now - oldest.at
        if (span < MIN_RATE_SPAN_MS || samples.size < 3) return null
        val last = samples.last()
        val perHour = (last.level - oldest.level) / (span / 3_600_000.0)
        return if (abs(perHour) < 0.05) null else perHour
    }

    /**
     * Level with tenths from the measured current, for phones that hide
     * charge_counter. The whole percent comes from the system, and the part
     * after the point is how much charge flowed since that percent was new.
     * The counter resets at every whole percent, so the tenths stay honest.
     * A phone that reports the counter natively never comes here.
     */
    private fun coulombLevel(
        context: Context,
        status: BatteryStatus,
        currentMa: Int?,
        now: Long
    ): Double? {
        val whole = status.levelPercent?.toDouble() ?: return null
        // The phone reports the fraction itself: trust it, do not invent one.
        if (status.chargeCounterMicroAh != null) return null

        val previous = coulombBase
        val drift = if (previous == null || currentMa == null) {
            0.0
        } else {
            val seconds = (now - previous.at).coerceAtLeast(0L) / 1000.0
            val milliamps = currentMa.toDouble().coerceAtMost(20_000.0)
            val capacity = (ChargeStore.estimatedFullMah(context).takeIf { it > 0 } ?: 5000).toDouble()
            val movedPercent = milliamps * seconds / 3_600_000.0 / capacity * 100.0
            val direction = if (status.isCharging) 1.0 else -1.0
            val carried = previous.drift + movedPercent * direction
            // A new whole percent or a plug event resets the count.
            if (whole != previous.whole || status.plugged != previous.plugged) 0.0
            else carried.coerceIn(0.0, 0.95)
        }
        coulombBase = CoulombBase(whole, drift, now, status.plugged)
        return whole + drift
    }

    private data class CoulombBase(
        val whole: Double,
        val drift: Double,
        val at: Long,
        val plugged: PlugType
    )

    private var coulombBase: CoulombBase? = null

    /**
     * Speed in words. Two scales meet here:
     * - absolute milliamps, from a 500 mA computer port to an 8 A phone on a 160 W charger;
     * - the ratio to the best current this phone ever reached, so a small phone is not
     *   always called slow.
     * The result is the higher of the two, so the words react at once to plug and unplug.
     */
    private fun speedClass(currentMa: Int, bestMa: Int): SpeedClass? {
        if (currentMa <= 0) return null
        val top = max(bestMa, currentMa).coerceAtLeast(800)
        val ratio = currentMa.toDouble() / top
        val byRatio = when {
            ratio >= 0.85 -> SpeedClass.ULTRA_FAST
            ratio >= 0.68 -> SpeedClass.SUPER_FAST
            ratio >= 0.55 -> SpeedClass.VERY_FAST
            ratio >= 0.40 -> SpeedClass.FAST
            ratio >= 0.22 -> SpeedClass.NORMAL
            else -> SpeedClass.SLOW
        }
        val byAbsolute = when {
            currentMa >= 5000 -> SpeedClass.ULTRA_FAST
            currentMa >= 3000 -> SpeedClass.SUPER_FAST
            currentMa >= 2000 -> SpeedClass.VERY_FAST
            currentMa >= 1200 -> SpeedClass.FAST
            currentMa >= 600 -> SpeedClass.NORMAL
            else -> SpeedClass.SLOW
        }
        return if (byAbsolute.ordinal > byRatio.ordinal) byAbsolute else byRatio
    }

    private fun timeToFull(
        status: BatteryStatus,
        averageMa: Int?,
        rate: Double?,
        level: Double?
    ): Long? {
        if (!status.isCharging) return null
        val counter = status.chargeCounterMicroAh
        val full = status.chargeFullMicroAh
        if (counter != null && full != null && full > counter && averageMa != null && averageMa > 50) {
            val remainingMah = (full - counter) / 1000.0
            return (remainingMah * 60.0 / averageMa).roundToLongOrNull()
        }
        if (rate != null && rate > 0.1 && level != null) {
            return ((100.0 - level) / rate * 60.0).roundToLongOrNull()
        }
        return null
    }

    private fun timeToEmpty(
        status: BatteryStatus,
        averageMa: Int?,
        rate: Double?,
        level: Double?
    ): Long? {
        if (status.isCharging) return null
        val counter = status.chargeCounterMicroAh
        if (counter != null && averageMa != null && averageMa > 50) {
            return (counter / 1000.0 * 60.0 / averageMa).roundToLongOrNull()
        }
        if (rate != null && rate < -0.1 && level != null) {
            return (level / -rate * 60.0).roundToLongOrNull()
        }
        return null
    }

    private fun healthPercent(fullMah: Int?, designMah: Int?): Int? {
        if (fullMah == null || designMah == null || designMah <= 0) return null
        return (fullMah * 100.0 / designMah).roundToInt().coerceIn(1, 130)
    }

    private fun estimatedCycles(context: Context, designMah: Int): Int =
        (ChargeStore.throughputMah(context) / designMah).toInt()

    private fun sessionAddedMah(
        context: Context,
        status: BatteryStatus,
        level: Double?,
        fullMah: Int?
    ): Int? {
        if (!sessionActive) return null
        val startCounter = sessionStartCounterMicroAh
        val counter = status.chargeCounterMicroAh
        if (startCounter != null && counter != null && counter > startCounter) {
            return ((counter - startCounter) / 1000).toInt()
        }
        if (level != null && sessionStartLevel > 0) {
            val capacity = fullMah ?: ChargeStore.estimatedFullMah(context).takeIf { it > 0 }
            if (capacity != null) {
                return ((level - sessionStartLevel) / 100.0 * capacity).roundToInt()
            }
        }
        return null
    }

    /** Starts a session when the charger appears, keeps its numbers, saves it on unplug. */
    private fun trackSession(
        context: Context,
        status: BatteryStatus,
        now: Long,
        level: Double?,
        currentMa: Int?,
        powerWatts: Double?,
        fullMah: Int?
    ) {
        val charging = status.plugged != PlugType.NONE && status.isCharging

        if (!sessionActive && charging) {
            sessionActive = true
            sessionStartAt = now
            sessionStartLevel = level ?: status.levelPercent?.toDouble() ?: 0.0
            sessionStartCounterMicroAh = status.chargeCounterMicroAh
            sessionPlugged = status.plugged
            sessionType = status.chargeType
            sessionCurrentSum = 0.0
            sessionCurrentCount = 0
            sessionMinCurrent = null
            sessionMaxCurrent = null
            sessionMinTemperature = null
            sessionMaxTemperature = null
            sessionMinPower = null
            sessionMaxPower = null
            sessionMinLevel = level
            sessionMaxLevel = level
            sessionMinVoltage = status.voltageVolts
            sessionMaxVoltage = status.voltageVolts
        }

        if (sessionActive && charging) {
            if (currentMa != null) {
                sessionCurrentSum += currentMa
                sessionCurrentCount++
                sessionMinCurrent = sessionMinCurrent?.let { min(it, currentMa) } ?: currentMa
                sessionMaxCurrent = sessionMaxCurrent?.let { max(it, currentMa) } ?: currentMa
                if (currentMa > bestMilliAmps) {
                    bestMilliAmps = currentMa
                    ChargeStore.setBestChargingMilliAmps(context, bestMilliAmps)
                }
            }
            status.temperatureCelsius?.let {
                sessionMinTemperature = sessionMinTemperature?.let { old -> min(old, it) } ?: it
                sessionMaxTemperature = sessionMaxTemperature?.let { old -> max(old, it) } ?: it
            }
            powerWatts?.let { value ->
                sessionMinPower = sessionMinPower?.let { old -> min(old, value) } ?: value
                sessionMaxPower = sessionMaxPower?.let { old -> max(old, value) } ?: value
            }
            level?.let {
                sessionMinLevel = sessionMinLevel?.let { old -> min(old, it) } ?: it
                sessionMaxLevel = sessionMaxLevel?.let { old -> max(old, it) } ?: it
            }
            status.voltageVolts?.let {
                sessionMinVoltage = sessionMinVoltage?.let { old -> min(old, it) } ?: it
                sessionMaxVoltage = sessionMaxVoltage?.let { old -> max(old, it) } ?: it
            }
        }

        if (sessionActive && (status.plugged == PlugType.NONE || !status.isCharging)) {
            finishSession(context, status, now, level, fullMah)
        }
    }

    private fun finishSession(
        context: Context,
        status: BatteryStatus,
        now: Long,
        level: Double?,
        fullMah: Int?
    ) {
        val endLevel = level ?: status.levelPercent?.toDouble() ?: sessionStartLevel
        val minutes = (now - sessionStartAt) / 60_000L
        val average = if (sessionCurrentCount > 0) {
            (sessionCurrentSum / sessionCurrentCount).roundToInt()
        } else {
            0
        }
        val startCounter = sessionStartCounterMicroAh
        val endCounter = status.chargeCounterMicroAh

        val addedMah = when {
            startCounter != null && endCounter != null ->
                ((endCounter - startCounter) / 1000).toInt()
            fullMah != null -> ((endLevel - sessionStartLevel) / 100.0 * fullMah).roundToInt()
            else -> 0
        }

        // A short or empty session teaches nothing about the battery.
        if (minutes >= 3 && addedMah > 0 && average > 0) {
            ChargeStore.addSession(
                context,
                ChargeSession(
                    startedAt = sessionStartAt,
                    endedAt = now,
                    startLevel = sessionStartLevel,
                    endLevel = endLevel,
                    averageMilliAmps = average,
                    peakMilliAmps = sessionMaxCurrent ?: average,
                    addedMah = addedMah,
                    plugged = sessionPlugged.name,
                    chargeType = sessionType
                )
            )
            ChargeStore.addThroughput(context, addedMah)

            // Measured capacity: the charge moved over the level gain.
            val gain = endLevel - sessionStartLevel
            if (gain >= 10.0) {
                val measured = (addedMah / (gain / 100.0)).roundToInt()
                if (measured in 500..20_000) {
                    val previous = ChargeStore.estimatedFullMah(context)
                    val smoothed = if (previous > 0) {
                        (previous * 0.6 + measured * 0.4).roundToInt()
                    } else {
                        measured
                    }
                    ChargeStore.setEstimatedFullMah(context, smoothed)
                }
            }
        }

        sessionActive = false
        sessionStartCounterMicroAh = null
        sessionCurrentSum = 0.0
        sessionCurrentCount = 0
    }

    /** Drops the running session when monitoring stops. */
    @Synchronized
    fun stopSession() {
        sessionActive = false
        sessionStartCounterMicroAh = null
        sessionCurrentSum = 0.0
        sessionCurrentCount = 0
        samples.clear()
        coulombBase = null
    }

    private fun Double.roundToLongOrNull(): Long? {
        val value = this.roundToInt()
        return if (value in 0..MAX_ETA_MINUTES.toInt()) value.toLong() else null
    }
}
