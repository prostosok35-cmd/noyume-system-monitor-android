package com.noyume.systemmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.DashboardLayout
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorState

/**
 * Small floating window: the chosen numbers, a drag area and a close button.
 * The style, the opacity and the accent color come from the settings.
 * With click-through the window takes no touch at all, so the close button and
 * the drag are hidden: they would not work anyway.
 */
@Composable
fun FloatingWidget(
    onClose: () -> Unit,
    onOpenApp: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    val snapshot by MonitorState.snapshot.collectAsState()
    val settings by SettingsStore.settings.collectAsState()
    val unknown = stringResource(R.string.value_unknown)
    val download = snapshot.speed?.downloadMbps
    val accent = colorFromHex(settings.widgetAccent)
    val background = CardBackground.copy(alpha = settings.widgetAlpha / 100f)
    val clickThrough = settings.widgetClickThrough

    // The user picks the lines in "Оформление".
    val blocks = DashboardLayout.parse(settings.widgetBlocks)
    val anyChosen = blocks.any { it.visible }
    // An empty pill would make no sense, so the charge stays as the fallback.
    val showBattery = blocks.any { it.id == DashboardLayout.BATTERY && it.visible } || !anyChosen
    val showCpu = blocks.any { it.id == DashboardLayout.CPU && it.visible }
    val showSpeed = blocks.any { it.id == DashboardLayout.NETWORK && it.visible }
    val speedLine = when {
        snapshot.speedTestRunning -> stringResource(R.string.speed_short_testing)
        download != null -> "↓ " + Formats.mbps(download)
        else -> unknown
    }
    val percent = snapshot.battery?.levelPercent?.let { "$it%" } ?: unknown
    val temperature = snapshot.cpu?.temperatureCelsius
        ?.let { stringResource(R.string.cpu_temperature, Formats.decimal(it.toDouble(), 1)) }
        ?: unknown

    val shape = RoundedCornerShape(18.dp)
    val dragAndTap = Modifier
        .pointerInput(clickThrough) {
            if (!clickThrough) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
        }
        .clickable(enabled = !clickThrough, onClick = onOpenApp)

    when (settings.widgetStyle) {
        // Edge strip: a narrow bar that takes little of the view.
        EDGE_STRIP -> Column(
            modifier = Modifier
                .width(62.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(background)
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .then(dragAndTap)
                .padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showBattery) {
                Text(
                    text = percent,
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            if (showCpu) {
                Text(
                    text = temperature,
                    color = AccentCpu,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            if (showSpeed) {
                Text(
                    text = speedLine,
                    color = AccentNetwork,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            if (!clickThrough) {
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.widget_close),
                        tint = TextMuted,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        // Expanded panel: the numbers plus a bar and the load.
        EXPANDED -> Column(
            modifier = Modifier
                .widthIn(max = 210.dp)
                .width(190.dp)
                .clip(shape)
                .background(background)
                .border(1.dp, accent.copy(alpha = 0.35f), shape)
                .then(dragAndTap)
                .padding(start = 14.dp, top = 10.dp, bottom = 12.dp, end = 6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBattery) {
                    Text(
                        text = percent,
                        color = accent,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                if (!clickThrough) {
                    IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.widget_close),
                            tint = TextMuted,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
            if (showBattery) {
                Box(modifier = Modifier.padding(end = 8.dp)) {
                    ProgressBar(
                        fraction = (snapshot.battery?.levelPercent ?: 0) / 100f,
                        color = accent
                    )
                }
            }
            if (showCpu) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = listOfNotNull(
                        temperature,
                        snapshot.cpu?.loadPercent?.let {
                            stringResource(R.string.cpu_load, it.toInt().coerceIn(0, 100))
                        }
                    ).joinToString(" · "),
                    color = AccentCpu,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            if (showSpeed) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = speedLine,
                    color = AccentNetwork,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }

        // Compact pill: the default.
        else -> Row(
            modifier = Modifier
                .widthIn(max = 200.dp)
                .clip(shape)
                .background(background)
                .border(1.dp, accent.copy(alpha = 0.30f), shape)
                .then(dragAndTap)
                .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showBattery) {
                Text(
                    text = percent,
                    color = accent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            if (showBattery && (showCpu || showSpeed)) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(28.dp)
                        .background(CardBorder)
                )
            }

            if (showCpu || showSpeed) {
                Column(modifier = Modifier.width(74.dp)) {
                    if (showCpu) {
                        Text(
                            text = temperature,
                            color = AccentCpu,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    if (showSpeed) {
                        Text(
                            text = speedLine,
                            color = AccentNetwork,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            if (!clickThrough) {
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.widget_close),
                        tint = TextMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

private const val EXPANDED = 1
private const val EDGE_STRIP = 2

/** Kept for the color picker: ready-made accents, from calm to loud. */
val WidgetAccentChoices = listOf(
    "#00FFCC",
    "#00C8FF",
    "#7CFF4F",
    "#FFC46B",
    "#FF5C7A",
    "#FFFFFF"
)
