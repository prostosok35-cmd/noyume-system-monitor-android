package com.noyume.systemmonitor.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.monitor.BatteryMonitor
import com.noyume.systemmonitor.monitor.BatteryStatus
import com.noyume.systemmonitor.monitor.Formats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** The theme number of the minimum style, saved in the settings. */
private const val MINIMAL_THEME = 5

/**
 * Charging screen shown over the current screen when the cable goes in.
 *
 * The three themes are ours: pulse, ring and wave. Each theme has a calm look
 * when the phone is not charging (full battery or unplugged) and a moving one
 * while the power flows. The numbers are real readings, not decoration.
 */
@Composable
fun ChargingAnimation(
    theme: Int,
    showPercent: Boolean,
    showPower: Boolean,
    showClock: Boolean,
    closeOnTap: Boolean,
    closeOnDoubleTap: Boolean,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    // Reading the battery here too keeps the screen honest without the service.
    val battery by produceState<BatteryStatus?>(initialValue = null) {
        while (true) {
            value = withContext(Dispatchers.IO) {
                runCatching { BatteryMonitor.read(context) }.getOrNull()
            }
            delay(1_000L)
        }
    }
    val charging = battery?.isCharging == true
    val fraction = ((battery?.levelPercent ?: 0) / 100f).coerceIn(0f, 1f)
    val currentMa = battery?.currentAmperes?.let { (it * 1000f).toInt() }
    val signedCurrent = currentMa?.let { if (charging) it else -it }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF0000000))
            // A tap closes only when the user chose that way to close.
            // A double tap cannot happen by accident, so it is its own choice too.
            .pointerInput(closeOnTap, closeOnDoubleTap) {
                if (closeOnTap || closeOnDoubleTap) {
                    detectTapGestures(
                        onTap = { if (closeOnTap) onClose() },
                        onDoubleTap = { if (closeOnDoubleTap) onClose() }
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (showClock) {
            Clock(modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp))
        }

        // The theme art with the gauge inside it: one composition instead of
        // a halo behind a separate full-width block, so the needle never
        // crosses the drawing. The power value sits under the needle.
        Column(
            modifier = Modifier.padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChargingDial(
                theme = theme,
                fraction = fraction,
                charging = charging,
                currentMilliAmps = signedCurrent,
                showPower = showPower,
                powerWatts = battery?.powerWatts
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.charging_title),
                color = TextMuted,
                fontSize = 12.sp,
                letterSpacing = 3.sp
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (showPercent) {
                Text(
                    text = levelWord(battery?.levelFraction ?: battery?.levelPercent?.toDouble()),
                    color = Color.White,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Light
                )
            }
            Text(
                text = when {
                    battery == null -> stringResource(R.string.value_unknown)
                    charging -> stringResource(R.string.battery_charging)
                    battery?.levelPercent == 100 -> stringResource(R.string.charging_full)
                    else -> stringResource(R.string.charging_unplugged)
                },
                color = TextMuted,
                fontSize = 12.sp
            )
        }

        // The way out is always on the screen, whatever the close mode is.
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.charging_close),
                tint = TextMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun Clock(modifier: Modifier = Modifier) {
    val time by produceState(initialValue = now()) {
        while (true) {
            value = now()
            delay(20_000L)
        }
    }
    Text(
        text = time,
        color = Color.White.copy(alpha = 0.85f),
        fontSize = 15.sp,
        fontWeight = FontWeight.Light,
        modifier = modifier
    )
}

private fun now(): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

@Composable
private fun ChargingChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light)
    }
}

/**
 * One composition: the theme art as the dial, the gauge with its needle inside
 * it, and the live power value under the needle. Nothing overlaps: the gauge
 * sits in the middle of the circle, the power sits between the needle and the
 * bottom edge of the art.
 */
@Composable
private fun ChargingDial(
    theme: Int,
    fraction: Float,
    charging: Boolean,
    currentMilliAmps: Int?,
    showPower: Boolean,
    powerWatts: Float?
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            ChargingArt(
                theme = theme,
                fraction = fraction,
                charging = charging,
                modifier = Modifier.size(280.dp)
            )
            BatteryGauge(
                currentMilliAmps = currentMilliAmps,
                charging = charging,
                modifier = Modifier
                    .offset(y = (-14).dp)
                    .size(210.dp),
                showScale = false
            )
        }
        if (showPower) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                ChargingChip(
                    label = stringResource(R.string.label_current),
                    value = currentMilliAmps
                        ?.let { stringResource(R.string.battery_current, abs(it)) }
                        ?: stringResource(R.string.value_unknown)
                )
                ChargingChip(
                    label = stringResource(R.string.label_power),
                    value = powerWatts
                        ?.let {
                            stringResource(R.string.battery_power, Formats.decimal(it.toDouble(), 2))
                        }
                        ?: stringResource(R.string.value_unknown)
                )
            }
        }
    }
}

/**
 * The art of one theme. Motion only while the phone really charges.
 *
 * [passes] draws the same art several times on top of itself. The themes are
 * made of faint layers for a bright screen; on the dark AOD a single pass is
 * nearly invisible, so the AOD asks for more passes instead of brighter colors.
 */
@Composable
fun ChargingArt(
    theme: Int,
    fraction: Float,
    charging: Boolean,
    modifier: Modifier = Modifier,
    passes: Int = 1
) {
    val transition = rememberInfiniteTransition(label = "charging")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (charging) 1_800 else 5_000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = modifier) {
        repeat(passes.coerceAtLeast(1)) {
            drawChargingTheme(theme, fraction, charging, phase)
        }
    }
}

