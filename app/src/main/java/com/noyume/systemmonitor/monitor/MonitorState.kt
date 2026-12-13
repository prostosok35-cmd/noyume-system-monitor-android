package com.noyume.systemmonitor.monitor

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Last known monitoring values.
 * MonitoringService writes here, the dashboard, the floating widget and the AOD screen read here.
 */
data class MonitorSnapshot(
    val battery: BatteryStatus? = null,
    val insights: BatteryInsights = BatteryInsights(),
    val cpu: CpuStatus? = null,
    val speed: SpeedTestResult? = null,
    val speedTestRunning: Boolean = false,
    val networkType: NetworkType = NetworkType.NONE,
    /** Speed while the test downloads, for the live chart. */
    val speedSamples: List<Double> = emptyList(),
    /** The last tests, newest first. Kept in memory only. */
    val speedHistory: List<TimedSpeed> = emptyList()
)

/** One saved test with its time. */
data class TimedSpeed(val at: Long, val result: SpeedTestResult)

object MonitorState {

    private val _snapshot = MutableStateFlow(MonitorSnapshot())

    val snapshot: StateFlow<MonitorSnapshot> = _snapshot.asStateFlow()

    private val _running = MutableStateFlow(false)

    /** True while MonitoringService is alive. */
    val running: StateFlow<Boolean> = _running.asStateFlow()

    fun setRunning(value: Boolean) {
        _running.value = value
    }

    fun updateBattery(battery: BatteryStatus?) {
        _snapshot.update { it.copy(battery = battery) }
    }

    fun updateInsights(insights: BatteryInsights) {
        _snapshot.update { it.copy(insights = insights) }
    }

    fun updateCpu(cpu: CpuStatus?) {
        _snapshot.update { it.copy(cpu = cpu) }
    }

    fun updateSpeed(result: SpeedTestResult?, running: Boolean = false) {
        _snapshot.update { it.copy(speed = result, speedTestRunning = running) }
    }

    fun beginSpeedTest() {
        _snapshot.update { it.copy(speed = null, speedTestRunning = true, speedSamples = emptyList()) }
    }

    fun addSpeedSample(mbps: Double) {
        _snapshot.update { it.copy(speedSamples = (it.speedSamples + mbps).takeLast(150)) }
    }

    fun finishSpeedTest(result: SpeedTestResult?) {
        _snapshot.update { snapshot ->
            // A failed test adds nothing to the list of the last tests.
            val history = if (result == null || !result.hasSpeed) {
                snapshot.speedHistory
            } else {
                (listOf(TimedSpeed(System.currentTimeMillis(), result)) + snapshot.speedHistory)
                    .take(10)
            }
            snapshot.copy(speed = result, speedTestRunning = false, speedHistory = history)
        }
    }

    fun updateNetwork(type: NetworkType) {
        _snapshot.update { it.copy(networkType = type) }
    }
}
