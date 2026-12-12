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
import com.noyume.systemmonitor.monitor.BatteryMonitor
import com.noyume.systemmonitor.monitor.BatteryStatus
import com.noyume.systemmonitor.monitor.SpeedTest
import com.noyume.systemmonitor.monitor.SpeedTestResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Foreground service for device monitoring.
 * Android 14+ (API 34+): foregroundServiceType = specialUse.
 * Older versions: a normal foreground service without a type.
 *
 * The battery state is read every 2 seconds.
 * The network speed test (download and upload) runs at start and then every 60 seconds.
 * Both results go to the same notification.
 */
class MonitoringService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var notificationManager: NotificationManager? = null

    private var speedJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var lastBattery: BatteryStatus? = null

    @Volatile
    private var lastSpeed: SpeedTestResult? = null

    @Volatile
    private var speedTestRunning = false

    private val updateTask = object : Runnable {
        override fun run() {
            updateBattery()
            updateNotification()
            handler.postDelayed(this, UPDATE_INTERVAL_MS)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        startAsForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(updateTask)
        handler.post(updateTask)
        startSpeedLoop()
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

    /** Runs the speed test now, then repeats it every SPEED_INTERVAL_MS. */
    private fun startSpeedLoop() {
        if (speedJob?.isActive == true) return
        speedJob = scope.launch {
            while (isActive) {
                speedTestRunning = true
                lastSpeed = SpeedTest.measure()
                speedTestRunning = false

                // The notification must be updated on the main thread.
                handler.post { updateNotification() }

                delay(SPEED_INTERVAL_MS)
            }
        }
    }

    private fun updateBattery() {
        lastBattery = try {
            BatteryMonitor.read(this)
        } catch (_: Exception) {
            null
        }
    }

    /** Rebuilds the notification with the last battery and speed values. */
    private fun updateNotification() {
        notificationManager?.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val batteryText = lastBattery?.let { formatBattery(it) }
            ?: getString(R.string.notification_text)
        val speedText = formatSpeed()
        val fullText = "$batteryText\n$speedText"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(batteryText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullText))
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openApp)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun formatSpeed(): String {
        if (speedTestRunning) {
            return getString(R.string.speed_testing)
        }

        val speed = lastSpeed ?: return getString(R.string.speed_testing)
        if (speed.failed) {
            return getString(R.string.speed_failed)
        }

        val download = speed.downloadMbps?.let { formatMbps(it) }
        val upload = speed.uploadMbps?.let { formatMbps(it) }

        return when {
            download != null && upload != null ->
                getString(R.string.speed_text, download, upload)

            download != null ->
                getString(R.string.speed_download_only, download)

            upload != null ->
                getString(R.string.speed_text, getString(R.string.value_unknown), upload)

            else -> getString(R.string.speed_failed)
        }
    }

    private fun formatMbps(value: Double): String {
        val pattern = if (value < 10.0) "%.2f" else "%.1f"
        return String.format(Locale.US, pattern, value)
    }

    private fun formatBattery(status: BatteryStatus): String {
        val level = status.levelPercent
            ?.let { getString(R.string.battery_level, it) }
            ?: getString(R.string.value_unknown)
        val temperature = status.temperatureCelsius
            ?.let { getString(R.string.battery_temperature, String.format(Locale.US, "%.1f", it)) }
            ?: getString(R.string.value_unknown)
        val voltage = status.voltageVolts
            ?.let { getString(R.string.battery_voltage, String.format(Locale.US, "%.2f", it)) }
            ?: getString(R.string.value_unknown)
        val current = status.currentAmperes
            ?.let { getString(R.string.battery_current, (it * 1000f).toInt()) }
            ?: getString(R.string.value_unknown)
        val power = status.powerWatts
            ?.let { getString(R.string.battery_power, String.format(Locale.US, "%.2f", it)) }
            ?: getString(R.string.value_unknown)

        val charging = if (status.isCharging) {
            getString(R.string.battery_charging)
        } else {
            getString(R.string.battery_discharging)
        }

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

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(updateTask)
        speedJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "noyume_monitoring"
        private const val NOTIFICATION_ID = 1001
        private const val UPDATE_INTERVAL_MS = 2_000L
        private const val SPEED_INTERVAL_MS = 60_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, MonitoringService::class.java)
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitoringService::class.java))
        }
    }
}