/** Still picture of one theme with the gauge inside, as the real screen shows. */
@Composable
fun ChargingThemePreview(theme: Int, modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawChargingTheme(theme, 0.65f, false, 0.35f)
        }
        BatteryGauge(
            currentMilliAmps = 1800,
            charging = true,
            modifier = Modifier
                .offset(y = (-3).dp)
                .fillMaxSize(0.72f),
            showScale = false
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChargingTheme(
    theme: Int,
    fraction: Float,
    charging: Boolean,
    phase: Float
) {
    when (theme) {
        1 -> drawRingTheme(fraction, phase)
        2 -> drawWaveTheme(fraction, phase)
        3 -> drawTurboTheme(phase, charging)
        4 -> drawFlowTheme(phase, charging)
        5 -> drawMinimalTheme()
        else -> drawPulseTheme(phase, charging)
    }
}

/** Theme 0: a soft halo that breathes while the power flows. */
private fun DrawScope.drawPulseTheme(phase: Float, charging: Boolean) {
    val base = size.minDimension / 2f
    val halo = base * (0.75f + 0.22f * if (charging) phase else 0.55f)

    drawCircle(color = AccentBattery.copy(alpha = 0.05f), radius = halo)
    drawCircle(
        color = AccentBattery.copy(alpha = 0.22f),
        radius = base * 0.86f,
        style = Stroke(width = 1.dp.toPx())
    )
    drawCircle(
        color = AccentBattery.copy(alpha = 0.10f),
        radius = base * 0.72f
    )
}

/** Theme 3: bright sparks that fly to the center, like a turbo charge. */
private fun DrawScope.drawTurboTheme(phase: Float, charging: Boolean) {
    val base = size.minDimension / 2f
    drawCircle(color = AccentBattery.copy(alpha = 0.05f), radius = base * 0.95f)

    val count = 18
    repeat(count) { index ->
        val step = (phase + index * 0.055f) % 1f
        val radius = base * (1f - step * 0.92f)
        val angle = Math.toRadians((index * 360f / count).toDouble())
        val alpha = ((1f - step) * if (charging) 0.85f else 0.20f).coerceIn(0f, 1f)
        drawCircle(
            color = AccentBattery.copy(alpha = alpha),
            radius = (1.5f + (1f - step) * 2.5f).dp.toPx(),
            center = Offset(
                x = center.x + (radius * cos(angle)).toFloat(),
                y = center.y + (radius * sin(angle)).toFloat()
            )
        )
    }
}

/** Theme 4: soft rings that grow from the edge of the art, like edge lighting. */
private fun DrawScope.drawFlowTheme(phase: Float, charging: Boolean) {
    val base = size.minDimension / 2f
    val strength = if (charging) 1f else 0.3f

    repeat(3) { index ->
        val step = (phase + index / 3f) % 1f
        val radius = base * (0.42f + 0.58f * step)
        drawCircle(
            color = AccentBattery.copy(alpha = (0.35f * (1f - step) * strength).coerceIn(0f, 1f)),
            radius = radius,
            style = Stroke(width = 2.dp.toPx())
        )
    }

    drawCircle(
        color = AccentBattery.copy(alpha = 0.20f * strength),
        radius = base * 0.86f,
        style = Stroke(width = 1.dp.toPx())
    )
}

/** Theme 5: no art, only the numbers on a calm dark circle. */
private fun DrawScope.drawMinimalTheme() {
    drawCircle(color = Color(0xFF111111), radius = size.minDimension / 2f)
}

/** Theme 1: a progress ring with a dot that runs along the edge. */
private fun DrawScope.drawRingTheme(fraction: Float, phase: Float) {
    val stroke = 10.dp.toPx()
    val rect = Rect(stroke / 2f, stroke / 2f, size.width - stroke / 2f, size.height - stroke / 2f)
    val arcSize = Size(rect.width, rect.height)

    drawArc(
        color = Color(0xFF1C1C1C),
        startAngle = -90f,
        sweepAngle = 360f,
        useCenter = false,
        topLeft = rect.topLeft,
        size = arcSize,
        style = Stroke(width = stroke, cap = StrokeCap.Round)
    )
    drawArc(
        color = AccentBattery,
        startAngle = -90f,
        sweepAngle = 360f * fraction,
        useCenter = false,
        topLeft = rect.topLeft,
        size = arcSize,
        style = Stroke(width = stroke, cap = StrokeCap.Round)
    )

    // The dot rides on the same circle as the arc, so it never leaves the ring.
    val angle = Math.toRadians((-90f + 360f * phase).toDouble())
    val radius = rect.width / 2f
    drawCircle(
        color = AccentBattery.copy(alpha = 0.85f),
        radius = 4.dp.toPx(),
        center = Offset(
            x = center.x + (radius * cos(angle)).toFloat(),
            y = center.y + (radius * sin(angle)).toFloat()
        )
    )
}

/** Theme 2: the battery fills like a glass, with a slow wave on top. */
private fun DrawScope.drawWaveTheme(fraction: Float, phase: Float) {
    val radius = size.minDimension / 2f
    val circle = Path().apply {
        addOval(Rect(center, radius))
    }

    drawCircle(
        color = AccentBattery.copy(alpha = 0.18f),
        radius = radius,
        style = Stroke(width = 2.dp.toPx())
    )

    clipPath(circle) {
        val level = size.height - size.height * fraction
        val amplitude = size.height * 0.03f
        val wave = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, level)
            var x = 0f
            while (x <= size.width) {
                val y = level + sin((x / size.width * 2f * Math.PI + phase * 2f * Math.PI)).toFloat() * amplitude
                lineTo(x, y)
                x += size.width / 48f
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path = wave, color = AccentBattery.copy(alpha = 0.30f))
        drawPath(
            path = wave,
            color = AccentBattery.copy(alpha = 0.9f),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
