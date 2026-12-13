package com.noyume.systemmonitor.monitor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One point of history. Every series is optional: a phone may hide a value. */
data class HistorySample(
    val cpuLoad: Float?,
    val cpuTemperature: Float?,
    val batteryTemperature: Float?,
    val batteryLevel: Double?
)

/**
 * Short in-memory history for the line charts.
 * The service adds one point per sensor tick; the screens read the last points.
 * Nothing is saved to disk, so the app does not grow its storage.
 */
object History {

    /** 150 points, about 5 minutes at one point every 2 seconds. */
    private const val CAPACITY = 150

    private val points = ArrayDeque<HistorySample>(CAPACITY)

    private val _samples = MutableStateFlow<List<HistorySample>>(emptyList())
    val samples: StateFlow<List<HistorySample>> = _samples.asStateFlow()

    @Synchronized
    fun add(cpu: CpuStatus?, battery: BatteryStatus?, insights: BatteryInsights) {
        if (points.size == CAPACITY) points.removeFirst()
        points.addLast(
            HistorySample(
                cpuLoad = cpu?.loadPercent,
                cpuTemperature = cpu?.temperatureCelsius,
                batteryTemperature = battery?.temperatureCelsius,
                batteryLevel = insights.level ?: battery?.levelPercent?.toDouble()
            )
        )
        _samples.value = points.toList()
    }

    @Synchronized
    fun clear() {
        points.clear()
        _samples.value = emptyList()
    }
}

/** One series as plain numbers, ready for a chart. */
fun List<HistorySample>.cpuLoadSeries(): List<Float> =
    mapNotNull { it.cpuLoad }.takeIf { it.size >= 2 }.orEmpty()

fun List<HistorySample>.cpuTemperatureSeries(): List<Float> =
    mapNotNull { it.cpuTemperature }.takeIf { it.size >= 2 }.orEmpty()

fun List<HistorySample>.batteryTemperatureSeries(): List<Float> =
    mapNotNull { it.batteryTemperature }.takeIf { it.size >= 2 }.orEmpty()

fun List<HistorySample>.batteryLevelSeries(): List<Float> =
    mapNotNull { it.batteryLevel?.toFloat() }.takeIf { it.size >= 2 }.orEmpty()
