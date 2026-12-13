package com.noyume.systemmonitor.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.SettingsStore
import com.noyume.systemmonitor.monitor.BatteryStatus
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.MonitorState
import com.noyume.systemmonitor.monitor.NetworkType
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Dim = Color(0xFF6E6E6E)

/**
 * Full-screen AOD content. This is a normal Activity screen, not an overlay,
 * so the close button and the system back gesture always work.
 *
 * Pages: clock with metrics, charging ring, network speed.
 */
@Composable
fun AodScreen(onClose: () -> Unit, onPip: () -> Unit) {
    val snapshot by MonitorState.snapshot.collectAsState()
    val settings by SettingsStore.settings.collectAsState()
    val pager = rememberPagerState(pageCount = { PAGE_COUNT })
    val charging = snapshot.battery?.isCharging == true
    var pageBeforeCharge by remember { mutableIntStateOf(0) }

    // The cable goes in while the AOD is open: slide to the charging page.
    // When the cable goes out, slide back to the page the user was on.
    LaunchedEffect(charging) {
        if (!settings.aodChargeSlide) return@LaunchedEffect
        if (charging) {
            if (pager.currentPage != CHARGING_PAGE) {
                pageBeforeCharge = pager.currentPage
                pager.animateScrollToPage(CHARGING_PAGE)
            }
        } else if (pager.currentPage == CHARGING_PAGE) {
            pager.animateScrollToPage(pageBeforeCharge.coerceIn(0, PAGE_COUNT - 1))
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            // Two quick taps close the screen, as the user set in "Оформление".
            .pointerInput(settings.aodDoubleTapClose) {
                if (settings.aodDoubleTapClose) {
                    detectTapGestures(onDoubleTap = { onClose() })
                }
            }
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
            when (page) {
                0 -> ClockPage(snapshot)
                1 -> ChargingPage(snapshot.battery)
                else -> NetworkPage(snapshot)
            }
        }

        IconButton(
            onClick = onPip,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_pip),
                contentDescription = stringResource(R.string.aod_pip),
                tint = Dim,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = stringResource(R.string.aod_close),
                tint = Dim,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(PAGE_COUNT) { index ->
                    Box(
                        modifier = Modifier
                            .size(if (index == pager.currentPage) 18.dp else 5.dp, 5.dp)
                            .background(
                                if (index == pager.currentPage) AccentBattery
                                else Color(0xFF2E2E2E),
                                CircleShape
                            )
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = stringResource(
                    if (settings.aodDoubleTapClose) R.string.aod_hint else R.string.aod_hint_plain
                ),
                color = Color(0xFF3E3E3E),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun ClockPage(snapshot: MonitorSnapshot) {
    val time by produceState(initialValue = currentTime("HH:mm")) {
        while (true) {
            value = currentTime("HH:mm")
            delay(1_000L)
        }
    }
    val date by produceState(initialValue = currentDate()) {
        while (true) {
            value = currentDate()
            delay(60_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = time,
            color = Color.White,
            fontSize = 92.sp,
            fontWeight = FontWeight.Thin,
            maxLines = 1
        )
        Text(
            text = date,
            color = Dim,
            fontSize = 13.sp,
            letterSpacing = 1.5.sp
        )

        Spacer(modifier = Modifier.height(36.dp))

        AodRow(
            iconRes = R.drawable.ic_battery,
            accent = AccentBattery,
            value = snapshot.battery?.levelPercent?.let { "$it%" }
                ?: stringResource(R.string.value_unknown),
            details = batteryDetails(snapshot.battery)
        )
        Spacer(modifier = Modifier.height(18.dp))
        AodRow(
            iconRes = R.drawable.ic_cpu,
            accent = AccentCpu,
            value = snapshot.cpu?.temperatureCelsius
                ?.let { stringResource(R.string.cpu_temperature, Formats.decimal(it.toDouble(), 1)) }
                ?: stringResource(R.string.value_unknown),
            details = cpuDetails(snapshot)
        )
        Spacer(modifier = Modifier.height(18.dp))
        AodRow(
            iconRes = R.drawable.ic_network,
            accent = AccentNetwork,
            value = speedText(snapshot),
            details = networkDetails(snapshot)
        )
    }
}

@Composable
private fun ChargingPage(battery: BatteryStatus?) {
    val percent = battery?.levelPercent ?: 0
    val animated by animateFloatAsState(
        targetValue = (percent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(900),
        label = "charge"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.aod_charging),
            color = Dim,
            fontSize = 12.sp,
            letterSpacing = 3.sp
        )

        Spacer(modifier = Modifier.height(28.dp))

        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(220.dp)) {
                val stroke = 14.dp.toPx()
                val arcSize = Size(size.width - stroke, size.height - stroke)
                val topLeft = Offset(stroke / 2f, stroke / 2f)

                drawArc(
                    color = Color(0xFF1C1C1C),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = AccentBattery,
                    startAngle = -90f,
                    sweepAngle = 360f * animated,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = battery?.levelPercent?.let { "$it%" }
                        ?: stringResource(R.string.value_unknown),
                    color = Color.White,
                    fontSize = 48.sp,
                    fontWeight = FontWeight.Light
                )
                Text(
                    text = when {
                        battery == null -> stringResource(R.string.value_unknown)
                        battery.isCharging -> stringResource(R.string.battery_charging)
                        else -> stringResource(R.string.battery_discharging)
                    },
                    color = Dim,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AodChip(
                label = stringResource(R.string.label_current),
                value = battery?.currentAmperes
                    ?.let { stringResource(R.string.battery_current, (it * 1000f).toInt()) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
            AodChip(
                label = stringResource(R.string.label_power),
                value = battery?.powerWatts
                    ?.let { stringResource(R.string.battery_power, Formats.decimal(it.toDouble(), 2)) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NetworkPage(snapshot: MonitorSnapshot) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.aod_network),
            color = Dim,
            fontSize = 12.sp,
            letterSpacing = 3.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = stringResource(R.string.speed_units),
            color = Dim,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = speedText(snapshot),
            color = AccentNetwork,
            fontSize = 44.sp,
            fontWeight = FontWeight.Light,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AodChip(
                label = stringResource(R.string.label_upload),
                value = snapshot.speed?.uploadMbps
                    ?.let { Formats.mbps(it) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
            AodChip(
                label = stringResource(R.string.label_ping),
                value = snapshot.speed?.pingMs
                    ?.let { stringResource(R.string.ping_value, it) }
                    ?: stringResource(R.string.value_unknown),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = networkDetails(snapshot),
            color = Dim,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AodRow(iconRes: Int, accent: Color, value: String, details: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Column {
            Text(
                text = value,
                color = accent,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1
            )
            Text(
                text = details,
                color = Dim,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AodChip(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = Dim, fontSize = 10.sp, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Light)
    }
}

@Composable
private fun batteryDetails(battery: BatteryStatus?): String {
    val unknown = stringResource(R.string.value_unknown)
    return listOfNotNull(
        battery?.currentAmperes?.let {
            stringResource(R.string.battery_current, (it * 1000f).toInt())
        },
        battery?.temperatureCelsius?.let {
            stringResource(R.string.battery_temperature, Formats.decimal(it.toDouble(), 1))
        }
    ).joinToString(" · ").ifEmpty { unknown }
}

@Composable
private fun cpuDetails(snapshot: MonitorSnapshot): String {
    val unknown = stringResource(R.string.value_unknown)
    val cpu = snapshot.cpu
    return listOfNotNull(
        cpu?.loadPercent?.let {
            stringResource(R.string.cpu_load, it.toInt().coerceIn(0, 100))
        },
        cpu?.averageFrequencyMhz?.let { frequencyWord(it) }
    ).joinToString(" · ").ifEmpty { unknown }
}

@Composable
private fun networkDetails(snapshot: MonitorSnapshot): String {
    val network = when (snapshot.networkType) {
        NetworkType.WIFI -> stringResource(R.string.network_wifi)
        NetworkType.MOBILE -> stringResource(R.string.network_mobile)
        NetworkType.NONE -> stringResource(R.string.network_none)
    }
    val upload = snapshot.speed?.uploadMbps
        ?.let { "↑ " + Formats.mbps(it) }
        ?: stringResource(R.string.value_unknown)
    val ping = snapshot.speed?.pingMs
        ?.let { stringResource(R.string.ping_value, it) }
        ?: stringResource(R.string.value_unknown)
    return "$upload · $ping · $network"
}

@Composable
private fun speedText(snapshot: MonitorSnapshot): String {
    if (snapshot.speedTestRunning) return stringResource(R.string.speed_short_testing)
    val download = snapshot.speed?.downloadMbps?.let { "↓ " + Formats.mbps(it) }
    return download ?: stringResource(R.string.value_unknown)
}

private fun currentTime(pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date())

private fun currentDate(): String =
    SimpleDateFormat("d MMMM, EEEE", Locale.getDefault()).format(Date())

private const val PAGE_COUNT = 3
private const val CHARGING_PAGE = 1
