package com.noyume.systemmonitor

import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.service.ScreenLauncher
import com.noyume.systemmonitor.ui.AodScreen
import com.noyume.systemmonitor.ui.theme.NoYumeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * AOD screen. It is a normal Activity, so the system back gesture and the close
 * button always leave it. The screen stays on at the brightness from the settings,
 * and it closes at once when the phone screen goes off.
 *
 * The system bars are hidden: the screen is a full black canvas.
 */
class AodActivity : ComponentActivity() {

    /** The user brightness, kept for the return from picture-in-picture. */
    private var aodBrightness = MIN_BRIGHTNESS

    private var listening = false

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff()
                // A new screen-on session clears the "closed by the user" mark,
                // also when the service was killed and did not see the event.
                Intent.ACTION_SCREEN_ON -> closedByUser = false
            }
        }
    }

    /**
     * "AOD when the screen goes off": the screen comes back on with the AOD.
     * Otherwise the old rule works: close the dark screen with the phone screen.
     */
    private fun onScreenOff() {
        val settings = SettingsStore.settings.value
        if (settings.aodOnScreenOff) {
            // This event comes while the system still turns the screen off. A
            // wake at this moment is swallowed by that step, the screen stays
            // dark and the AOD shows only on the second try. So wait it out.
            lifecycleScope.launch {
                delay(SCREEN_OFF_GRACE_MS)
                Diag.log("AOD: экран погас, возврат AOD")
                wakeScreen()
                // This window can be in memory yet not on the screen: the user
                // unlocked the phone and another screen came on top. Then the AOD
                // must come back to the front, not stay behind the app.
                if (!isShowing && !isFinishing) {
                    // A screen start from the background needs "Поверх других окон".
                    // Without it only the full screen notification may do it.
                    if (Settings.canDrawOverlays(this@AodActivity)) {
                        val opened = runCatching {
                            startActivity(launchIntent(this@AodActivity))
                        }.isSuccess
                        Diag.log("AOD: возврат прямым запуском=${if (opened) "да" else "нет"}")
                    } else if (ScreenLauncher.allowed(this@AodActivity)) {
                        ScreenLauncher.open(
                            this@AodActivity,
                            AodActivity::class.java,
                            ScreenLauncher.ID_AOD,
                            getString(R.string.quick_aod)
                        )
                        Diag.log("AOD: возврат через полноэкранный вызов")
                    } else {
                        Diag.log("AOD: возврат невозможен, нет разрешений")
                    }
                } else {
                    Diag.log("AOD: окно еще впереди, запуск не нужен")
                }
            }
            return
        }
        if (settings.aodCloseOnScreenOff) finish()
    }

    /** Pulls the screen out of sleep at once. The lock lets it go by itself. */
    private fun wakeScreen() {
        val power = getSystemService(PowerManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val lock = power.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "noyume:aod"
        )
        // Long enough for the window to come back and take the keep-alive flag.
        runCatching { lock.acquire(4_000L) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The full screen notification did its job; its copy in the shade is not needed.
        ScreenLauncher.dismiss(this, ScreenLauncher.ID_AOD)
        // The receiver can open this screen without the app or the service running.
        SettingsStore.init(this)
        val settings = SettingsStore.current(this)
        aodBrightness = (settings.aodBrightness / 100f).coerceIn(MIN_BRIGHTNESS, 1f)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = aodBrightness }

        // The screen-off event decides: close the AOD or light it up again.
        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(
            this,
            screenOffReceiver,
            screenFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        listening = true
        isOpen = true
        // A screen opened by the user or by the charger works again.
        closedByUser = false

        Diag.log("AOD открыт")

        // The back gesture closes the screen for the user, not by itself.
        onBackPressedDispatcher.addCallback(this) {
            closedByUser = true
            finish()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            NoYumeTheme {
                AodScreen(
                    onClose = {
                        closedByUser = true
                        finish()
                    },
                    onPip = { enterPip() }
                )
            }
        }

        // On a charger the AOD stays as long as the cable sits in. Without it
        // the screen burns the battery, so it closes itself after the chosen
        // time — unless the user chose "never close". A screen-off event
        // restarts the count when the AOD comes back.
        val minutes = settings.aodMinutes.coerceIn(5, 30)
        val neverClose = settings.aodNeverClose
        if (!neverClose) {
            lifecycleScope.launch {
                while (true) {
                    if (!isPluggedIn()) {
                        delay(minutes * 60_000L)
                        if (!isPluggedIn() && !isFinishing) finish()
                        return@launch
                    }
                    delay(10_000L)
                }
            }
        }
    }

    /** True while the phone sits on a cable or a charging pad. */
    private fun isPluggedIn(): Boolean {
        val battery = runCatching {
            registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return false
        return battery.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    /** The dark AOD screen becomes a normal-brightness small window. */
    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        window.attributes = window.attributes.apply {
            screenBrightness = if (isInPictureInPictureMode) 1f else aodBrightness
        }
    }

    override fun onResume() {
        super.onResume()
        // The screen is really on top now: the screen-off trigger may start it
        // again after the next lock, and the user mark does not block it.
        isShowing = true
        closedByUser = false
    }

    override fun onPause() {
        isShowing = false
        super.onPause()
    }

    override fun onDestroy() {
        if (isOpen) Diag.log("AOD закрыт")
        isOpen = false
        isShowing = false
        if (listening) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            listening = false
        }
        super.onDestroy()
    }

    /** The AOD screen becomes a small window over other apps. */
    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) return
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(9, 16))
                    .build()
            )
        }
    }


    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowInsetsControllerCompat(window, window.decorView)
                .hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        /** Below this the window is invisible on most panels. */
        private const val MIN_BRIGHTNESS = 0.01f

        /** Time given to the system to finish its own screen-off step. */
        private const val SCREEN_OFF_GRACE_MS = 600L

        /** Page numbers of the AOD carousel, the same as in AodScreen. */
        const val PAGE_CLOCK = 0
        const val PAGE_CHARGING = 1
        const val PAGE_NETWORK = 2

        /** An AOD window exists in memory right now. */
        @Volatile
        var isOpen = false

        /** The AOD screen is on top of the screen right now. */
        @Volatile
        var isShowing = false

        /**
         * A screen start that brings the AOD to the front in its own task.
         * The app stays behind, so a finished AOD does not leave the app open.
         */
        fun launchIntent(context: Context): Intent =
            Intent(context, AodActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )

        /** The carousel page the AOD shows right now, for the speed loop. */
        @Volatile
        var currentPage: Int = PAGE_CLOCK

        /**
         * The user closed the AOD with a button. The screen-off trigger must not
         * open it again until the screen was turned on once more.
         */
        @Volatile
        var closedByUser = false
    }
}
