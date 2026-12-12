package com.noyume.systemmonitor

import android.Manifest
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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.noyume.systemmonitor.service.OverlayService
import com.noyume.systemmonitor.ui.MainScreen
import com.noyume.systemmonitor.ui.UpdateDialog
import com.noyume.systemmonitor.ui.theme.NoYumeTheme
import com.noyume.systemmonitor.update.ApkUpdater
import com.noyume.systemmonitor.update.UpdateChecker
import com.noyume.systemmonitor.update.UpdateInfo

class MainActivity : ComponentActivity() {

    /** The system screen the user is in, so the app knows what to do when it returns. */
    private enum class Waiting { NONE, OVERLAY_PERMISSION, BATTERY_EXEMPTION }

    private var waiting = Waiting.NONE

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            continueStartFlow()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hideSystemBars()

        setContent {
            NoYumeTheme {
                var update by remember { mutableStateOf<UpdateInfo?>(null) }
                val activity = this

                LaunchedEffect(Unit) {
                    update = UpdateChecker.check(BuildConfig.VERSION_NAME)
                }

                Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                    MainScreen(onStartMonitoring = { startFlow() })
                }

                update?.let { info ->
                    UpdateDialog(
                        info = info,
                        onDownload = {
                            ApkUpdater.download(activity, info.apkUrl)
                            update = null
                        },
                        onDismiss = { update = null }
                    )
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        when (waiting) {
            Waiting.NONE -> Unit

            Waiting.OVERLAY_PERMISSION -> {
                waiting = Waiting.NONE
                if (Settings.canDrawOverlays(this)) {
                    continueStartFlow()
                } else {
                    Toast.makeText(
                        this,
                        R.string.overlay_permission_denied,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }

            Waiting.BATTERY_EXEMPTION -> {
                waiting = Waiting.NONE
                // Start anyway: the user may choose to keep the optimization on.
                OverlayService.show(this)
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    /**
     * Step 1: ask for notifications on Android 13+.
     * Step 2: ask for the overlay permission.
     * Step 3: ask to skip battery optimization.
     * Step 4: show the overlay. The overlay starts the service only after it is visible.
     */
    private fun startFlow() {
        val needsNotificationPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED

        if (needsNotificationPermission) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            continueStartFlow()
        }
    }

    private fun continueStartFlow() {
        if (!Settings.canDrawOverlays(this)) {
            waiting = Waiting.OVERLAY_PERMISSION
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        requestBatteryExemption()
    }

    /**
     * Asks Android to keep the app out of battery optimization, so the service is not killed.
     * The overlay starts when the user comes back from the system screen.
     */
    private fun requestBatteryExemption() {
        val powerManager = getSystemService(PowerManager::class.java)
        if (powerManager?.isIgnoringBatteryOptimizations(packageName) == true) {
            OverlayService.show(this)
            return
        }

        waiting = Waiting.BATTERY_EXEMPTION
        val request = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName")
        )

        try {
            startActivity(request)
        } catch (_: ActivityNotFoundException) {
            // Some devices do not show the dialog. Open the full list instead.
            try {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                waiting = Waiting.NONE
                OverlayService.show(this)
            }
        }
    }
}
