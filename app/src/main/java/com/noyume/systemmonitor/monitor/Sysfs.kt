package com.noyume.systemmonitor.monitor

import java.io.File

/**
 * Safe reader for the battery files in /sys/class/power_supply.
 * Many phones hide these files. Every read returns null instead of an error.
 */
object Sysfs {

    private val knownFields = listOf(
        "charge_full",
        "charge_full_design",
        "charge_counter",
        "current_now",
        "cycle_count",
        "voltage_now"
    )

    private var cachedDir: File? = null
    private var searched = false

    /** The battery node: "battery" first, then any node with charge or current data. */
    fun batteryDir(): File? {
        if (searched) return cachedDir
        searched = true
        val dirs = File("/sys/class/power_supply").listFiles()?.filter { it.isDirectory } ?: emptyList()
        val withData = dirs.filter { dir -> knownFields.any { File(dir, it).exists() } }
        cachedDir = withData.firstOrNull { it.name.equals("battery", ignoreCase = true) }
            ?: withData.firstOrNull { it.name.contains("battery", ignoreCase = true) }
            ?: withData.firstOrNull()
        return cachedDir
    }

    fun text(dir: File?, name: String): String? {
        if (dir == null) return null
        return runCatching {
            val file = File(dir, name)
            if (!file.exists() || !file.canRead()) return null
            file.readText().trim().ifEmpty { null }
        }.getOrNull()
    }

    fun long(dir: File?, name: String): Long? = text(dir, name)?.toLongOrNull()

    /** First readable value of the list. */
    fun firstText(dir: File?, vararg names: String): String? =
        names.firstNotNullOfOrNull { text(dir, it) }

    fun firstLong(dir: File?, vararg names: String): Long? =
        names.firstNotNullOfOrNull { long(dir, it) }

    /**
     * Charge in microampere-hours. Some drivers use milliampere-hours,
     * so a very small value is multiplied by 1000.
     */
    fun microAmpHours(dir: File?, vararg names: String): Long? {
        val value = firstLong(dir, *names) ?: return null
        if (value <= 0L) return null
        return if (value < 100_000L) value * 1000L else value
    }
}
