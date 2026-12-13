package com.noyume.systemmonitor.monitor

import android.app.ActivityManager
import android.content.Context
import java.io.File

/** One CPU core: load between two reads, frequency now, and its limits. */
data class CoreStatus(
    val index: Int,
    val loadPercent: Float?,
    val frequencyMhz: Int?,
    val minFrequencyMhz: Int?,
    val maxFrequencyMhz: Int?
)

/**
 * One CPU and memory reading.
 * Every field can be null: some devices and some Android versions hide these files.
 */
data class CpuStatus(
    /** Total CPU load in percent, measured between two reads. */
    val loadPercent: Float?,
    /** One entry per core. */
    val cores: List<CoreStatus>,
    /** CPU or SoC temperature in Celsius. */
    val temperatureCelsius: Float?,
    val ramUsedMb: Long?,
    val ramTotalMb: Long?,
    val ramPercent: Float?
) {
    val coreFrequenciesMhz: List<Int>
        get() = cores.mapNotNull { it.frequencyMhz }

    val averageFrequencyMhz: Int?
        get() = coreFrequenciesMhz.takeIf { it.isNotEmpty() }?.average()?.toInt()
}

/**
 * Reads CPU load from /proc/stat, per core too, frequencies from cpufreq sysfs files,
 * temperature from the thermal zones, and memory from ActivityManager.
 *
 * Load needs two reads, so the first call returns null load.
 */
object CpuMonitor {

    private const val PROC_STAT = "/proc/stat"
    private const val CPU_PATH = "/sys/devices/system/cpu"
    private const val THERMAL_PATH = "/sys/class/thermal"

    private val previousTotal = HashMap<String, Long>()
    private val previousIdle = HashMap<String, Long>()

    fun read(context: Context): CpuStatus {
        val memory = readMemory(context)
        val stat = readStat()
        val cores = readCores(stat)
        val usedMb = memory?.first
        val totalMb = memory?.second

        return CpuStatus(
            loadPercent = stat?.get("cpu")?.let { loadOf("cpu", it) },
            cores = cores,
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

    /** The "cpu" and "cpuN" lines of /proc/stat as name to counter values. */
    private fun readStat(): Map<String, List<Long>>? {
        val lines = try {
            File(PROC_STAT).readLines()
        } catch (_: Exception) {
            return null
        }

        val result = HashMap<String, List<Long>>()
        for (line in lines) {
            if (!line.startsWith("cpu")) continue
            val parts = line.trim().split(Regex("\\s+"))
            val values = parts.drop(1).mapNotNull { it.toLongOrNull() }.take(8)
            if (values.size >= 4) result[parts.first()] = values
        }
        return result.takeIf { it.isNotEmpty() }
    }

    /** Busy time between two reads of one line, in percent. */
    private fun loadOf(key: String, values: List<Long>): Float? {
        // user, nice, system, idle, iowait, irq, softirq, steal
        val idle = values[3] + (values.getOrNull(4) ?: 0L)
        val total = values.sum()

        val lastTotal = previousTotal[key]
        val lastIdle = previousIdle[key]
        previousTotal[key] = total
        previousIdle[key] = idle

        if (lastTotal == null || lastIdle == null) return null
        val deltaTotal = total - lastTotal
        if (deltaTotal <= 0L) return null
        val busy = (deltaTotal - (idle - lastIdle)).coerceAtLeast(0L)
        return busy * 100f / deltaTotal
    }

    private fun readCores(stat: Map<String, List<Long>>?): List<CoreStatus> {
        val count = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        return (0 until count).map { index ->
            val base = "$CPU_PATH/cpu$index/cpufreq"
            CoreStatus(
                index = index,
                loadPercent = stat?.get("cpu$index")?.let { loadOf("cpu$index", it) },
                frequencyMhz = readKilobytesAsMhz("$base/scaling_cur_freq"),
                minFrequencyMhz = readKilobytesAsMhz("$base/cpuinfo_min_freq"),
                maxFrequencyMhz = readKilobytesAsMhz("$base/cpuinfo_max_freq")
            )
        }
    }

    private fun readKilobytesAsMhz(path: String): Int? =
        readLong(path)?.let { (it / 1000L).toInt() }?.takeIf { it > 0 }

    private fun readLong(path: String): Long? = try {
        File(path).readText().trim().toLongOrNull()
    } catch (_: Exception) {
        null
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
            val raw = readLong(File(zone, "temp").path) ?: return@mapNotNull null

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
