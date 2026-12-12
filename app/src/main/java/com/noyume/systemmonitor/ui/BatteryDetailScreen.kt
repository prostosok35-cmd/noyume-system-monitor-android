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
import com.noyume.systemmonitor.data.ChargeSession
import com.noyume.systemmonitor.monitor.BatteryInsights
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full battery screen: level with decimals, charging speed in words, time to full or empty,
 * health, cycles and the saved charge sessions with their average and peak current.
 */
@Composable
fun BatteryDetailScreen(
    snapshot: MonitorSnapshot,
    sessions: List<ChargeSession>,
    onBack: () -> Unit
) {
    val insights = snapshot.insights
    val battery = snapshot.battery
    val unknown = stringResource(R.string.value_unknown)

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
                title = stringResource(R.string.screen_battery),
                subtitle = stringResource(R.string.battery_subtitle)
            )
        }

        CardSurface {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = insights.level
                        ?.let { stringResource(R.string.battery_level_decimal, Formats.decimal(it, 3)) }
                        ?: battery?.levelPercent?.let { "$it%" }
                        ?: unknown,
                    color = AccentBattery,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.weight(1f))
                insights.speed?.let { speed ->
                    SpeedBadge(speedWord(speed))
                }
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
                stringResource(R.string.label_charge_type) to (
                    insights.chargeType
                        ?.let { chargeTypeWord(it) }
                        ?: battery?.plugged?.let { pluggedWord(it) }
                        ?: unknown
                    )
            )

            ChipRow(
                stringResource(R.string.label_rate) to (
                    insights.ratePercentPerHour
                        ?.let { stringResource(R.string.rate_value, Formats.decimal(it, 2)) }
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

            ChipRow(
                stringResource(R.string.label_temp_range) to (
                    insights.minTemperature
                        ?.takeIf { insights.maxTemperature != null }
                        ?.let {
                            stringResource(
                                R.string.temp_range_value,
                                Formats.decimal(it.toDouble(), 1),
                                Formats.decimal(insights.maxTemperature!!.toDouble(), 1)
                            )
                        }
                        ?: unknown
                    ),
                stringResource(R.string.label_power) to (
                    insights.maxPowerWatts
                        ?.let {
                            stringResource(R.string.battery_power, Formats.decimal(it, 2))
                        }
                        ?: unknown
                    )
            )
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_health),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = insights.healthPercent
                        ?.let { stringResource(R.string.battery_level_decimal, it.toString()) }
                        ?: unknown,
                    color = AccentBattery,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Light
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.label_health),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            ChipRow(
                stringResource(R.string.label_cycles) to (
                    insights.cycleCount?.let { stringResource(R.string.cycles_value, it) }
                        ?: unknown
                    ),
                stringResource(R.string.label_capacity) to (
                    insights.fullCapacityMah
                        ?.let { stringResource(R.string.capacity_value, it) }
                        ?: unknown
                    )
            )

            ChipRow(
                stringResource(R.string.label_design_capacity) to (
                    insights.designCapacityMah
                        ?.let { stringResource(R.string.capacity_value, it) }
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

            if (insights.cyclesEstimated && insights.cycleCount != null) {
                Text(
                    text = stringResource(R.string.cycles_note_estimate),
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
            if (insights.healthPercent != null) {
                Text(
                    text = if (battery?.chargeFullMicroAh != null) {
                        stringResource(R.string.health_note_measured)
                    } else {
                        stringResource(R.string.health_note_estimate, 10, 100)
                    },
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }

        if (insights.sessionActive) {
            CardSurface {
                Text(
                    text = stringResource(R.string.section_limits),
                    color = TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp
                )
                ChipRow(
                    stringResource(R.string.label_avg_current) to (
                        insights.averageMilliAmps
                            ?.let { stringResource(R.string.battery_current, it) }
                            ?: unknown
                        ),
                    stringResource(R.string.label_peak_current) to (
                        insights.peakMilliAmps
                            ?.let { stringResource(R.string.battery_current, it) }
                            ?: unknown
                        )
                )
                ChipRow(
                    stringResource(R.string.label_added) to (
                        insights.sessionAddedMah
                            ?.let { stringResource(R.string.capacity_value, it) }
                            ?: unknown
                        ),
                    stringResource(R.string.label_session) to (
                        insights.sessionMinutes
                            ?.let { stringResource(R.string.eta_value_short, it) }
                            ?: unknown
                        )
                )
            }
        }

        SessionsCard(sessions = sessions)

        if (battery?.chargeFullMicroAh == null && insights.healthPercent == null) {
            Text(
                text = stringResource(R.string.battery_no_data),
                color = Color(0xFF5C5C5C),
                fontSize = 11.sp,
                lineHeight = 16.sp,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SpeedBadge(text: String) {
    Text(
        text = text,
        color = Color.Black,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(AccentBattery)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

@Composable
private fun SessionsCard(sessions: List<ChargeSession>) {
    val unknown = stringResource(R.string.value_unknown)
    val best = sessions.maxByOrNull { it.averageMilliAmps }?.averageMilliAmps ?: 0

    CardSurface {
        Text(
            text = stringResource(R.string.section_sessions),
            color = TextMuted,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )

        if (sessions.isEmpty()) {
            Text(
                text = stringResource(R.string.sessions_empty),
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        } else {
            sessions.take(8).forEach { session ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = formatDate(session.startedAt),
                            color = TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.session_line,
                                session.startLevel.toInt(),
                                session.endLevel.toInt(),
                                session.addedMah,
                                session.minutes
                            ),
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                        session.chargeType?.let { type ->
                            Text(
                                text = chargeTypeWord(type),
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = session.averageMilliAmps
                                .takeIf { it > 0 }
                                ?.let { stringResource(R.string.battery_current, it) }
                                ?: unknown,
                            color = if (session.averageMilliAmps == best) AccentBattery else TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (session.averageMilliAmps == best) {
                            Text(
                                text = stringResource(R.string.session_best),
                                color = AccentBattery,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun chargeTypeWord(type: String): String = stringResource(
    when (type) {
        "super" -> R.string.charge_type_super
        "fast" -> R.string.charge_type_fast
        "slow" -> R.string.charge_type_slow
        "trickle" -> R.string.charge_type_trickle
        "wireless" -> R.string.charge_wireless
        else -> R.string.charge_type_normal
    }
)

private fun formatDate(time: Long): String =
    SimpleDateFormat("d MMM, HH:mm", Locale("ru")).format(Date(time))

/** Reused by the dashboard: short text for the battery card. */
fun levelText(insights: BatteryInsights, fallback: Int?): String {
    val level = insights.level ?: fallback?.toDouble() ?: return ""
    return Formats.decimal(level, 3)
}
