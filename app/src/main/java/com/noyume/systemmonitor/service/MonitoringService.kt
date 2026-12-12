package com.noyume.systemmonitor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.noyume.systemmonitor.MainActivity
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.BatteryMonitor
import com.noyume.systemmonitor.monitor.BatteryStatus
import com.noyume.systemmonitor.monitor.CpuMonitor
import com.noyume.systemmonitor.monitor.CpuStatus
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.MonitorState
import com.noyume.systemmonitor.monitor.NetworkMonitor
import com.noyume.systemmonitor.monitor.SpeedTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service for device monitoring.
 * Android 14+ (API 34+): foregroundServiceType = specialUse.
 * Older versions: a normal foreground service without a type.
 *
 * Battery and CPU data are read every 2 seconds.
 * The speed test runs at start and then every 60 seconds.
 * The values live in MonitorState. The dashboard, the floating window,
 * the AOD screen and the notification read the same state.
 */
class MonitoringService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var speedJob: Job? = null
    private var sensorJob: Job? = null
    private lateinit var notificationManager: NotificationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        createChannel()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        MonitorState.setRunning(true)
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startSensorLoop()
        if (intent?.action == ACTION_SPEED_TEST) {
            restartSpeedLoop()
        } else {
            startSpeedLoop()
        }
        return START_STICKY
    }

    private fun startAsForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
    }

    /**
     * Reads the sensors off the main thread: they open many small system files.
     * Only the notification goes back to the main thread.
     */
    private fun startSensorLoop() {
        if (sensorJob?.isActive == true) return
        sensorJob = scope.launch {
            while (isActive) {
                MonitorState.updateBattery(runCatching { BatteryMonitor.read(this@MonitoringService) }.getOrNull())
                MonitorState.updateCpu(runCatching { CpuMonitor.read(this@MonitoringService) }.getOrNull())
                MonitorState.updateNetwork(NetworkMonitor.type(this@MonitoringService))

                handler.post { updateNotification() }
                delay(SENSOR_INTERVAL_MS)
            }
        }
    }

    /** Runs the speed test now, then repeats it every SPEED_INTERVAL_MS. */
    private fun startSpeedLoop() {
        if (speedJob?.isActive == true) return
        speedJob = scope.launch {
            while (isActive) {
                measureSpeed()
                delay(SPEED_INTERVAL_MS)
            }
        }
    }

    /** The user asked for a speed test, so stop the old loop and measure at once. */
    private fun restartSpeedLoop() {
        speedJob?.cancel()
        speedJob = null
        startSpeedLoop()
    }

    private suspend fun measureSpeed() {
        MonitorState.updateSpeed(null, running = true)
        handler.post { updateNotification() }
        val result = runCatching { SpeedTest.measure() }.getOrNull()
        MonitorState.updateSpeed(result, running = false)

        // The notification must be updated on the main thread.
        handler.post { updateNotification() }
    }

    private fun updateNotification() {
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val snapshot = MonitorState.snapshot.value
        val batteryText = snapshot.battery?.let { formatBattery(it) }
            ?: getString(R.string.notification_text)

        val lines = buildList {
            add(batteryText)
            if (SettingsStore.settings.value.notificationCpuTemp) add(formatCpu(snapshot.cpu))
            add(formatSpeed(snapshot))
        }
        val fullText = lines.joinToString("\n")

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(batteryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullText))
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openAppIntent())
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun formatBattery(status: BatteryStatus): String {
        val unknown = getString(R.string.value_unknown)
        val level = status.levelPercent?.let { getString(R.string.battery_level, it) } ?: unknown
        val temperature = status.temperatureCelsius
            ?.let { getString(R.string.battery_temperature, Formats.decimal(it.toDouble(), 1)) }
            ?: unknown
        val voltage = status.voltageVolts
            ?.let { getString(R.string.battery_voltage, Formats.decimal(it.toDouble(), 2)) }
            ?: unknown
        val current = status.currentAmperes
            ?.let { getString(R.string.battery_current, (it * 1000f).toInt()) }
            ?: unknown
        val power = status.powerWatts
            ?.let { getString(R.string.battery_power, Formats.decimal(it.toDouble(), 2)) }
            ?: unknown
        val charging = getString(
            if (status.isCharging) R.string.battery_charging else R.string.battery_discharging
        )

        return getString(
            R.string.notification_battery_text,
            level,
            charging,
            temperature,
            voltage,
            current,
            power
        )
    }

    private fun formatCpu(cpu: CpuStatus?): String {
        val unknown = getString(R.string.value_unknown)
        if (cpu == null) return getString(R.string.cpu_load_unknown)

        val load = cpu.loadPercent
            ?.let { getString(R.string.cpu_load, it.toInt().coerceIn(0, 100)) }
            ?: getString(R.string.cpu_load_unknown)
        val frequency = cpu.averageFrequencyMhz?.let { mhz ->
            if (mhz >= 1000) {
                getString(R.string.cpu_frequency_ghz, Formats.decimal(mhz / 1000.0, 2))
            } else {
                getString(R.string.cpu_frequency_mhz, mhz)
            }
        } ?: unknown
        val temperature = cpu.temperatureCelsius
            ?.let { getString(R.string.cpu_temperature, Formats.decimal(it.toDouble(), 1)) }
            ?: unknown
        val usedMb = cpu.ramUsedMb
        val totalMb = cpu.ramTotalMb
        val ram = if (usedMb != null && totalMb != null) {
            getString(
                R.string.ram_usage,
                Formats.decimal(usedMb / 1024.0, 1),
                Formats.decimal(totalMb / 1024.0, 1)
            )
        } else {
            getString(R.string.ram_usage, unknown, unknown)
        }

        return listOf(load, frequency, temperature, ram).joinToString(" · ")
    }

    private fun formatSpeed(snapshot: MonitorSnapshot): String {
        if (snapshot.speedTestRunning) return getString(R.string.speed_testing)

        val speed = snapshot.speed
        if (speed == null || !speed.hasSpeed) return getString(R.string.speed_failed)

        val unknown = getString(R.string.value_unknown)
        return getString(
            R.string.speed_text,
            speed.pingMs?.toString() ?: unknown,
            speed.downloadMbps?.let { Formats.mbps(it) } ?: unknown,
            speed.uploadMbps?.let { Formats.mbps(it) } ?: unknown
        )
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        sensorJob?.cancel()
        speedJob?.cancel()
        scope.cancel()
        MonitorState.setRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "noyume_monitoring"
        private const val NOTIFICATION_ID = 1001
        private const val SENSOR_INTERVAL_MS = 2_000L
        private const val SPEED_INTERVAL_MS = 60_000L
        private const val ACTION_SPEED_TEST = "com.noyume.systemmonitor.action.SPEED_TEST"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MonitoringService::class.java)
            )
        }

        fun runSpeedTest(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MonitoringService::class.java).setAction(ACTION_SPEED_TEST)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitoringService::class.java))
        }
    }
}
