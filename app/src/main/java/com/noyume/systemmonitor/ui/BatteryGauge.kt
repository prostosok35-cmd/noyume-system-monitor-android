package com.noyume.systemmonitor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.monitor.Formats
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Colour of the discharge side of the gauge. */
val AccentDrain = Color(0xFFFF5464)

private const val START_ANGLE = 160f
private const val SWEEP_ANGLE = 220f

/**
 * Gauge of the battery current: discharge on the red side, charge on the accent side.
 * The needle points at the live value, so a fast charger and a slow one look different
 * at a glance, without reading any number.
 */
@Composable
fun BatteryGauge(
    currentMilliAmps: Int?,
    charging: Boolean,
    modifier: Modifier = Modifier,
    scaleMilliAmps: Int = gaugeScale(currentMilliAmps),
    showScale: Boolean = true,
    dim: Boolean = false,
    accent: Color = AccentBattery
) {
    val top = scaleMilliAmps.coerceAtLeast(200)
    // The sign comes from the charging state, not from the driver.
    val signed = currentMilliAmps?.let { value -> if (charging) abs(value) else -abs(value) } ?: 0
    val fraction = (signed.toFloat() / top).coerceIn(-1f, 1f)
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        color = if (dim) Color(0xFF6E6E6E) else TextMuted,
        fontSize = 9.sp
    )
    val strength = if (dim) 0.55f else 1f

    Canvas(modifier = modifier) {
        val radius = minOf(size.width / 1.9f, size.height / 1.36f)
        if (radius <= 0f) return@Canvas
        val hub = Offset(size.width / 2f, size.height - radius * 0.34f)
        val stroke = (radius * 0.13f).coerceIn(5.dp.toPx(), 22.dp.toPx())
        val topLeft = Offset(hub.x - radius, hub.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        fun angleOf(value: Float): Float =
            START_ANGLE + SWEEP_ANGLE * ((value + 1f) / 2f)

        // The two halves of the scale: discharge on the left, charge on the right.
        drawArc(
            color = AccentDrain.copy(alpha = 0.30f * strength),
            startAngle = START_ANGLE,
            sweepAngle = SWEEP_ANGLE / 2f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )
        drawArc(
            color = accent.copy(alpha = 0.30f * strength),
            startAngle = START_ANGLE + SWEEP_ANGLE / 2f,
            sweepAngle = SWEEP_ANGLE / 2f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round)
        )

        // The filled part goes from the zero point to the needle.
        if (abs(fraction) > 0.01f) {
            drawArc(
                color = (if (fraction < 0f) AccentDrain else accent).copy(alpha = strength),
                startAngle = if (fraction < 0f) angleOf(fraction) else angleOf(0f),
                sweepAngle = abs(fraction) * SWEEP_ANGLE / 2f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }

        // Ticks and numbers inside the arc.
        if (showScale) {
            val tickOuter = radius - stroke - 4.dp.toPx()
            val tickInner = tickOuter - 6.dp.toPx()
            for (step in 0..10) {
                val value = -1f + step * 0.2f
                val angle = Math.toRadians(angleOf(value).toDouble())
                val long = step % 5 == 0
                drawLine(
                    color = Color(0xFF3A3A3A),
                    start = Offset(
                        x = hub.x + (tickInner * cos(angle)).toFloat(),
                        y = hub.y + (tickInner * sin(angle)).toFloat()
                    ),
                    end = Offset(
                        x = hub.x + ((if (long) tickOuter else tickInner + 2.dp.toPx()) * cos(angle)).toFloat(),
                        y = hub.y + ((if (long) tickOuter else tickInner + 2.dp.toPx()) * sin(angle)).toFloat()
                    ),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val labelRadius = radius - stroke - 16.dp.toPx()
            for (step in listOf(0, 5, 10)) {
                val value = -1f + step * 0.2f
                val label = scaleLabel((top * value).toInt())
                val layout = measurer.measure(label, labelStyle)
                val angle = Math.toRadians(angleOf(value).toDouble())
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(
                        x = hub.x + (labelRadius * cos(angle)).toFloat() - layout.size.width / 2f,
                        y = hub.y + (labelRadius * sin(angle)).toFloat() - layout.size.height / 2f
                    )
                )
            }
        }

        // The needle and its hub.
        val needle = Math.toRadians(angleOf(fraction).toDouble())
        val needleLength = radius - stroke - 10.dp.toPx()
        drawLine(
            color = Color.White.copy(alpha = strength),
            start = hub,
            end = Offset(
                x = hub.x + (needleLength * cos(needle)).toFloat(),
                y = hub.y + (needleLength * sin(needle)).toFloat()
            ),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(color = Color.White.copy(alpha = strength), radius = 6.dp.toPx(), center = hub)
        drawCircle(
            color = (if (fraction < 0f) AccentDrain else accent).copy(alpha = strength),
            radius = 3.dp.toPx(),
            center = hub
        )
    }
}

/** Gauge with the live value under it: what the charge screens show. */
@Composable
fun BatteryGaugeBlock(
    currentMilliAmps: Int?,
    charging: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 168.dp,
    dim: Boolean = false,
    showZones: Boolean = true
) {
    val value = currentMilliAmps?.let { "${if (charging) "+" else "−"}${abs(it)}" }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        BatteryGauge(
            currentMilliAmps = currentMilliAmps,
            charging = charging,
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            dim = dim
        )
        if (showZones) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.gauge_discharge),
                    color = if (dim) Color(0xFF5C5C5C) else AccentDrain,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.gauge_flow),
                    color = if (dim) Color(0xFF5C5C5C) else TextMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = stringResource(R.string.gauge_charge),
                    color = if (dim) Color(0xFF5C5C5C) else AccentBattery,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        if (value != null) {
            Text(
                text = stringResource(R.string.gauge_current_value, value),
                color = if (dim) Color(0xFFB0B0B0) else Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light
            )
        }
    }
}

/** Top of the scale: the live current with a little room above it. */
fun gaugeScale(currentMilliAmps: Int?): Int {
    val wanted = (abs(currentMilliAmps ?: 0) * 1.3).toInt()
    val steps = intArrayOf(1000, 1500, 2000, 3000, 4000, 5000, 6000, 8000, 10_000, 12_000, 16_000, 20_000)
    return steps.firstOrNull { it >= wanted } ?: 20_000
}

/** "−2k", "−900", "1,5k": short scale numbers for the small gauge. */
private fun scaleLabel(value: Int): String {
    val size = abs(value)
    val word = when {
        size < 1000 -> size.toString()
        size % 1000 == 0 -> "${size / 1000}k"
        else -> Formats.decimal(size / 1000.0, 1).replace('.', ',') + "k"
    }
    return if (value < 0) "−$word" else word
}
