package com.noyume.systemmonitor.monitor

import android.app.ActivityManager
import android.content.Context
import java.io.File

/**
 * One CPU and memory reading.
 * Every field can be null: some devices and some Android versions hide these files.
 */
data class CpuStatus(
    /** Total CPU load in percent, measured between two reads. */
    val loadPercent: Float?,
    /** Current frequency of each core in MHz. */
    val coreFrequenciesMhz: List<Int>,
    /** CPU or SoC temperature in Celsius. */
    val temperatureCelsius: Float?,
    val ramUsedMb: Long?,
    val ramTotalMb: Long?,
    val ramPercent: Float?
) {
    val averageFrequencyMhz: Int?
        get() = coreFrequenciesMhz.takeIf { it.isNotEmpty() }?.average()?.toInt()

    val maxFrequencyMhz: Int?
        get() = coreFrequenciesMhz.maxOrNull()
}

/**
 * Reads CPU load from /proc/stat, core frequencies from cpufreq sysfs files,
 * temperature from the thermal zones, and memory from ActivityManager.
 *
 * The load needs two reads, so the first call returns null load.
 */
object CpuMonitor {

    private const val PROC_STAT = "/proc/stat"
    private const val CPU_PATH = "/sys/devices/system/cpu"
    private const val THERMAL_PATH = "/sys/class/thermal"

    private var previousIdle = 0L
    private var previousTotal = 0L

    fun read(context: Context): CpuStatus {
        val memory = readMemory(context)
        val usedMb = memory?.first
        val totalMb = memory?.second
        return CpuStatus(
            loadPercent = readLoad(),
            coreFrequenciesMhz = readCoreFrequencies(),
            temperatureCelsius = readTemperature(),
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            ramPercent = if (usedMb != null && totalMb != null && totalMb > 0L) {
                usedMb * 100f / totalMb
            } else {
                null
            }
        )
    }

    /** Reads the first line of /proc/stat and compares it with the previous read. */
    private fun readLoad(): Float? {
        val line = try {
            File(PROC_STAT).useLines { lines ->
                lines.firstOrNull { it.startsWith("cpu ") }
            }
        } catch (_: Exception) {
            null
        } ?: return null

        val values = line.trim()
            .split(Regex("\\s+"))
            .drop(1)
            .mapNotNull { it.toLongOrNull() }
            .take(8) // user, nice, system, idle, iowait, irq, softirq, steal

        if (values.size < 4) return null

        val idle = values[3] + (values.getOrNull(4) ?: 0L)
        val total = values.sum()

        val deltaTotal = total - previousTotal
        val deltaIdle = idle - previousIdle
        previousTotal = total
        previousIdle = idle

        if (deltaTotal <= 0L) return null
        val busy = (deltaTotal - deltaIdle).coerceAtLeast(0L)
        return busy * 100f / deltaTotal
    }

    /** Reads scaling_cur_freq of every core. Values are in kHz. */
    private fun readCoreFrequencies(): List<Int> {
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val result = mutableListOf<Int>()
        for (core in 0 until cores) {
            val file = File("$CPU_PATH/cpu$core/cpufreq/scaling_cur_freq")
            val khz = try {
                file.readText().trim().toLongOrNull()
            } catch (_: Exception) {
                null
            } ?: continue
            result += (khz / 1000L).toInt()
        }
        return result
    }

    /** Looks for a CPU or SoC thermal zone and returns its value in Celsius. */
    private fun readTemperature(): Float? {
        val zones = try {
            File(THERMAL_PATH).listFiles { file -> file.name.startsWith("thermal_zone") }
        } catch (_: Exception) {
            null
        } ?: return null

        data class Zone(val name: String, val celsius: Float)

        val readings = zones.mapNotNull { zone ->
            val raw = try {
                File(zone, "temp").readText().trim().toLongOrNull()
            } catch (_: Exception) {
                null
            } ?: return@mapNotNull null

            val name = try {
                File(zone, "type").readText().trim().lowercase()
            } catch (_: Exception) {
                ""
            }

            // Most devices report millidegrees. Very small values are already Celsius.
            val celsius = if (raw > 1000L) raw / 1000f else raw.toFloat()
            if (celsius <= 0f || celsius > 150f) return@mapNotNull null
            Zone(name, celsius)
        }

        val cpuZones = readings.filter { zone ->
            listOf("cpu", "soc", "tsens", "ap", "big", "little", "cluster").any {
                zone.name.contains(it)
            }
        }

        return (cpuZones.ifEmpty { readings }).maxByOrNull { it.celsius }?.celsius
    }

    /** Returns used MB and total MB of RAM. */
    private fun readMemory(context: Context): Pair<Long, Long>? {
        return try {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            if (info.totalMem <= 0L) return null
            val totalMb = info.totalMem / (1024L * 1024L)
            val usedMb = (info.totalMem - info.availMem) / (1024L * 1024L)
            usedMb to totalMb
        } catch (_: Exception) {
            null
        }
    }
}
