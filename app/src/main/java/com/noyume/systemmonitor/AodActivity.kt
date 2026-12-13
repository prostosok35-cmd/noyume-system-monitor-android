package com.noyume.systemmonitor

import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.ui.AodScreen
import com.noyume.systemmonitor.ui.theme.NoYumeTheme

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
            if (intent?.action == Intent.ACTION_SCREEN_OFF) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The receiver can open this screen without the app or the service running.
        SettingsStore.init(this)
        val settings = SettingsStore.current(this)
        aodBrightness = (settings.aodBrightness / 100f).coerceIn(MIN_BRIGHTNESS, 1f)

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = aodBrightness }

        // A dark screen in the background only drains the battery.
        if (settings.aodCloseOnScreenOff) {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            listening = true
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
                    onClose = { finish() },
                    onPip = { enterPip() }
                )
            }
        }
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

    override fun onDestroy() {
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

    private companion object {
        /** Below this the window is invisible on most panels. */
        const val MIN_BRIGHTNESS = 0.01f
    }
}
