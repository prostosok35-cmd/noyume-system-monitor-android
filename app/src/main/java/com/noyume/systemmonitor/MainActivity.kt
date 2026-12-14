package com.noyume.systemmonitor

import android.Manifest
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.noyume.systemmonitor.data.AodPhoto
import com.noyume.systemmonitor.data.ChargeStore
import com.noyume.systemmonitor.data.DashboardLayout
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.History
import com.noyume.systemmonitor.monitor.MonitorState
import com.noyume.systemmonitor.service.FloatingWidgetService
import com.noyume.systemmonitor.service.MonitoringService
import com.noyume.systemmonitor.service.ScreenLauncher
import com.noyume.systemmonitor.ui.AccentBattery
import com.noyume.systemmonitor.ui.BatteryDetailScreen
import com.noyume.systemmonitor.ui.CpuDetailScreen
import com.noyume.systemmonitor.ui.CustomizationScreen
import com.noyume.systemmonitor.ui.DashboardScreen
import com.noyume.systemmonitor.ui.NetworkDetailScreen
import com.noyume.systemmonitor.ui.OnboardingScreen
import com.noyume.systemmonitor.ui.ScreenBackground
import com.noyume.systemmonitor.ui.SensorsScreen
import com.noyume.systemmonitor.ui.SettingsScreen
import com.noyume.systemmonitor.ui.TextMuted
import com.noyume.systemmonitor.ui.UpdateDialog
import com.noyume.systemmonitor.ui.theme.NoYumeTheme
import com.noyume.systemmonitor.update.ApkUpdater
import com.noyume.systemmonitor.update.UpdateChecker
import com.noyume.systemmonitor.update.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    /** What the app waits for after a system screen: overlay permission or nothing. */
    private enum class Pending { NONE, OVERLAY_FOR_WIDGET, OVERLAY_FOR_AOD }

    private var pending = Pending.NONE

    /** Bumped on resume, so permission rows and switches show fresh values. */
    private val permissionTick = mutableIntStateOf(0)

    /** The user picks a picture for the AOD screen from the gallery. */
    private val pickAodPhoto =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@registerForActivityResult
            val path = AodPhoto.save(this, uri)
            if (path == null) {
                Toast.makeText(this, R.string.aod_photo_failed, Toast.LENGTH_SHORT).show()
            } else {
                SettingsStore.save(this, SettingsStore.current(this).copy(aodPhoto = path))
            }
        }

    /** The service starts only when the user asked for it, not after a walkthrough prompt. */
    private var startAfterPermission = false

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // The service works without the permission too: only its notification stays hidden.
            if (!granted) {
                Toast.makeText(this, R.string.notification_denied, Toast.LENGTH_SHORT).show()
            }
            if (startAfterPermission) {
                startAfterPermission = false
                MonitoringService.start(this)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SettingsStore.init(this)
        ChargeStore.init(this)
        enableEdgeToEdge()

        setContent {
            NoYumeTheme {
                val settings by SettingsStore.settings.collectAsState()
                val snapshot by MonitorState.snapshot.collectAsState()
                val running by MonitorState.running.collectAsState()
                val sessions by ChargeStore.sessions.collectAsState()
                val history by History.samples.collectAsState()
                val tick = permissionTick.intValue

                var tab by rememberSaveable { mutableIntStateOf(0) }
                var onboardingDone by remember {
                    mutableStateOf(SettingsStore.isOnboardingDone(this@MainActivity))
                }
                var batteryDetail by rememberSaveable { mutableStateOf(false) }
                var cpuDetail by rememberSaveable { mutableStateOf(false) }
                var sensorsScreen by rememberSaveable { mutableStateOf(false) }
                var networkDetail by rememberSaveable { mutableStateOf(false) }
                var update by remember { mutableStateOf<UpdateInfo?>(null) }
                var updateRequest by remember { mutableIntStateOf(0) }
                // Id of the running download and how much of it is done, for the bar.
                var updateDownloadId by remember { mutableStateOf<Long?>(null) }
                var updateProgress by remember { mutableFloatStateOf(0f) }

                val notificationsGranted = remember(tick) { hasNotificationPermission() }
                val overlayAllowed = remember(tick) { Settings.canDrawOverlays(this@MainActivity) }
                val screenIntentAllowed = remember(tick) { ScreenLauncher.allowed(this@MainActivity) }
                val batteryExempt = remember(tick) { isBatteryExempt() }

                LaunchedEffect(updateRequest) {
                    val found = UpdateChecker.check(BuildConfig.VERSION_NAME)
                    update = found
                    // Only the manual check tells the user that there is nothing new.
                    if (updateRequest > 0 && found == null) {
                        Toast.makeText(
                            this@MainActivity,
                            R.string.up_to_date,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                // Asks DownloadManager how far the update file is, four times a second.
                LaunchedEffect(updateDownloadId) {
                    val id = updateDownloadId ?: return@LaunchedEffect
                    while (true) {
                        val progress = withContext(Dispatchers.IO) {
                            ApkUpdater.progress(this@MainActivity, id)
                        }
                        if (progress == null) {
                            updateDownloadId = null
                            break
                        }
                        if (progress.total > 0L) {
                            updateProgress = (progress.bytes.toFloat() / progress.total)
                                .coerceIn(0f, 1f)
                        }
                        when (progress.status) {
                            DownloadManager.STATUS_SUCCESSFUL -> {
                                // The installer opens from DownloadCompleteReceiver.
                                updateDownloadId = null
                                update = null
                                break
                            }

                            DownloadManager.STATUS_FAILED -> {
                                updateDownloadId = null
                                updateProgress = 0f
                                Toast.makeText(
                                    this@MainActivity,
                                    R.string.update_download_failed,
                                    Toast.LENGTH_LONG
                                ).show()
                                break
                            }
                        }
                        delay(250L)
                    }
                }

                // One speed test entry for the dashboard and the network screen.
                val speedTest = {
                    if (running) {
                        MonitoringService.runSpeedTest(this@MainActivity)
                    } else {
                        startMonitoring()
                    }
                }

                BackHandler(
                    enabled = batteryDetail || cpuDetail || sensorsScreen || networkDetail
                ) {
                    batteryDetail = false
                    cpuDetail = false
                    sensorsScreen = false
                    networkDetail = false
                }

                Scaffold(
                    containerColor = ScreenBackground,
                    // Screens pad the status bar themselves, the bottom bar keeps its own inset.
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        if (!batteryDetail && !cpuDetail && !sensorsScreen && !networkDetail) {
                            BottomBar(tab = tab, onSelect = { tab = it })
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        if (batteryDetail) {
                            BatteryDetailScreen(
                                snapshot = snapshot,
                                sessions = sessions,
                                history = history,
                                onBack = { batteryDetail = false }
                            )
                        } else if (cpuDetail) {
                            CpuDetailScreen(
                                cpu = snapshot.cpu,
                                history = history,
                                onBack = { cpuDetail = false }
                            )
                        } else if (sensorsScreen) {
                            SensorsScreen(onBack = { sensorsScreen = false })
                        } else if (networkDetail) {
                            NetworkDetailScreen(
                                snapshot = snapshot,
                                onBack = { networkDetail = false },
                                onTest = speedTest
                            )
                        } else when (tab) {
                            0 -> DashboardScreen(
                                snapshot = snapshot,
                                running = running,
                                widgetVisible = settings.floatingWidget,
                                cards = DashboardLayout.parse(settings.dashboardCards),
                                onStart = { startMonitoring() },
                                onStop = { stopMonitoring() },
                                onOpenAod = { openAod() },
                                onToggleWidget = { enable ->
                                    if (enable) enableWidget() else disableWidget()
                                },
                                onSpeedTest = speedTest,
                                onOpenBattery = { batteryDetail = true },
                                onOpenCpu = { cpuDetail = true },
                                onOpenNetwork = { networkDetail = true }
                            )

                            1 -> CustomizationScreen(
                                settings = settings,
                                overlayAllowed = overlayAllowed,
                                screenIntentAllowed = screenIntentAllowed,
                                onAllowScreenIntent = { openFullScreenIntentSettings() },
                                onNotificationCpuTemp = {
                                    SettingsStore.setNotificationCpuTemp(this@MainActivity, it)
                                },
                                onFloatingWidget = { enable ->
                                    if (enable) enableWidget() else disableWidget()
                                },
                                onAutoAod = { enabled ->
                                    if (enabled && !Settings.canDrawOverlays(this@MainActivity)) {
                                        pending = Pending.OVERLAY_FOR_AOD
                                        openOverlaySettings()
                                    } else {
                                        SettingsStore.setAutoAodOnCharge(this@MainActivity, enabled)
                                    }
                                },
                                onGrantOverlay = {
                                    pending = Pending.NONE
                                    openOverlaySettings()
                                },
                                onDashboardCards = { cards ->
                                    SettingsStore.setDashboardCards(
                                        this@MainActivity,
                                        DashboardLayout.encode(cards)
                                    )
                                },
                                onWidgetBlocks = { blocks ->
                                    SettingsStore.setWidgetBlocks(
                                        this@MainActivity,
                                        DashboardLayout.encode(blocks)
                                    )
                                },
                                onPickAodPhoto = {
                                    pickAodPhoto.launch("image/*")
                                },
                                onClearAodPhoto = {
                                    AodPhoto.clear(this@MainActivity)
                                    SettingsStore.save(
                                        this@MainActivity,
                                        SettingsStore.current(this@MainActivity)
                                            .copy(aodPhoto = "")
                                    )
                                },
                                onPreviewCharging = {
                                    // The app is in front, so a direct start works.
                                    startActivity(
                                        Intent(this@MainActivity, ChargingActivity::class.java)
                                    )
                                },
                                onPreviewAod = { openAod() },
                                onSettings = { next ->
                                    SettingsStore.save(this@MainActivity, next)
                                }
                            )

                            else -> SettingsScreen(
                                notificationsGranted = notificationsGranted,
                                overlayAllowed = overlayAllowed,
                                batteryExempt = batteryExempt,
                                running = running,
                                remindUnplug = settings.remindUnplug,
                                unplugLevel = settings.unplugLevel,
                                remindPlug = settings.remindPlug,
                                plugLevel = settings.plugLevel,
                                overheatAlert = settings.overheatAlert,
                                cpuTempLimit = settings.cpuTempLimit,
                                batteryTempLimit = settings.batteryTempLimit,
                                onNotifications = { openNotificationSettings() },
                                onOverlay = { openOverlaySettings() },
                                onBattery = { requestBatteryExemption() },
                                onRemindUnplug = {
                                    SettingsStore.setRemindUnplug(this@MainActivity, it)
                                },
                                onUnplugLevel = {
                                    SettingsStore.setUnplugLevel(this@MainActivity, it)
                                },
                                onRemindPlug = {
                                    SettingsStore.setRemindPlug(this@MainActivity, it)
                                },
                                onPlugLevel = {
                                    SettingsStore.setPlugLevel(this@MainActivity, it)
                                },
                                onOverheat = {
                                    SettingsStore.setOverheatAlert(this@MainActivity, it)
                                },
                                onCpuTempLimit = {
                                    SettingsStore.setCpuTempLimit(this@MainActivity, it)
                                },
                                onBatteryTempLimit = {
                                    SettingsStore.setBatteryTempLimit(this@MainActivity, it)
                                },
                                onOpenSensors = { sensorsScreen = true },
                                onCheckUpdates = { updateRequest++ }
                            )
                        }
                    }
                }

                update?.let { info ->
                    UpdateDialog(
                        info = info,
                        progress = if (updateDownloadId != null) updateProgress else null,
                        onDownload = {
                            updateProgress = 0f
                            updateDownloadId = ApkUpdater.download(
                                this@MainActivity,
                                info.apkUrl,
                                info.version
                            )
                        },
                        // While the file comes down, a tap just hides the dialog.
                        onDismiss = { update = null }
                    )
                }

                // The walkthrough is drawn full screen in the activity window,
                // not in a dialog: dialog windows get their own insets and a
                // button could end up outside the screen.
                if (!onboardingDone) {
                    OnboardingScreen(
                        notificationsGranted = notificationsGranted,
                        overlayAllowed = overlayAllowed,
                        batteryExempt = batteryExempt,
                        screenIntentAllowed = screenIntentAllowed,
                        onNotifications = {
                            requestNotifications
                                .launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        onOverlay = { openOverlaySettings() },
                        onBattery = { requestBatteryExemption() },
                        onScreenIntent = { openFullScreenIntentSettings() },
                        onFinish = {
                            SettingsStore.setOnboardingDone(this@MainActivity, true)
                            onboardingDone = true
                            // The user set everything up: start the service right
                            // away, so the AOD and the widget work from the start.
                            startMonitoring()
                        }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppVisible.isVisible = true
    }

    override fun onStop() {
        AppVisible.isVisible = false
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        permissionTick.intValue++
        when (pending) {
            Pending.NONE -> Unit

            Pending.OVERLAY_FOR_WIDGET -> {
                pending = Pending.NONE
                if (Settings.canDrawOverlays(this)) enableWidget()
            }

            Pending.OVERLAY_FOR_AOD -> {
                pending = Pending.NONE
                if (Settings.canDrawOverlays(this)) {
                    SettingsStore.setAutoAodOnCharge(this, true)
                } else {
                    Toast.makeText(this, R.string.overlay_permission_denied, Toast.LENGTH_SHORT)
                        .show()
                }
            }
        }
    }

    private fun startMonitoring() {
        if (hasNotificationPermission()) {
            MonitoringService.start(this)
        } else {
            startAfterPermission = true
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** The floating window shows the same numbers, so it cannot stay without the service. */
    private fun stopMonitoring() {
        MonitoringService.stop(this)
        if (SettingsStore.settings.value.floatingWidget) FloatingWidgetService.hide(this)
    }

    private fun enableWidget() {
        if (!Settings.canDrawOverlays(this)) {
            pending = Pending.OVERLAY_FOR_WIDGET
            openOverlaySettings()
            return
        }
        // The service turns the setting on only after the window is really shown.
        FloatingWidgetService.show(this)
    }

    private fun disableWidget() {
        FloatingWidgetService.hide(this)
    }

    private fun openAod() {
        if (hasNotificationPermission()) MonitoringService.start(this)
        startActivity(Intent(this, AodActivity::class.java))
    }

    private fun openOverlaySettings() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    /** Android 14 and newer: without this the screens cannot open in the background. */
    private fun openFullScreenIntentSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    /** Asks Android to keep the monitoring service alive in the background. */
    private fun requestBatteryExemption() {
        if (isBatteryExempt()) return

        val request = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(request)
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun isBatteryExempt(): Boolean =
        getSystemService(PowerManager::class.java)
            ?.isIgnoringBatteryOptimizations(packageName) == true

    private fun hasNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
}

private data class Tab(val iconRes: Int, val labelRes: Int)

private val tabs = listOf(
    Tab(R.drawable.ic_home, R.string.tab_home),
    Tab(R.drawable.ic_palette, R.string.tab_customization),
    Tab(R.drawable.ic_settings, R.string.tab_settings)
)

@Composable
private fun BottomBar(tab: Int, onSelect: (Int) -> Unit) {
    NavigationBar(containerColor = Color(0xFF0A0A0A), tonalElevation = 0.dp) {
        tabs.forEachIndexed { index, item ->
            NavigationBarItem(
                selected = tab == index,
                onClick = { onSelect(index) },
                icon = {
                    Icon(
                        painter = painterResource(item.iconRes),
                        contentDescription = null
                    )
                },
                label = {
                    Text(
                        text = stringResource(item.labelRes),
                        fontSize = 11.sp,
                        fontWeight = if (tab == index) FontWeight.Medium else FontWeight.Normal
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.Black,
                    selectedTextColor = AccentBattery,
                    indicatorColor = AccentBattery,
                    unselectedIconColor = TextMuted,
                    unselectedTextColor = TextMuted
                )
            )
        }
    }
}
