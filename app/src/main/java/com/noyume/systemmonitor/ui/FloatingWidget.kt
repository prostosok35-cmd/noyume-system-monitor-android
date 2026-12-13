package com.noyume.systemmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
 * The lines come from the settings. Maximum width is 200 dp, so it never covers the screen.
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

    // The user picks the lines in "Оформление".
    val blocks = DashboardLayout.parse(settings.widgetBlocks)
    val anyChosen = blocks.any { it.visible }
    // An empty pill would make no sense, so the charge stays as the fallback.
    val showBattery = blocks.any { it.id == DashboardLayout.BATTERY && it.visible } || !anyChosen
    val showCpu = blocks.any { it.id == DashboardLayout.CPU && it.visible }
    val showSpeed = blocks.any { it.id == DashboardLayout.NETWORK && it.visible }
    val showRight = showCpu || showSpeed
    val speedLine = when {
        snapshot.speedTestRunning -> stringResource(R.string.speed_short_testing)
        download != null -> "↓ " + Formats.mbps(download)
        else -> unknown
    }

    Row(
        modifier = Modifier
            .widthIn(max = 200.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(CardBackground.copy(alpha = 0.95f))
            .border(1.dp, CardBorder, RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x, dragAmount.y)
                }
            }
            .clickable(onClick = onOpenApp)
            .padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showBattery) {
            Text(
                text = snapshot.battery?.levelPercent?.let { "$it%" } ?: unknown,
                color = AccentBattery,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        if (showBattery && showRight) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(28.dp)
                    .background(CardBorder)
            )
        }

        if (showRight) {
            Column(modifier = Modifier.width(74.dp)) {
                if (showCpu) {
                    Text(
                        text = snapshot.cpu?.temperatureCelsius
                            ?.let {
                                stringResource(
                                    R.string.cpu_temperature,
                                    Formats.decimal(it.toDouble(), 1)
                                )
                            }
                            ?: unknown,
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
