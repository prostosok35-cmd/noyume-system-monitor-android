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
    val speedTestRunning: Boolean = true,
    val networkType: NetworkType = NetworkType.NONE
)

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

    fun updateNetwork(type: NetworkType) {
        _snapshot.update { it.copy(networkType = type) }
    }
}
