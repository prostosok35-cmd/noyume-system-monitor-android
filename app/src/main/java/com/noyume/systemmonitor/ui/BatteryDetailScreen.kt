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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.noyume.systemmonitor.data.ChargeSession
import com.noyume.systemmonitor.monitor.BatteryInsights
import com.noyume.systemmonitor.monitor.BatteryStatus
import com.noyume.systemmonitor.monitor.Formats
import com.noyume.systemmonitor.monitor.HistorySample
import com.noyume.systemmonitor.monitor.MonitorSnapshot
import com.noyume.systemmonitor.monitor.batteryLevelSeries
import com.noyume.systemmonitor.monitor.PlugType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Full battery screen: level with decimals, charging speed in words, time to full or empty,
 * health, cycles and the saved charge sessions with their average and peak current.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryDetailScreen(
    snapshot: MonitorSnapshot,
    sessions: List<ChargeSession>,
    history: List<HistorySample>,
    onBack: () -> Unit
) {
    val insights = snapshot.insights
    val battery = snapshot.battery
    val unknown = stringResource(R.string.value_unknown)
    var selectedMetric by remember { mutableStateOf<Metric?>(null) }
    val metrics = buildMetrics(insights, battery)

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

        BatteryHeroCard(insights = insights, battery = battery)

        CapacityCard(insights = insights, battery = battery)

        LevelChartCard(history = history)

        MetricsCard(metrics = metrics, onOpen = { selectedMetric = it })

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

        ChargersCard(sessions = sessions)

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

    selectedMetric?.let { metric ->
        ModalBottomSheet(
            onDismissRequest = { selectedMetric = null },
            sheetState = rememberModalBottomSheetState(),
            containerColor = CardBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = metric.title,
                    color = TextMain,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = metric.value,
                    color = AccentBattery,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Light
                )
                ChipRow(
                    stringResource(R.string.metric_min) to (metric.min ?: stringResource(R.string.value_unknown)),
                    stringResource(R.string.metric_max) to (metric.max ?: stringResource(R.string.value_unknown))
                )
                if (metric.min == null && metric.max == null) {
                    Text(
                        text = stringResource(R.string.metric_no_range),
                        color = TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
                if (metric.note != null) {
                    Text(
                        text = metric.note,
                        color = TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
    }
}

/** One line of the metric list, with its own detail sheet. */
private data class Metric(
    val title: String,
    val value: String,
    val min: String?,
    val max: String?,
    val note: String? = null
)

@Composable
private fun buildMetrics(insights: BatteryInsights, battery: BatteryStatus?): List<Metric> {
    val unknown = stringResource(R.string.value_unknown)

    fun range(from: Double?, to: Double?, digits: Int, suffix: String): Pair<String?, String?> {
        val low = from?.let { Formats.decimal(it, digits) + suffix }
        val high = to?.let { Formats.decimal(it, digits) + suffix }
        return low to high
    }

    val levelRange = range(insights.minLevel, insights.maxLevel, 2, "%")
    val tempRange = range(
        insights.minTemperature?.toDouble(),
        insights.maxTemperature?.toDouble(),
        1,
        " °C"
    )
    val currentRange = range(
        insights.minCurrentMilliAmps?.toDouble(),
        insights.maxCurrentMilliAmps?.toDouble(),
        0,
        " мА"
    )
    val powerRange = range(insights.minPowerWatts, insights.maxPowerWatts, 2, " Вт")
    val voltageRange = range(
        insights.minVoltage?.toDouble(),
        insights.maxVoltage?.toDouble(),
        2,
        " В"
    )

    return listOf(
        Metric(
            title = stringResource(R.string.label_level),
            value = insights.level
                ?.let { stringResource(R.string.battery_level_decimal, Formats.decimal(it, 3)) }
                ?: battery?.levelPercent?.let { "$it%" }
                ?: unknown,
            min = levelRange.first,
            max = levelRange.second
        ),
        Metric(
            title = stringResource(R.string.label_voltage),
            value = battery?.voltageVolts
                ?.let { stringResource(R.string.battery_voltage, Formats.decimal(it.toDouble(), 2)) }
                ?: unknown,
            min = voltageRange.first,
            max = voltageRange.second
        ),
        Metric(
            title = stringResource(R.string.label_battery_temp),
            value = battery?.temperatureCelsius
                ?.let { stringResource(R.string.battery_temperature, Formats.decimal(it.toDouble(), 1)) }
                ?: unknown,
            min = tempRange.first,
            max = tempRange.second
        ),
        Metric(
            title = stringResource(R.string.label_current),
            value = insights.currentMilliAmps
                ?.let { stringResource(R.string.battery_current, it) }
                ?: unknown,
            min = currentRange.first,
            max = currentRange.second
        ),
        Metric(
            title = stringResource(R.string.label_power),
            value = insights.powerWatts
                ?.let { stringResource(R.string.battery_power, Formats.decimal(it, 2)) }
                ?: unknown,
            min = powerRange.first,
            max = powerRange.second,
            note = stringResource(R.string.metric_power_note)
        ),
        Metric(
            title = stringResource(R.string.label_charge_type),
            value = insights.chargeType
                ?.let { chargeTypeWord(it) }
                ?: battery?.plugged?.let { pluggedWord(it) }
                ?: unknown,
            min = null,
            max = null,
            note = stringResource(R.string.metric_speed_note)
        ),
        Metric(
            title = stringResource(R.string.label_health),
            value = insights.healthPercent
                ?.let { stringResource(R.string.battery_level_decimal, it.toString()) }
                ?: unknown,
            min = null,
            max = null,
            note = stringResource(R.string.metric_health_note) + " " + healthSourceNote(battery)
        ),
        Metric(
            title = stringResource(R.string.label_capacity),
            value = insights.fullCapacityMah
                ?.let { stringResource(R.string.capacity_value, it) }
                ?: unknown,
            min = null,
            max = null,
            note = healthSourceNote(battery)
        ),
        Metric(
            title = stringResource(R.string.label_design_capacity),
            value = insights.designCapacityMah
                ?.let { stringResource(R.string.capacity_value, it) }
                ?: unknown,
            min = null,
            max = null
        ),
        Metric(
            title = stringResource(R.string.label_technology),
            value = battery?.technology ?: unknown,
            min = null,
            max = null
        ),
        Metric(
            title = stringResource(R.string.label_cycles),
            value = insights.cycleCount
                ?.let { stringResource(R.string.cycles_value, it) }
                ?: unknown,
            min = null,
            max = null,
            note = buildString {
                append(stringResource(R.string.metric_cycles_note))
                if (insights.cyclesEstimated && insights.cycleCount != null) {
                    append(" ")
                    append(stringResource(R.string.cycles_note_estimate))
                }
            }
        )
    )
}

/** Says where the health value comes from: the phone counter or an estimate. */
@Composable
private fun healthSourceNote(battery: BatteryStatus?): String =
    if (battery?.chargeFullMicroAh != null) {
        stringResource(R.string.health_note_measured)
    } else {
        stringResource(R.string.health_note_estimate, 10, 100)
    }

@Composable
private fun MetricsCard(metrics: List<Metric>, onOpen: (Metric) -> Unit) {
    CardSurface {
        Text(
            text = stringResource(R.string.section_metrics),
            color = TextMuted,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )

        metrics.forEach { metric ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpen(metric) }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = metric.title,
                        color = TextMuted,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp
                    )
                    if (metric.min != null && metric.max != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${metric.min} … ${metric.max}",
                            color = Color(0xFF5C5C5C),
                            fontSize = 10.sp
                        )
                    }
                }
                Text(
                    text = metric.value,
                    color = TextMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = Color(0xFF3E3E3E),
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(14.dp)
                )
            }
        }

        Text(
            text = stringResource(R.string.metrics_hint),
            color = TextMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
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

/**
 * Groups the saved charges by the way the phone was connected and the charge mode.
 * That is the closest thing to a charger and cable comparison Android allows:
 * the system gives no name or model of the power supply.
 */
private data class ChargerGroup(
    val label: String,
    val count: Int,
    val bestAverage: Int
)

@Composable
private fun ChargersCard(sessions: List<ChargeSession>) {
    val pluggedLabels = mapOf(
        PlugType.AC to pluggedWord(PlugType.AC),
        PlugType.USB to pluggedWord(PlugType.USB),
        PlugType.WIRELESS to pluggedWord(PlugType.WIRELESS),
        PlugType.OTHER to pluggedWord(PlugType.OTHER)
    )
    val typeLabels = mapOf(
        "super" to chargeTypeWord("super"),
        "fast" to chargeTypeWord("fast"),
        "slow" to chargeTypeWord("slow"),
        "trickle" to chargeTypeWord("trickle"),
        "wireless" to chargeTypeWord("wireless")
    )
    val groups = chargerGroups(sessions, pluggedLabels, typeLabels, chargeTypeWord("normal"))
    val fastest = groups.maxByOrNull { it.bestAverage }

    CardSurface {
        Text(
            text = stringResource(R.string.section_chargers),
            color = TextMuted,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )

        if (groups.isEmpty()) {
            Text(
                text = stringResource(R.string.chargers_empty),
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        } else {
            groups.forEach { group ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.label,
                            color = TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.charger_count, group.count),
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(
                                R.string.battery_current,
                                group.bestAverage
                            ),
                            color = if (group == fastest) AccentBattery else TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (group == fastest) {
                            Text(
                                text = stringResource(R.string.charger_winner),
                                color = AccentBattery,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            fastest?.let { group ->
                Text(
                    text = stringResource(
                        R.string.charger_best,
                        group.label,
                        group.bestAverage
                    ),
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }

            Text(
                text = stringResource(R.string.chargers_hint),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
    }
}

/** One group per connection type and charge mode, best average current first. */
private fun chargerGroups(
    sessions: List<ChargeSession>,
    pluggedLabels: Map<PlugType, String>,
    typeLabels: Map<String, String>,
    normalLabel: String
): List<ChargerGroup> {
    if (sessions.isEmpty()) return emptyList()

    fun label(session: ChargeSession): String {
        val plugged = runCatching { PlugType.valueOf(session.plugged) }
            .getOrDefault(PlugType.OTHER)
        val base = pluggedLabels[plugged] ?: plugged.name
        val mode = session.chargeType?.let { typeLabels[it] ?: normalLabel }
        return if (mode != null) "$base · $mode" else base
    }

    return sessions
        .filter { it.averageMilliAmps > 0 }
        .groupBy { label(it) }
        .map { (name, list) ->
            ChargerGroup(
                label = name,
                count = list.size,
                bestAverage = list.maxOf { it.averageMilliAmps }
            )
        }
        .sortedByDescending { it.bestAverage }
}

@Composable
private fun SessionsCard(sessions: List<ChargeSession>) {
    val unknown = stringResource(R.string.value_unknown)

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
                    Text(
                        text = session.averageMilliAmps
                            .takeIf { it > 0 }
                            ?.let { stringResource(R.string.battery_current, it) }
                            ?: unknown,
                        color = TextMain,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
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

/** Time of day a number of minutes from now: "19:30". */
private fun clockAfter(minutes: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault())
        .format(Date(System.currentTimeMillis() + minutes * 60_000L))

/** Current with the direction: "−407 мА" on the move, "+1 646 мА" on the charger. */
@Composable
private fun currentWord(value: Int?, charging: Boolean): String =
    value?.let {
        stringResource(R.string.gauge_current_value, (if (charging) "+" else "−") + it)
    } ?: stringResource(R.string.value_unknown)

/**
 * Top card: level with a tenth of a percent, the live current on the gauge,
 * the speed in percent per hour and the time that is left.
 */
@Composable
private fun BatteryHeroCard(insights: BatteryInsights, battery: BatteryStatus?) {
    val unknown = stringResource(R.string.value_unknown)
    val charging = battery?.isCharging == true
    val level = insights.level ?: battery?.levelPercent?.toDouble()
    val signed = insights.currentMilliAmps?.let { if (charging) it else -it }
    val rate = insights.ratePercentPerHour
    val eta = insights.timeToFullMinutes ?: insights.timeToEmptyMinutes

    val word = levelTenths(level)
    val whole = word?.substringBefore(',') ?: unknown
    val tail = when {
        word == null -> ""
        word.contains(',') -> "," + word.substringAfter(',') + "%"
        else -> "%"
    }

    CardSurface {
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
            insights.speed?.let { speed -> SpeedBadge(speedWord(speed)) }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = whole,
                color = AccentBattery,
                fontSize = 42.sp,
                fontWeight = FontWeight.Light,
                maxLines = 1
            )
            Text(
                text = tail,
                color = AccentBattery.copy(alpha = 0.55f),
                fontSize = 22.sp,
                fontWeight = FontWeight.Light,
                modifier = Modifier.padding(bottom = 5.dp),
                maxLines = 1
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = when {
                    battery == null -> unknown
                    charging -> stringResource(R.string.battery_charging)
                    else -> stringResource(R.string.battery_discharging)
                },
                color = TextMuted,
                fontSize = 12.sp
            )
        }

        BatteryGaugeBlock(
            currentMilliAmps = signed,
            charging = charging,
            modifier = Modifier.fillMaxWidth(),
            height = 150.dp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TipBlock(
                modifier = Modifier.weight(1f),
                title = rate
                    ?.let {
                        stringResource(
                            R.string.battery_rate_short,
                            Formats.decimal(abs(it), 1).replace('.', ',')
                        )
                    }
                    ?: unknown,
                subtitle = buildString {
                    append(
                        stringResource(
                            if (charging) R.string.battery_rate_charge else R.string.battery_rate_drain
                        )
                    )
                    insights.powerWatts?.let {
                        append(" · ")
                        append(stringResource(R.string.battery_power, Formats.decimal(it, 2)))
                    }
                },
                accent = if (charging) AccentBattery else AccentDrain
            )
            TipBlock(
                modifier = Modifier.weight(1f),
                title = eta?.let { etaWord(it) } ?: unknown,
                subtitle = eta
                    ?.let {
                        stringResource(
                            if (charging) R.string.battery_full_at_time else R.string.battery_until_time,
                            clockAfter(it)
                        )
                    }
                    ?: stringResource(R.string.metric_no_range),
                accent = AccentNetwork
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(CardBorder)
        )

        RangeLine(
            label = stringResource(R.string.battery_max_all_time),
            value = currentWord(insights.maxCurrentMilliAmps, charging)
        )
        RangeLine(
            label = stringResource(R.string.battery_min_all_time),
            value = currentWord(insights.minCurrentMilliAmps, charging)
        )
    }
}

@Composable
private fun RangeLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = TextMuted, fontSize = 11.sp)
        Spacer(modifier = Modifier.weight(1f))
        Text(text = value, color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Small block with a number and a coloured line under it. */
@Composable
private fun TipBlock(
    modifier: Modifier,
    title: String,
    subtitle: String,
    accent: Color
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(ChipBackground)
            .padding(14.dp)
    ) {
        Text(
            text = title,
            color = TextMain,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(text = subtitle, color = accent, fontSize = 11.sp, maxLines = 1)
    }
}

/** Capacity of the battery today, the wear and the factory number. */
@Composable
private fun CapacityCard(insights: BatteryInsights, battery: BatteryStatus?) {
    val counterMah = battery?.chargeCounterMicroAh?.let { (it / 1000).toInt() }
    val fullMah = insights.fullCapacityMah
    val designMah = insights.designCapacityMah
    val lostMah = if (fullMah != null && designMah != null) {
        (designMah - fullMah).coerceAtLeast(0)
    } else {
        null
    }
    val level = insights.level ?: battery?.levelPercent?.toDouble()
    val fraction = when {
        counterMah != null && fullMah != null && fullMah > 0 -> counterMah.toFloat() / fullMah
        else -> ((level ?: 0.0) / 100.0).toFloat()
    }

    CardSurface {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CardHeader(
                iconRes = R.drawable.ic_battery,
                accent = AccentBattery,
                title = stringResource(R.string.section_capacity)
            )
            Spacer(modifier = Modifier.weight(1f))
            insights.healthPercent?.let { health ->
                Text(
                    text = stringResource(R.string.health_badge, health),
                    color = AccentBattery,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(AccentBattery.copy(alpha = 0.12f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
        }

        ProgressBar(fraction = fraction, color = AccentBattery)

        if (counterMah != null) {
            CapacityLine(
                color = AccentBattery,
                title = stringResource(R.string.capacity_now),
                value = stringResource(
                    R.string.capacity_now_value,
                    counterMah,
                    levelTenths(level) ?: stringResource(R.string.value_unknown)
                )
            )
        }
        fullMah?.let {
            CapacityLine(
                color = Color(0xFF3E6E6E),
                title = stringResource(R.string.capacity_full_today),
                value = stringResource(R.string.capacity_value, it)
            )
        }
        if (lostMah != null && lostMah > 0) {
            CapacityLine(
                color = AccentDrain.copy(alpha = 0.6f),
                title = stringResource(R.string.capacity_lost),
                value = stringResource(R.string.capacity_value, lostMah)
            )
        }
        designMah?.let {
            CapacityLine(
                color = Color(0xFF5C5C5C),
                title = stringResource(R.string.capacity_design_note),
                value = stringResource(R.string.capacity_value, it)
            )
        }

        Text(
            text = stringResource(R.string.capacity_footnote),
            color = TextMuted,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun CapacityLine(color: Color, title: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        )
        Text(text = title, color = TextMuted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(text = value, color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Level history as a small chart. */
@Composable
private fun LevelChartCard(history: List<HistorySample>) {
    val values = history.batteryLevelSeries()
    CardSurface {
        Text(
            text = stringResource(R.string.label_level),
            color = TextMuted,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        )
        LineChart(values = values, color = AccentBattery, fixedMax = 100f, fixedMin = 0f)
        if (values.isEmpty()) {
            Text(
                text = stringResource(R.string.chart_wait),
                color = TextMuted,
                fontSize = 11.sp
            )
        }
    }
}
