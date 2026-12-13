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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.NetworkType
import com.noyume.systemmonitor.monitor.SpeedTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Network screen: speed, ping, jitter and ping under load, the live speed curve
 * during a test, a simple "is my internet up" check and the last tests.
 */
@Composable
fun NetworkDetailScreen(
    snapshot: MonitorSnapshot,
    onBack: () -> Unit,
    onTest: () -> Unit
) {
    val unknown = stringResource(R.string.value_unknown)
    val speed = snapshot.speed
    var online by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(Unit) {
        online = withContext(Dispatchers.IO) { SpeedTest.hasInternet() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardBackground)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.battery_back),
                    tint = TextMain,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(180f)
                )
            }
            ScreenHeader(
                title = stringResource(R.string.screen_network),
                subtitle = stringResource(R.string.network_subtitle)
            )
        }

        CardSurface {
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

            ChipRow(
                stringResource(R.string.label_ping) to (
                    speed?.pingMs?.let { stringResource(R.string.ping_value, it) }
                        ?: unknown
                    ),
                stringResource(R.string.label_jitter) to (
                    speed?.jitterMs?.let { stringResource(R.string.ping_value, it) }
                        ?: unknown
                    )
            )

            ChipRow(
                stringResource(R.string.label_loaded_ping) to (
                    speed?.loadedPingMs?.let { stringResource(R.string.ping_value, it) }
                        ?: unknown
                    ),
                stringResource(R.string.label_network_type) to when (snapshot.networkType) {
                    NetworkType.WIFI -> stringResource(R.string.network_wifi)
                    NetworkType.MOBILE -> stringResource(R.string.network_mobile)
                    NetworkType.NONE -> stringResource(R.string.network_none)
                }
            )

            Text(
                text = stringResource(R.string.section_speed_trace),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            if (snapshot.speedSamples.size < 2) {
                Text(
                    text = stringResource(
                        if (snapshot.speedTestRunning) R.string.speed_testing else R.string.network_run_test
                    ),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            } else {
                LineChart(values = snapshot.speedSamples.map { it.toFloat() }, color = AccentNetwork)
            }

            val busy = snapshot.speedTestRunning
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    // While a test runs, a second tap would only restart it.
                    .clickable(enabled = !busy, onClick = onTest),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (busy) R.string.speed_test_running else R.string.action_speed_test
                    ),
                    color = if (busy) TextMuted else AccentNetwork,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (!busy) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = AccentNetwork,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        CardSurface {
            Text(
                text = stringResource(R.string.network_diag_title),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            Text(
                text = when (online) {
                    null -> stringResource(R.string.network_diag_checking)
                    true -> stringResource(R.string.network_diag_ok)
                    false -> stringResource(R.string.network_diag_fail)
                },
                color = if (online == false) ColorWarn else TextMain,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
            speed?.loadedPingMs?.let { loaded ->
                val quiet = speed.pingMs
                if (quiet != null && loaded > quiet * 2 + 20) {
                    Text(
                        text = stringResource(R.string.network_loaded_note),
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_tests),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            if (snapshot.speedHistory.isEmpty()) {
                Text(
                    text = stringResource(R.string.tests_empty),
                    color = TextMuted,
                    fontSize = 12.sp
                )
            } else {
                snapshot.speedHistory.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatTestTime(item.at),
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                        Text(
                            text = stringResource(
                                R.string.test_line,
                                item.result.downloadMbps?.let { Formats.mbps(it) } ?: unknown,
                                item.result.uploadMbps?.let { Formats.mbps(it) } ?: unknown
                            ),
                            color = TextMain,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

private val ColorWarn = Color(0xFFFFC46B)

private fun formatTestTime(time: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("ru")).format(Date(time))
