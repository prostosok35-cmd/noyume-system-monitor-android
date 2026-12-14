package com.noyume.systemmonitor.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.noyume.systemmonitor.MainActivity
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.ui.FloatingWidget
import com.noyume.systemmonitor.ui.theme.NoYumeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Small movable window with three numbers and a close button.
 * It is not full screen and it does not take the input focus,
 * so the phone stays usable while it is shown.
 *
 * While the window is on the screen the service runs in the foreground with a
 * quiet notification. Without it Android kills the window when the user closes
 * the app or swipes it out of the recent apps; with it the window stays.
 */
class FloatingWidgetService : Service(), LifecycleOwner, SavedStateRegistryOwner {

    /** Watches the settings, so a new style or click-through applies at once. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    private var windowManager: WindowManager? = null
    private var widgetView: ComposeView? = null
    private lateinit var params: WindowManager.LayoutParams

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        SettingsStore.init(this)
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_HIDE) {
            close()
            return START_NOT_STICKY
        }
        if (widgetView == null) show()
        return START_STICKY
    }

    private fun show() {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        // The foreground notification keeps the window alive after the app
        // is closed or swiped out of the recent apps.
        startForegroundQuiet()

        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // No focus: the rest of the screen keeps working. Click-through adds no touch.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or clickThroughFlag(),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (screenSize().x - dp(216)).coerceAtLeast(dp(8))
            y = dp(96)
        }

        val view = ComposeView(this).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed
            )
            setViewTreeLifecycleOwner(this@FloatingWidgetService)
            setViewTreeSavedStateRegistryOwner(this@FloatingWidgetService)
            setContent {
                NoYumeTheme {
                    FloatingWidget(
                        onClose = { close() },
                        onOpenApp = { openApp() },
                        onDrag = { dx, dy -> moveBy(dx.toInt(), dy.toInt()) }
                    )
                }
            }
        }

        try {
            wm.addView(view, params)
        } catch (_: Exception) {
            stopSelf()
            return
        }

        windowManager = wm
        widgetView = view

        // Click-through can be switched on from the app while the window is open.
        scope.launch {
            SettingsStore.settings.collect { applyFlags(it.widgetClickThrough) }
        }

        // The switch shows the real state only after the window is up.
        SettingsStore.setFloatingWidget(this, true)

        // The window needs live numbers, so monitoring must run.
        MonitoringService.start(this)
    }

    private fun clickThroughFlag(): Int =
        if (SettingsStore.current(this).widgetClickThrough) {
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            0
        }

    /** Turns touch on or off without taking the window down. */
    private fun applyFlags(clickThrough: Boolean) {
        val wm = windowManager ?: return
        val view = widgetView ?: return
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (clickThrough) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        if (flags == params.flags) return
        params.flags = flags
        try {
            wm.updateViewLayout(view, params)
        } catch (_: Exception) {
            // The window is already gone.
        }
    }

    /** The user moves the window. Keep it fully on the screen, also after a rotation. */
    private fun moveBy(dx: Int, dy: Int) {
        val wm = windowManager ?: return
        val view = widgetView ?: return
        val screen = screenSize()
        val width = if (view.width > 0) view.width else dp(200)
        val height = if (view.height > 0) view.height else dp(52)

        params.x = (params.x + dx).coerceIn(0, (screen.x - width).coerceAtLeast(0))
        params.y = (params.y + dy).coerceIn(0, (screen.y - height).coerceAtLeast(0))

        try {
            wm.updateViewLayout(view, params)
        } catch (_: Exception) {
            // The window is already gone.
        }
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            // Some launchers block this. The notification still opens the app.
        }
    }

    private fun close() {
        removeWindow()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Quiet notification that keeps the window alive in the background. */
    private fun startForegroundQuiet() {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(
                WIDGET_CHANNEL,
                getString(R.string.widget_notif_channel),
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setSound(null, null)
                setShowBadge(false)
            }
        )
        val notification = NotificationCompat.Builder(this, WIDGET_CHANNEL)
            .setContentTitle(getString(R.string.widget_notif_title))
            .setContentText(getString(R.string.widget_notif_text))
            .setSmallIcon(R.drawable.ic_widget)
            .setOngoing(true)
            .setShowWhen(false)
            .setSilent(true)
            .setContentIntent(openAppPendingIntent())
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, WIDGET_NOTIFICATION_ID, notification, type)
        } catch (_: Exception) {
            // The system refused the foreground service; the window would die
            // anyway, so the service stops itself.
            stopSelf()
        }
    }

    private fun openAppPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    override fun onDestroy() {
        // The window is gone, so the switch must show "off" as well.
        SettingsStore.setFloatingWidget(this, false)
        scope.cancel()
        removeWindow()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    private fun removeWindow() {
        widgetView?.let { view ->
            try {
                windowManager?.removeView(view)
            } catch (_: Exception) {
                // The window can be already removed.
            }
        }
        widgetView = null
        windowManager = null
    }

    private fun screenSize(): Point {
        val metrics = resources.displayMetrics
        return Point(metrics.widthPixels, metrics.heightPixels)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val ACTION_SHOW = "com.noyume.systemmonitor.action.SHOW_WIDGET"
        private const val ACTION_HIDE = "com.noyume.systemmonitor.action.HIDE_WIDGET"
        private const val WIDGET_CHANNEL = "noyume_widget"
        private const val WIDGET_NOTIFICATION_ID = 2103

        fun show(context: Context) {
            context.startService(
                Intent(context, FloatingWidgetService::class.java).setAction(ACTION_SHOW)
            )
        }

        fun hide(context: Context) {
            context.startService(
                Intent(context, FloatingWidgetService::class.java).setAction(ACTION_HIDE)
            )
        }
    }
}
