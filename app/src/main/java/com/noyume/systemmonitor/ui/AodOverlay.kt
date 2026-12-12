package com.noyume.systemmonitor.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.MonitorState
import com.noyume.systemmonitor.monitor.NetworkType
import kotlinx.coroutines.delay
import java.util.Date

private val ColorBattery = Color(0xFF00FFCC)
private val ColorCpu = Color(0xFFFF00FF)
private val ColorNetwork = Color(0xFF00C8FF)
private val ColorSecondary = Color(0xFF8A8A8A)
private val ColorDim = Color(0xFF4A4A4A)

@Composable
fun AodOverlayScreen(onLongPress: () -> Unit) {
    val snapshot by MonitorState.snapshot.collectAsState()
    val time by produceState(formatTime()) {
        while (true) {
            value = formatTime()
            delay(1000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(onLongPress = { onLongPress() })
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // All sizes follow the screen, so the text never gets cut off.
            val scale = minOf(maxWidth.value / 360f, maxHeight.value / 640f)
                .coerceIn(0.62f, 1.45f)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding((20 * scale).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(
                    (14 * scale).dp,
                    Alignment.CenterVertically
                )
            ) {
                RunningIndicator(scale)

                Text(
                    text = time,
                    color = Color.White,
                    fontSize = (96 * scale).sp,
                    fontWeight = FontWeight.Thin,
                    maxLines = 1,
                    softWrap = false
                )

                Box(
                    modifier = Modifier
                        .width((48 * scale).dp)
                        .height(1.dp)
                        .background(Color(0x33FFFFFF))
                )

                BatteryRow(snapshot, scale)
                CpuRow(snapshot, scale)
                NetworkRow(snapshot, scale)

                Text(
                    text = stringResource(R.string.overlay_long_press_hint),
                    color = ColorDim,
                    fontSize = (11 * scale).sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/** Pulsing dot and the "monitoring" label. */
@Composable
private fun RunningIndicator(scale: Float) {
    val transition = rememberInfiniteTransition(label = "monitoring")
    val alpha by transition.animateFloat(
        initialValue = 0.2f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "alpha"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)
    ) {
        Box(
            modifier = Modifier
                .size((6 * scale).dp)
                .graphicsLayer { this.alpha = alpha }
                .background(ColorBattery, CircleShape)
        )
        Text(
            text = stringResource(R.string.overlay_monitoring),
            color = ColorDim,
            fontSize = (10 * scale).sp,
            letterSpacing = (3 * scale).sp
        )
    }
}

@Composable
private fun BatteryRow(snapshot: MonitorSnapshot, scale: Float) {
    val status = snapshot.battery
    val unknown = stringResource(R.string.value_unknown)

    val primary = status?.levelPercent?.let { "$it%" } ?: unknown
    val details = listOfNotNull(
        status?.currentAmperes?.let {
            getString(R.string.battery_current, (it * 1000f).toInt())
        },
        status?.temperatureCelsius?.let {
            getString(R.string.battery_temperature, Formats.decimal(it.toDouble(), 1))
        },
        if (status?.isCharging == true) getString(R.string.battery_charging) else null
    ).joinToString(" · ").ifEmpty { unknown }

    MetricRow(R.drawable.ic_battery, ColorBattery, primary, details, scale)
}

@Composable
private fun CpuRow(snapshot: MonitorSnapshot, scale: Float) {
    val cpu = snapshot.cpu
    val unknown = stringResource(R.string.value_unknown)

    val primary = cpu?.temperatureCelsius
        ?.let { getString(R.string.cpu_temperature, Formats.decimal(it.toDouble(), 1)) }
        ?: unknown

    val details = listOfNotNull(
        cpu?.loadPercent?.let {
            getString(R.string.cpu_load, it.toInt().coerceIn(0, 100))
        },
        cpu?.averageFrequencyMhz?.let { mhz ->
            if (mhz >= 1000) {
                getString(R.string.cpu_frequency_ghz, Formats.decimal(mhz / 1000.0, 2))
            } else {
                getString(R.string.cpu_frequency_mhz, mhz)
            }
        }
    ).joinToString(" · ").ifEmpty { unknown }

    MetricRow(R.drawable.ic_cpu, ColorCpu, primary, details, scale)
}

@Composable
private fun NetworkRow(snapshot: MonitorSnapshot, scale: Float) {
    val unknown = stringResource(R.string.value_unknown)
    val speed = snapshot.speed

    val primary = when {
        snapshot.speedTestRunning -> stringResource(R.string.overlay_speed_testing)
        speed == null || !speed.hasSpeed -> unknown
        else -> {
            val down = speed.downloadMbps?.let { "↓ ${Formats.mbps(it)}" } ?: "↓ $unknown"
            val up = speed.uploadMbps?.let { "↑ ${Formats.mbps(it)}" } ?: "↑ $unknown"
            "$down  $up"
        }
    }

    val (icon, network) = when (snapshot.networkType) {
        NetworkType.WIFI -> R.drawable.ic_network to stringResource(R.string.network_wifi)
        NetworkType.MOBILE -> R.drawable.ic_mobile to stringResource(R.string.network_mobile)
        NetworkType.NONE -> R.drawable.ic_network to stringResource(R.string.network_none)
    }
    val ping = speed?.pingMs
        ?.let { getString(R.string.ping_value, it) }
        ?: unknown
    val details = "${stringResource(R.string.overlay_speed_units)} · $ping · $network"

    MetricRow(icon, ColorNetwork, primary, details, scale)
}

/** One metric line: icon, big value, small details under it. */
@Composable
private fun MetricRow(
    iconRes: Int,
    accent: Color,
    primary: String,
    details: String,
    scale: Float
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((10 * scale).dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size((22 * scale).dp)
        )
        Column {
            Text(
                text = primary,
                color = accent,
                fontSize = (26 * scale).sp,
                fontWeight = FontWeight.Light,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = details,
                color = ColorSecondary,
                fontSize = (12 * scale).sp
            )
        }
    }
}

@Composable
private fun getString(resId: Int, vararg args: Any): String {
    return LocalContext.current.getString(resId, *args)
}

private fun formatTime(): String = DateFormat.format("HH:mm", Date()).toString()
