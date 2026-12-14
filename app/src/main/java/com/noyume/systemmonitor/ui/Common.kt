package com.noyume.systemmonitor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.compose.ui.res.stringResource
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.PlugType
import com.noyume.systemmonitor.monitor.SpeedClass

val AccentBattery = Color(0xFF00FFCC)
val AccentCpu = Color(0xFFFF00FF)
val AccentNetwork = Color(0xFF00C8FF)

val CardBackground = Color(0xFF111111)
val CardBorder = Color(0xFF1F1F1F)
val ChipBackground = Color(0xFF191919)
val TextMain = Color(0xFFEDEDED)
val TextMuted = Color(0xFF8A8A8A)
val ScreenBackground = Color(0xFF000000)

/** Charge level with one tenth of a percent: "45,4". */
fun levelTenths(level: Double?): String? =
    level?.let { Formats.decimal(it, 1).replace('.', ',') }

/** Charge level with tenths and the percent sign, or a dash. */
@Composable
fun levelWord(level: Double?): String =
    levelTenths(level)?.let { stringResource(R.string.battery_level_decimal, it) }
        ?: stringResource(R.string.value_unknown)

/** Reads "#RRGGBB" from the settings. A broken value falls back to [fallback]. */
fun colorFromHex(value: String, fallback: Color = AccentBattery): Color {
    val hex = value.removePrefix("#")
    if (hex.length != 6) return fallback
    val number = hex.toLongOrNull(16) ?: return fallback
    return Color(0xFF000000 or number)
}

/** One cell of a theme picker: a small still picture and its name. */
class PreviewOption(val label: String, val content: @Composable () -> Unit)

/**
 * Theme picker with pictures instead of bare names: every choice shows a small
 * preview, so the user sees the theme before picking it.
 */
@Composable
fun PreviewGrid(
    options: List<PreviewOption>,
    selected: Int,
    modifier: Modifier = Modifier,
    perRow: Int = 2,
    onSelect: (Int) -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.withIndex().chunked(perRow).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { (index, option) ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (index == selected) AccentBattery.copy(alpha = 0.10f)
                                else Color(0xFF141414)
                            )
                            .border(
                                width = 1.dp,
                                color = if (index == selected) AccentBattery else Color(0xFF242424),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onSelect(index) }
                            .padding(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            option.content()
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = option.label,
                            color = if (index == selected) AccentBattery else TextMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                }
                // Keep the cells the same width on a short last row.
                repeat(perRow - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** Rounded dark card used on every screen. */
@Composable
fun CardSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(CardBackground)
            .border(1.dp, CardBorder, RoundedCornerShape(20.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content
    )
}

/** Card title with a small colored icon. */
@Composable
fun CardHeader(iconRes: Int, accent: Color, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = title,
            color = TextMain,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun MetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(ChipBackground)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 10.sp,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = TextMain,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/** Equal chips in one row. */
@Composable
fun ChipRow(vararg chips: Pair<String, String>) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        chips.forEach { (label, value) ->
            MetricChip(label = label, value = value, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun ProgressBar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xFF242424))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
    }
}

@Composable
fun ScreenHeader(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            color = TextMain,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            color = TextMuted,
            fontSize = 13.sp
        )
    }
}

/** Big download or upload number with its arrow. */
@Composable
fun SpeedValue(arrow: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = "$arrow ${stringResource(R.string.speed_units)}",
            color = TextMuted,
            fontSize = 11.sp
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = AccentNetwork,
            fontSize = 28.sp,
            fontWeight = FontWeight.Light,
            maxLines = 1
        )
    }
}

/** CPU frequency as GHz above 1000 MHz, as MHz below. */
@Composable
fun frequencyWord(mhz: Int): String =
    if (mhz >= 1000) {
        stringResource(R.string.cpu_frequency_ghz, Formats.decimal(mhz / 1000.0, 2))
    } else {
        stringResource(R.string.cpu_frequency_mhz, mhz)
    }

/** Charging speed in words. */
@Composable
fun speedWord(speed: SpeedClass): String = stringResource(
    when (speed) {
        SpeedClass.SLOW -> R.string.speed_slow
        SpeedClass.NORMAL -> R.string.speed_normal
        SpeedClass.FAST -> R.string.speed_fast
        SpeedClass.VERY_FAST -> R.string.speed_very_fast
        SpeedClass.SUPER_FAST -> R.string.speed_super_fast
        SpeedClass.ULTRA_FAST -> R.string.speed_ultra_fast
    }
)

/** How the phone is connected to power. */
@Composable
fun pluggedWord(plugged: PlugType): String = stringResource(
    when (plugged) {
        PlugType.AC -> R.string.charge_ac
        PlugType.USB -> R.string.charge_usb
        PlugType.WIRELESS -> R.string.charge_wireless
        PlugType.OTHER -> R.string.charge_other
        PlugType.NONE -> R.string.state_off
    }
)

/**
 * Simple line chart of the last points.
 * [fixedMax] keeps the scale steady for percent values; without it the chart fits the data.
 */
@Composable
fun LineChart(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    fixedMax: Float? = null,
    fixedMin: Float? = null
) {
    Canvas(modifier = modifier.fillMaxWidth().height(90.dp)) {
        if (values.size < 2) return@Canvas

        val top = fixedMax ?: values.max()
        val bottom = fixedMin ?: values.min()
        val span = (top - bottom).takeIf { it > 0.001f } ?: 1f
        val stepX = size.width / (values.size - 1)

        val path = Path()
        values.forEachIndexed { index, value ->
            val x = index * stepX
            val y = size.height - ((value - bottom) / span).coerceIn(0f, 1f) * size.height
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawLine(
            color = Color(0xFF242424),
            start = Offset(0f, size.height * 0.5f),
            end = Offset(size.width, size.height * 0.5f),
            strokeWidth = 1f
        )
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

/** Time as hours and minutes, or minutes only. */
@Composable
fun etaWord(minutes: Long): String =
    if (minutes >= 60) {
        stringResource(R.string.eta_value, minutes / 60, minutes % 60)
    } else {
        stringResource(R.string.eta_value_short, minutes)
    }

/** One switch with a title and a short description. */
@Composable
fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextMain,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        SmallSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
