package com.noyume.systemmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.DashboardCard
import com.noyume.systemmonitor.data.DashboardLayout
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.NetworkType

/**
 * Main screen: live numbers from MonitorState, one button that starts or stops
 * the monitoring service, and quick actions for the AOD screen and the floating window.
 */
@Composable
fun DashboardScreen(
    snapshot: MonitorSnapshot,
    running: Boolean,
    widgetVisible: Boolean,
    cards: List<DashboardCard>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenAod: () -> Unit,
    onToggleWidget: (Boolean) -> Unit,
    onSpeedTest: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenCpu: () -> Unit,
    onOpenNetwork: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        DashboardHeader(running)
        // The user decides the order and which cards show up, so draw them in that order.
        // The key keeps each card's own state when the order changes.
        cards.filter { it.visible }.forEach { card ->
            key(card.id) {
                when (card.id) {
                    DashboardLayout.BATTERY -> BatteryCard(snapshot, onOpenBattery)
                    DashboardLayout.CPU -> CpuCard(snapshot, onOpenCpu)
                    DashboardLayout.NETWORK ->
                        NetworkCard(snapshot, running, onSpeedTest, onOpenNetwork)
                }
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        Button(
            onClick = { if (running) onStop() else onStart() },
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (running) Color(0xFF1A1A1A) else AccentBattery,
                contentColor = if (running) TextMain else Color.Black
            )
        ) {
            Text(
                text = stringResource(
                    if (running) R.string.stop_monitoring else R.string.start_monitoring
                ),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuickAction(
                iconRes = R.drawable.ic_moon,
                title = stringResource(R.string.quick_aod),
                subtitle = stringResource(R.string.quick_aod_note),
                active = false,
                onClick = onOpenAod,
                modifier = Modifier.weight(1f)
            )
            QuickAction(
                iconRes = R.drawable.ic_widget,
                title = stringResource(R.string.quick_widget),
                subtitle = stringResource(
                    if (widgetVisible) R.string.state_on else R.string.state_off
                ),
                active = widgetVisible,
                onClick = { onToggleWidget(!widgetVisible) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun DashboardHeader(running: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name_short),
                color = TextMain,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = stringResource(R.string.app_tagline),
                color = TextMuted,
                fontSize = 12.sp,
                letterSpacing = 1.5.sp
            )
        }
        StatusPill(running)
    }
}

@Composable
private fun StatusPill(running: Boolean) {
    val color = if (running) AccentBattery else TextMuted
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color, CircleShape)
        )
        Text(
            text = stringResource(
                if (running) R.string.status_active else R.string.status_stopped
            ),
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun BatteryCard(snapshot: MonitorSnapshot, onOpen: () -> Unit) {
    val battery = snapshot.battery
    val insights = snapshot.insights
    val unknown = stringResource(R.string.value_unknown)
    val level = insights.level
        ?.let { stringResource(R.string.battery_level_decimal, Formats.decimal(it, 3)) }
        ?: battery?.levelPercent?.let { "$it%" }
        ?: unknown

    CardSurface(modifier = Modifier.clickable(onClick = onOpen)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardHeader(
                iconRes = R.drawable.ic_battery,
                accent = AccentBattery,
                title = stringResource(R.string.card_battery)
            )
            Spacer(modifier = Modifier.weight(1f))
            insights.speed?.let { speed ->
                Text(
                    text = speedWord(speed),
                    color = Color.Black,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(AccentBattery)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = level,
                color = AccentBattery,
                fontSize = 36.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = when {
                    battery == null -> unknown
                    battery.isCharging -> stringResource(R.string.battery_charging)
                    else -> stringResource(R.string.battery_discharging)
                },
                color = TextMuted,
                fontSize = 12.sp
            )
        }

        ProgressBar(
            fraction = ((insights.level ?: battery?.levelPercent?.toDouble() ?: 0.0) / 100.0).toFloat(),
            color = AccentBattery
        )

        ChipRow(
            stringResource(R.string.label_current) to (
                insights.currentMilliAmps
                    ?.let { stringResource(R.string.battery_current, it) }
                    ?: unknown
                ),
            stringResource(R.string.label_battery_temp) to (
                battery?.temperatureCelsius
                    ?.let {
                        stringResource(
                            R.string.battery_temperature,
                            Formats.decimal(it.toDouble(), 1)
                        )
                    }
                    ?: unknown
                )
        )

        ChipRow(
            stringResource(R.string.label_power) to (
                insights.powerWatts
                    ?.let { stringResource(R.string.battery_power, Formats.decimal(it, 2)) }
                    ?: unknown
                ),
            stringResource(R.string.label_voltage) to (
                battery?.voltageVolts
                    ?.let {
                        stringResource(
                            R.string.battery_voltage,
                            Formats.decimal(it.toDouble(), 2)
                        )
                    }
                    ?: unknown
                )
        )

        ChipRow(
            stringResource(R.string.label_health) to (
                insights.healthPercent
                    ?.let { stringResource(R.string.battery_level_decimal, it.toString()) }
                    ?: unknown
                ),
            stringResource(R.string.label_eta) to (
                when {
                    insights.timeToFullMinutes != null -> etaWord(insights.timeToFullMinutes)
                    insights.timeToEmptyMinutes != null -> etaWord(insights.timeToEmptyMinutes)
                    else -> unknown
                }
                )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.battery_open_details),
                color = AccentBattery,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CpuCard(snapshot: MonitorSnapshot, onOpen: () -> Unit) {
    val cpu = snapshot.cpu
    val unknown = stringResource(R.string.value_unknown)

    CardSurface(modifier = Modifier.clickable(onClick = onOpen)) {
        CardHeader(
            iconRes = R.drawable.ic_cpu,
            accent = AccentCpu,
            title = stringResource(R.string.card_cpu)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = cpu?.loadPercent
                    ?.let { "${it.toInt().coerceIn(0, 100)}%" }
                    ?: unknown,
                color = AccentCpu,
                fontSize = 40.sp,
                fontWeight = FontWeight.Light
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.label_load),
                color = TextMuted,
                fontSize = 12.sp
            )
        }

        ProgressBar(
            fraction = (cpu?.loadPercent ?: 0f) / 100f,
            color = AccentCpu
        )

        ChipRow(
            stringResource(R.string.label_cpu_temp) to (
                cpu?.temperatureCelsius
                    ?.let { stringResource(R.string.battery_temperature, Formats.decimal(it.toDouble(), 1)) }
                    ?: unknown
                ),
            stringResource(R.string.label_frequency) to (cpu?.averageFrequencyMhz
                ?.let { frequencyWord(it) }
                ?: unknown)
        )

        ChipRow(
            stringResource(R.string.label_ram) to (cpu?.let { status ->
                if (status.ramUsedMb != null && status.ramTotalMb != null) {
                    stringResource(
                        R.string.ram_usage,
                        Formats.decimal(status.ramUsedMb / 1024.0, 1),
                        Formats.decimal(status.ramTotalMb / 1024.0, 1)
                    )
                } else {
                    unknown
                }
            } ?: unknown),
            stringResource(R.string.label_cores) to (cpu?.cores
                ?.size
                ?.takeIf { it > 0 }
                ?.toString()
                ?: unknown)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.battery_open_details),
                color = AccentCpu,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun NetworkCard(
    snapshot: MonitorSnapshot,
    running: Boolean,
    onSpeedTest: () -> Unit,
    onOpen: () -> Unit
) {
    val unknown = stringResource(R.string.value_unknown)
    val speed = snapshot.speed

    CardSurface(modifier = Modifier.clickable(onClick = onOpen)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardHeader(
                iconRes = R.drawable.ic_network,
                accent = AccentNetwork,
                title = stringResource(R.string.card_network)
            )
            Spacer(modifier = Modifier.weight(1f))
            TextButton(onClick = onSpeedTest, enabled = running) {
                Text(
                    text = stringResource(R.string.action_speed_test),
                    color = if (running) AccentNetwork else TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        if (snapshot.speedTestRunning) {
            Text(
                text = stringResource(R.string.speed_testing),
                color = TextMuted,
                fontSize = 13.sp
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SpeedValue(
                    arrow = "↓",
                    value = speed?.downloadMbps?.let { Formats.mbps(it) } ?: unknown,
                    modifier = Modifier.weight(1f)
                )
                SpeedValue(
                    arrow = "↑",
                    value = speed?.uploadMbps?.let { Formats.mbps(it) } ?: unknown,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        ChipRow(
            stringResource(R.string.label_ping) to (
                speed?.pingMs
                    ?.let { stringResource(R.string.ping_value, it) }
                    ?: unknown
                ),
            stringResource(R.string.label_network_type) to when (snapshot.networkType) {
                NetworkType.WIFI -> stringResource(R.string.network_wifi)
                NetworkType.MOBILE -> stringResource(R.string.network_mobile)
                NetworkType.NONE -> stringResource(R.string.network_none)
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.battery_open_details),
                color = AccentNetwork,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Icon(
                painter = painterResource(R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun QuickAction(
    iconRes: Int,
    title: String,
    subtitle: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CardBackground)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(
                    if (active) AccentBattery.copy(alpha = 0.14f) else Color(0xFF1C1C1C)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (active) AccentBattery else TextMuted,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextMain,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = subtitle,
                color = if (active) AccentBattery else TextMuted,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}
