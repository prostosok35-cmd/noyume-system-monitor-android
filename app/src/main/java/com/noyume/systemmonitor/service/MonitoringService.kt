package com.noyume.systemmonitor.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.noyume.systemmonitor.AodActivity
import com.noyume.systemmonitor.AppVisible
import com.noyume.systemmonitor.Diag
import com.noyume.systemmonitor.MainActivity
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.ChargeStore
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.BatteryEngine
import com.noyume.systemmonitor.monitor.BatteryInsights
import com.noyume.systemmonitor.monitor.BatteryMonitor
import com.noyume.systemmonitor.monitor.BatteryStatus
import com.noyume.systemmonitor.monitor.CpuMonitor
import com.noyume.systemmonitor.monitor.CpuStatus
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.History
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.MonitorState
import com.noyume.systemmonitor.monitor.NetworkMonitor
import com.noyume.systemmonitor.monitor.PlugType
import com.noyume.systemmonitor.monitor.SpeedTest
import com.noyume.systemmonitor.receiver.PowerConnectionReceiver
import com.noyume.systemmonitor.widget.MonitorWidget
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

    /** Set once, so a reminder does not repeat on every tick. */
    private var unplugReminded = false
    private var plugReminded = false

    /** For the widget: a new cable means an immediate redraw. */
    private var lastPlugged = PlugType.NONE

    /** The first reading only fills the state, it opens nothing. */
    private var firstPoll = true

    /** Set once, so one hot moment gives one warning. */
    private var cpuOverheated = false
    private var batteryOverheated = false

    /**
     * The system sends screen on/off only to a registered receiver, never to a
     * manifest one. That is why "AOD when the screen goes off" needs this
     * service to be running.
     */
    private var screenReceiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        ChargeStore.init(this)
        createChannel()
        createReminderChannel()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        MonitorState.setRunning(true)
        startAsForeground()
        registerScreenReceiver()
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

    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    // A new screen-on session: a closed AOD may come back later.
                    Intent.ACTION_SCREEN_ON -> AodActivity.closedByUser = false
                    Intent.ACTION_SCREEN_OFF -> openAodOnScreenOff()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        screenReceiver = receiver
    }

    /** Lights the screen up with the AOD screen when the phone screen goes off. */
    private fun openAodOnScreenOff() {
        val settings = SettingsStore.settings.value
        val wanted = settings.aodOnScreenOff || (settings.autoAodOnCharge && isPluggedIn())
        if (!wanted) return
        if (AodActivity.isShowing || AodActivity.closedByUser) {
            Diag.log("AOD: экран погас, но окно уже открыто или закрыто пользователем")
            return
        }
        // One of the two background-start paths must be open: the overlay
        // permission or the full screen intent on Android 14 and newer.
        val overlay = Settings.canDrawOverlays(this)
        val fullScreen = ScreenLauncher.allowed(this)
        if (!overlay && !fullScreen) {
            Diag.log(
                "AOD: экран погас, но нет разрешений " +
                    "(поверх окон=выкл, фуллэкран=выкл)"
            )
            return
        }
        Diag.log(
            "AOD: экран погас, пора открывать " +
                "(поверх окон=${if (overlay) "вкл" else "выкл"}, " +
                "фуллэкран=${if (fullScreen) "вкл" else "выкл"})"
        )

        scope.launch {
            // The event comes while the system still turns the screen off. A wake
            // at this moment is swallowed, the screen stays dark and the AOD
            // shows only on the second try. So wait the screen-off step out.
            delay(SCREEN_OFF_GRACE_MS)
            if (AodActivity.isShowing) {
                Diag.log("AOD: уже открылся сам, запуск не нужен")
                return@launch
            }

            wakeScreen()

            // "Поверх других окон" lets a background app start an activity at once:
            // the AOD opens by itself, no notification and no tap needed.
            if (Settings.canDrawOverlays(this@MonitoringService)) {
                val opened = runCatching {
                    startActivity(AodActivity.launchIntent(this@MonitoringService))
                }.isSuccess
                Diag.log("AOD: прямой запуск ${if (opened) "вызван" else "не удался"}")
                if (opened) return@launch
            }

            // Without the overlay permission a full screen notification lights the
            // screen and opens the AOD — but on Android 14+ it needs its separate
            // permission, and only then it opens by itself.
            ScreenLauncher.open(
                this@MonitoringService,
                AodActivity::class.java,
                ScreenLauncher.ID_AOD,
                getString(R.string.quick_aod)
            )
            Diag.log("AOD: отправлен полноэкранный вызов")
        }
    }

    /** Pulls the screen out of sleep at once. The lock lets it go by itself. */
    private fun wakeScreen() {
        val power = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        @Suppress("DEPRECATION")
        val lock = power.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "noyume:aod"
        )
        runCatching { lock.acquire(4_000L) }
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
                val screenOn = isScreenOn()
                val battery = runCatching { BatteryMonitor.read(this@MonitoringService) }.getOrNull()
                val insights = battery?.let {
                    runCatching { BatteryEngine.observe(this@MonitoringService, it) }.getOrNull()
                } ?: BatteryInsights()
                // CPU files cost more than one battery read. In the dark nobody
                // reads the charts, so the CPU is left alone until the screen is back.
                val cpu = if (screenOn) {
                    runCatching { CpuMonitor.read(this@MonitoringService) }.getOrNull()
                } else {
                    null
                }

                MonitorState.updateBattery(battery)
                MonitorState.updateInsights(insights)
                MonitorState.updateCpu(cpu)
                MonitorState.updateNetwork(NetworkMonitor.type(this@MonitoringService))
                History.add(cpu, battery, insights)

                if (battery != null) remindCharge(battery, insights)
                checkOverheat(cpu, battery)
                handler.post { updateNotification() }
                // The widget reacts at once to a new cable, and redraws rarely otherwise.
                val plugged = battery?.plugged ?: PlugType.NONE
                // The POWER_CONNECTED broadcast is not delivered to a manifest
                // receiver in the background, so a new cable is also seen here.
                if (!firstPoll && plugged != PlugType.NONE && lastPlugged == PlugType.NONE) {
                    Diag.log("Зарядка: замечена опросом")
                    PowerConnectionReceiver.handle(this@MonitoringService, plugged)
                }
                firstPoll = false
                MonitorWidget.update(
                    this@MonitoringService,
                    force = plugged != lastPlugged
                )
                lastPlugged = plugged
                delay(pollInterval())
            }
        }
    }

    /** Read often while the screen is on, and rarely in the dark to save battery. */
    private fun pollInterval(): Long =
        if (isScreenOn()) SENSOR_INTERVAL_MS else SCREEN_OFF_INTERVAL_MS

    private fun isScreenOn(): Boolean =
        (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true

    /** True while the phone sits on a cable or a charging pad. */
    private fun isPluggedIn(): Boolean {
        val battery = runCatching {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return false
        return battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    /** Runs the speed test now, then repeats it every SPEED_INTERVAL_MS. */
    private fun startSpeedLoop() {
        if (speedJob?.isActive == true) return
        speedJob = scope.launch {
            while (isActive) {
                // Full download/upload tests cost traffic and battery, so they
                // run only while the screen shows the speed: the app in front
                // or the AOD network page. When nobody looks, no test.
                if (shouldTestSpeed()) {
                    measureSpeed()
                    delay(SPEED_INTERVAL_MS)
                } else {
                    delay(SPEED_IDLE_CHECK_MS)
                }
            }
        }
    }

    /** The screen is on and the speed is really on it right now. */
    private fun shouldTestSpeed(): Boolean {
        if (!isScreenOn()) return false
        if (AppVisible.isVisible) return true
        // The AOD screen shows the speed only on its network page.
        return AodActivity.isOpen && AodActivity.currentPage == AodActivity.PAGE_NETWORK
    }

    /** The user asked for a speed test, so stop the old loop and measure at once. */
    private fun restartSpeedLoop() {
        speedJob?.cancel()
        speedJob = null
        startSpeedLoop()
    }

    private suspend fun measureSpeed() {
        // The radio is the biggest drain of the app: no test while the screen is off.
        if (!isScreenOn()) return
        MonitorState.beginSpeedTest()
        handler.post { updateNotification() }
        val result = runCatching {
            SpeedTest.measure { mbps -> MonitorState.addSpeedSample(mbps) }
        }.getOrNull()
        MonitorState.finishSpeedTest(result)

        // The notification must be updated on the main thread.
        handler.post { updateNotification() }
    }

    private fun updateNotification() {
        notificationManager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val snapshot = MonitorState.snapshot.value
        val batteryText = snapshot.battery?.let { formatBattery(it, snapshot.insights) }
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

    private fun formatBattery(status: BatteryStatus, insights: BatteryInsights): String {
        val unknown = getString(R.string.value_unknown)
        val level = insights.level
            ?.let { getString(R.string.battery_level_decimal, Formats.decimal(it, 2)) }
            ?: status.levelPercent?.let { getString(R.string.battery_level, it) }
            ?: unknown
        val temperature = status.temperatureCelsius
            ?.let { getString(R.string.battery_temperature, Formats.decimal(it.toDouble(), 1)) }
            ?: unknown
        val voltage = status.voltageVolts
            ?.let { getString(R.string.battery_voltage, Formats.decimal(it.toDouble(), 2)) }
            ?: unknown
        val current = insights.currentMilliAmps
            ?.let { getString(R.string.battery_current, it) }
            ?: status.currentAmperes
                ?.let { getString(R.string.battery_current, (it * 1000f).toInt()) }
            ?: unknown
        val power = insights.powerWatts
            ?.let { getString(R.string.battery_power, Formats.decimal(it, 2)) }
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

    /** Quiet channel for the charge reminders. */
    private fun createReminderChannel() {
        val channel = NotificationChannel(
            REMINDER_CHANNEL_ID,
            getString(R.string.reminder_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        channel.setSound(null, null)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }

    /** Tells the user to unplug or to plug in, once for each threshold. */
    private fun remindCharge(status: BatteryStatus, insights: BatteryInsights) {
        val settings = SettingsStore.settings.value
        val level = insights.level ?: status.levelPercent?.toDouble() ?: return
        val plugged = status.plugged != PlugType.NONE

        if (settings.remindUnplug) {
            if (plugged && level >= settings.unplugLevel) {
                if (!unplugReminded) {
                    unplugReminded = true
                    postReminder(
                        REMINDER_UNPLUG_ID,
                        getString(R.string.reminder_unplug_title),
                        getString(R.string.reminder_unplug_text, settings.unplugLevel)
                    )
                }
            } else if (!plugged) {
                unplugReminded = false
            }
        }

        if (settings.remindPlug) {
            if (!plugged && level <= settings.plugLevel) {
                if (!plugReminded) {
                    plugReminded = true
                    postReminder(
                        REMINDER_PLUG_ID,
                        getString(R.string.reminder_plug_title),
                        getString(R.string.reminder_plug_text, settings.plugLevel)
                    )
                }
            } else if (plugged) {
                plugReminded = false
            }
        }
    }

    /** Warns once when the CPU or the battery goes above its limit, and resets 3 °C below it. */
    private fun checkOverheat(cpu: CpuStatus?, battery: BatteryStatus?) {
        val settings = SettingsStore.settings.value
        if (!settings.overheatAlert) return

        val cpuTemp = cpu?.temperatureCelsius
        if (cpuTemp != null) {
            if (!cpuOverheated && cpuTemp >= settings.cpuTempLimit) {
                cpuOverheated = true
                postReminder(
                    ALERT_CPU_ID,
                    getString(R.string.alert_cpu_overheat_title),
                    getString(R.string.alert_cpu_overheat_text, settings.cpuTempLimit)
                )
            } else if (cpuTemp <= settings.cpuTempLimit - 3) {
                cpuOverheated = false
            }
        }

        val batteryTemp = battery?.temperatureCelsius
        if (batteryTemp != null) {
            if (!batteryOverheated && batteryTemp >= settings.batteryTempLimit) {
                batteryOverheated = true
                postReminder(
                    ALERT_BATTERY_ID,
                    getString(R.string.alert_battery_overheat_title),
                    getString(R.string.alert_battery_overheat_text, settings.batteryTempLimit)
                )
            } else if (batteryTemp <= settings.batteryTempLimit - 3) {
                batteryOverheated = false
            }
        }
    }

    private fun postReminder(id: Int, title: String, text: String) {
        val notification = NotificationCompat.Builder(this, REMINDER_CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(openAppIntent())
            .build()
        notificationManager.notify(id, notification)
    }

    override fun onDestroy() {
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
        sensorJob?.cancel()
        speedJob?.cancel()
        scope.cancel()
        BatteryEngine.stopSession()
        History.clear()
        MonitorState.setRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "noyume_monitoring"
        private const val REMINDER_CHANNEL_ID = "noyume_reminders"
        private const val NOTIFICATION_ID = 1001
        private const val REMINDER_UNPLUG_ID = 1002
        private const val REMINDER_PLUG_ID = 1003
        private const val ALERT_CPU_ID = 1004
        private const val ALERT_BATTERY_ID = 1005
        private const val SENSOR_INTERVAL_MS = 2_000L
        private const val SCREEN_OFF_INTERVAL_MS = 15_000L
        private const val SPEED_INTERVAL_MS = 60_000L
        private const val SPEED_IDLE_CHECK_MS = 5_000L
        private const val ACTION_SPEED_TEST = "com.noyume.systemmonitor.action.SPEED_TEST"

        /** Time given to the system to finish its own screen-off step. */
        private const val SCREEN_OFF_GRACE_MS = 600L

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
