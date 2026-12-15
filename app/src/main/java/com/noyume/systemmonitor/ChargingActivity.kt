package com.noyume.systemmonitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.service.ScreenLauncher
import com.noyume.systemmonitor.ui.ChargingAnimation
import com.noyume.systemmonitor.ui.theme.NoYumeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The charging animation over the current screen. It is a normal Activity with
 * a see-through window, so the back gesture and the close button always work.
 *
 * It never blocks the phone: it closes by itself after the chosen time, and at
 * once when the charger goes away or the screen turns off. During that time the
 * screen stays on, so the animation is not missed.
 */
class ChargingActivity : ComponentActivity() {

    private val stopReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_SCREEN_OFF -> close()
            }
        }
    }

    private var listening = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The full screen notification did its job; its copy in the shade is not needed.
        ScreenLauncher.dismiss(this, ScreenLauncher.ID_CHARGING)
        SettingsStore.init(this)
        val settings = SettingsStore.current(this)
        Diag.log("Анимация зарядки открыта")

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The animation must be seen: it turns the screen on and shows over the
        // lock screen, as the charging screen of the phone itself does.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        wakeScreen()
        enableEdgeToEdge()

        setContent {
            NoYumeTheme {
                ChargingAnimation(
                    theme = settings.chargingTheme,
                    showPercent = settings.chargingShowPercent,
                    showPower = settings.chargingShowPower,
                    showClock = settings.chargingShowClock,
                    closeOnTap = settings.chargingClose == CLOSE_TAP,
                    closeOnDoubleTap = settings.chargingClose == CLOSE_DOUBLE_TAP,
                    onClose = { close() }
                )
            }
        }

        // The time is a hard limit for every close mode except "never":
        // then the animation stays until the cable goes out or a tap closes it.
        if (settings.chargingClose != CLOSE_NEVER) {
            lifecycleScope.launch {
                delay(settings.chargingSeconds.coerceIn(3, 15) * 1_000L)
                // The user may want the calm AOD after the bright animation.
                if (settings.chargingToAod) {
                    runCatching {
                        startActivity(Intent(this@ChargingActivity, AodActivity::class.java))
                    }
                }
                close()
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        ContextCompat.registerReceiver(
            this,
            stopReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        listening = true
    }

    /** Lifts the screen out of sleep at once. The lock lets it go by itself. */
    private fun wakeScreen() {
        val power = getSystemService(PowerManager::class.java) ?: return
        @Suppress("DEPRECATION")
        val lock = power.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "noyume:charging"
        )
        runCatching { lock.acquire(2_000L) }
    }

    private fun close() {
        if (isFinishing) return
        Diag.log("Анимация зарядки закрыта")
        finish()
    }

    override fun onDestroy() {
        if (listening) {
            runCatching { unregisterReceiver(stopReceiver) }
            listening = false
        }
        super.onDestroy()
    }

    companion object {
        // The numbers are saved in the settings, so they keep their first values.
        const val CLOSE_AUTO = 0
        const val CLOSE_TAP = 1
        const val CLOSE_BUTTON = 2
        const val CLOSE_DOUBLE_TAP = 3

        /** The animation stays on the screen until the cable goes out or a tap closes it. */
        const val CLOSE_NEVER = 4
    }
}
