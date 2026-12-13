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
import com.noyume.systemmonitor.monitor.CoreStatus
import com.noyume.systemmonitor.monitor.CpuStatus
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.HistorySample
import com.noyume.systemmonitor.monitor.cpuLoadSeries
import com.noyume.systemmonitor.monitor.cpuTemperatureSeries

/**
 * CPU screen: one block for load, one for frequency, one for temperature,
 * each with a short history chart, then every core on its own row.
 * Load and frequency are labelled apart, because users often confuse them.
 */
@Composable
fun CpuDetailScreen(
    cpu: CpuStatus?,
    history: List<HistorySample>,
    onBack: () -> Unit
) {
    val unknown = stringResource(R.string.value_unknown)
    val loadValues = history.cpuLoadSeries()
    val temperatureValues = history.cpuTemperatureSeries()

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
                title = stringResource(R.string.screen_cpu),
                subtitle = stringResource(R.string.cpu_subtitle)
            )
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_load),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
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
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.label_load),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            LineChart(values = loadValues, color = AccentCpu, fixedMax = 100f, fixedMin = 0f)
            if (loadValues.isEmpty()) {
                Text(
                    text = stringResource(R.string.chart_wait),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_frequency),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = cpu?.averageFrequencyMhz
                        ?.let { frequencyWord(it) }
                        ?: unknown,
                    color = AccentCpu,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.cpu_average_frequency),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            ChipRow(
                stringResource(R.string.cpu_max_frequency) to (
                    cpu?.coreFrequenciesMhz
                        ?.maxOrNull()
                        ?.let { frequencyWord(it) }
                        ?: unknown
                    ),
                stringResource(R.string.label_cores) to (
                    cpu?.cores
                        ?.size
                        ?.takeIf { it > 0 }
                        ?.toString()
                        ?: unknown
                    )
            )
        }

        CardSurface {
            Text(
                text = stringResource(R.string.label_cpu_temp),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = cpu?.temperatureCelsius
                        ?.let {
                            stringResource(
                                R.string.battery_temperature,
                                Formats.decimal(it.toDouble(), 1)
                            )
                        }
                        ?: unknown,
                    color = AccentCpu,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.weight(1f))
                if (cpu?.temperatureCelsius != null) {
                    val low = temperatureValues.minOrNull()
                    val high = temperatureValues.maxOrNull()
                    if (low != null && high != null) {
                        Text(
                            text = stringResource(
                                R.string.temp_range_value,
                                Formats.decimal(low.toDouble(), 1),
                                Formats.decimal(high.toDouble(), 1)
                            ),
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
            LineChart(values = temperatureValues, color = AccentCpu)
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_cores),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )

            if (cpu == null || cpu.cores.isEmpty()) {
                Text(
                    text = stringResource(R.string.cpu_no_cores),
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            } else {
                cpu.cores.forEach { core -> CoreRow(core = core) }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun CoreRow(core: CoreStatus) {
    val unknown = stringResource(R.string.value_unknown)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.cpu_core, core.index + 1),
                color = TextMain,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = core.loadPercent
                    ?.let { "${it.toInt().coerceIn(0, 100)}%" }
                    ?: unknown,
                color = TextMain,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = core.frequencyMhz
                    ?.let { " · " + frequencyWord(it) }
                    ?: unknown,
                color = TextMuted,
                fontSize = 12.sp
            )
        }
        ProgressBar(
            fraction = (core.loadPercent ?: 0f) / 100f,
            color = AccentCpu
        )
    }
}

