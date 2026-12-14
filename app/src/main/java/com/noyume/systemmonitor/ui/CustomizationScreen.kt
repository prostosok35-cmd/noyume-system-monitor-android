package com.noyume.systemmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.ChargingActivity
import com.noyume.systemmonitor.R
import kotlin.math.roundToInt
import com.noyume.systemmonitor.data.DashboardCard
import com.noyume.systemmonitor.data.DashboardLayout
import com.noyume.systemmonitor.data.Settings

/**
 * "Оформление": the build of the main screen and of the floating window,
 * and the charging group (animation, its theme, the AOD slide, the triggers).
 */
@Composable
fun CustomizationScreen(
    settings: Settings,
    overlayAllowed: Boolean,
    screenIntentAllowed: Boolean,
    onNotificationCpuTemp: (Boolean) -> Unit,
    onFloatingWidget: (Boolean) -> Unit,
    onAutoAod: (Boolean) -> Unit,
    onGrantOverlay: () -> Unit,
    onAllowScreenIntent: () -> Unit,
    onDashboardCards: (List<DashboardCard>) -> Unit,
    onWidgetBlocks: (List<DashboardCard>) -> Unit,
    onPickAodPhoto: () -> Unit,
    onClearAodPhoto: () -> Unit,
    onSettings: (Settings) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ScreenHeader(
            title = stringResource(R.string.screen_customization),
            subtitle = stringResource(R.string.customization_subtitle)
        )

        Spacer(modifier = Modifier.height(2.dp))

        CardSurface {
            SectionTitle(stringResource(R.string.section_dashboard_cards))
            DashboardCardsEditor(
                cards = DashboardLayout.parse(settings.dashboardCards),
                onChange = onDashboardCards
            )
            Text(
                text = stringResource(R.string.dashboard_cards_hint),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        CardSurface {
            SwitchRow(
                title = stringResource(R.string.setting_floating_widget),
                description = stringResource(R.string.setting_floating_widget_desc),
                checked = settings.floatingWidget,
                onCheckedChange = onFloatingWidget
            )
            if (!overlayAllowed) {
                OverlayNotice(onGrantOverlay)
            }

            // One group for the look of the window itself.
            if (settings.floatingWidget) {
                Label(stringResource(R.string.setting_widget_style))
                ChoiceRow(
                    options = listOf(
                        stringResource(R.string.widget_style_compact),
                        stringResource(R.string.widget_style_expanded),
                        stringResource(R.string.widget_style_strip)
                    ),
                    selected = settings.widgetStyle
                ) { onSettings(settings.copy(widgetStyle = it)) }

                Label(stringResource(R.string.setting_widget_alpha))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Slider(
                        value = settings.widgetAlpha / 100f,
                        onValueChange = {
                            onSettings(
                                settings.copy(
                                    widgetAlpha = (it * 100).roundToInt().coerceIn(20, 100)
                                )
                            )
                        },
                        valueRange = 0.2f..1f,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = AccentBattery,
                            activeTrackColor = AccentBattery,
                            inactiveTrackColor = Color(0xFF242424)
                        )
                    )
                    Text(
                        text = stringResource(R.string.percent_value, settings.widgetAlpha),
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                }

                Label(stringResource(R.string.setting_widget_accent))
                AccentRow(selected = settings.widgetAccent) {
                    onSettings(settings.copy(widgetAccent = it))
                }

                BlockToggle(
                    title = stringResource(R.string.setting_widget_click_through),
                    checked = settings.widgetClickThrough
                ) { onSettings(settings.copy(widgetClickThrough = it)) }
                Text(
                    text = stringResource(R.string.setting_widget_click_through_desc),
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }

        CardSurface {
            SectionTitle(stringResource(R.string.section_widget_blocks))
            BlockToggle(
                title = stringResource(R.string.widget_block_battery),
                checked = isShown(settings.widgetBlocks, DashboardLayout.BATTERY)
            ) { on -> onWidgetBlocks(toggle(settings.widgetBlocks, DashboardLayout.BATTERY, on)) }
            BlockToggle(
                title = stringResource(R.string.widget_block_cpu),
                checked = isShown(settings.widgetBlocks, DashboardLayout.CPU)
            ) { on -> onWidgetBlocks(toggle(settings.widgetBlocks, DashboardLayout.CPU, on)) }
            BlockToggle(
                title = stringResource(R.string.widget_block_speed),
                checked = isShown(settings.widgetBlocks, DashboardLayout.NETWORK)
            ) { on ->
                onWidgetBlocks(toggle(settings.widgetBlocks, DashboardLayout.NETWORK, on))
            }
            Text(
                text = stringResource(R.string.widget_blocks_hint),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        CardSurface {
            SwitchRow(
                title = stringResource(R.string.setting_notification_cpu),
                description = stringResource(R.string.setting_notification_cpu_desc),
                checked = settings.notificationCpuTemp,
                onCheckedChange = onNotificationCpuTemp
            )
        }

        // One group for everything that happens when the charger goes in.
        CardSurface {
            SectionTitle(stringResource(R.string.section_charging))

            SwitchRow(
                title = stringResource(R.string.setting_charging_anim),
                description = stringResource(R.string.setting_charging_anim_desc),
                checked = settings.chargingAnimation,
                onCheckedChange = { onSettings(settings.copy(chargingAnimation = it)) }
            )
            if (settings.chargingAnimation && !overlayAllowed) {
                OverlayNotice(onGrantOverlay)
            }
            if (settings.chargingAnimation && !screenIntentAllowed) {
                ScreenIntentNotice(onAllowScreenIntent)
            }

            if (settings.chargingAnimation) {
                Label(stringResource(R.string.setting_charging_theme))
                ChoiceRow(
                    // The order follows the saved numbers (0 pulse … 5 minimum).
                    options = listOf(
                        stringResource(R.string.charging_theme_pulse),
                        stringResource(R.string.charging_theme_ring),
                        stringResource(R.string.charging_theme_wave),
                        stringResource(R.string.charging_theme_turbo),
                        stringResource(R.string.charging_theme_flow),
                        stringResource(R.string.charging_theme_minimal)
                    ),
                    selected = settings.chargingTheme
                ) { onSettings(settings.copy(chargingTheme = it)) }

                BlockToggle(
                    title = stringResource(R.string.setting_charging_to_aod),
                    checked = settings.chargingToAod
                ) { onSettings(settings.copy(chargingToAod = it)) }
                Text(
                    text = stringResource(R.string.setting_charging_to_aod_desc),
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )

                if (settings.chargingClose != ChargingActivity.CLOSE_NEVER) {
                    Label(stringResource(R.string.setting_charging_duration))
                    SecondsStepper(
                        value = settings.chargingSeconds,
                        onChange = { onSettings(settings.copy(chargingSeconds = it)) }
                    )
                }

                Label(stringResource(R.string.setting_charging_close))
                ChoiceRow(
                    // The order follows the saved numbers (0 auto, 1 tap, 2 button, 3 double tap, 4 never).
                    options = listOf(
                        stringResource(R.string.charging_close_auto),
                        stringResource(R.string.charging_close_tap),
                        stringResource(R.string.charging_close_button),
                        stringResource(R.string.charging_close_double),
                        stringResource(R.string.charging_close_never)
                    ),
                    selected = settings.chargingClose,
                    perRow = 2
                ) { onSettings(settings.copy(chargingClose = it)) }
                if (settings.chargingClose == ChargingActivity.CLOSE_NEVER) {
                    Text(
                        text = stringResource(R.string.setting_charging_never_desc),
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }

                BlockToggle(
                    title = stringResource(R.string.setting_charging_percent),
                    checked = settings.chargingShowPercent
                ) { onSettings(settings.copy(chargingShowPercent = it)) }
                BlockToggle(
                    title = stringResource(R.string.setting_charging_power),
                    checked = settings.chargingShowPower
                ) { onSettings(settings.copy(chargingShowPower = it)) }
                BlockToggle(
                    title = stringResource(R.string.setting_charging_clock),
                    checked = settings.chargingShowClock
                ) { onSettings(settings.copy(chargingShowClock = it)) }
            }

            SwitchRow(
                title = stringResource(R.string.setting_charging_wireless),
                description = stringResource(R.string.setting_charging_wireless_desc),
                checked = settings.chargingWireless,
                onCheckedChange = { onSettings(settings.copy(chargingWireless = it)) }
            )

            SwitchRow(
                title = stringResource(R.string.setting_aod_charge_slide),
                description = stringResource(R.string.setting_aod_charge_slide_desc),
                checked = settings.aodChargeSlide,
                onCheckedChange = { onSettings(settings.copy(aodChargeSlide = it)) }
            )

            SwitchRow(
                title = stringResource(R.string.setting_auto_aod),
                description = stringResource(R.string.setting_auto_aod_desc),
                checked = settings.autoAodOnCharge,
                onCheckedChange = onAutoAod
            )
            if (settings.autoAodOnCharge && !overlayAllowed) {
                OverlayNotice(onGrantOverlay)
            }
        }

        CardSurface {
            SectionTitle(stringResource(R.string.section_aod))

            Label(stringResource(R.string.aod_layers))
            BlockToggle(
                title = stringResource(R.string.aod_layer_clock),
                checked = settings.aodShowClock
            ) { onSettings(settings.copy(aodShowClock = it)) }
            if (settings.aodShowClock) {
                ChoiceRow(
                    options = listOf(
                        stringResource(R.string.aod_clock_digital),
                        stringResource(R.string.aod_clock_analog)
                    ),
                    selected = if (settings.aodAnalogClock) 1 else 0,
                    perRow = 2
                ) { onSettings(settings.copy(aodAnalogClock = it == 1)) }
            }
            BlockToggle(
                title = stringResource(R.string.aod_layer_date),
                checked = settings.aodShowDate
            ) { onSettings(settings.copy(aodShowDate = it)) }
            BlockToggle(
                title = stringResource(R.string.aod_layer_chart),
                checked = settings.aodShowCpuChart
            ) { onSettings(settings.copy(aodShowCpuChart = it)) }

            Label(stringResource(R.string.aod_battery_style))
            ChoiceRow(
                options = listOf(
                    stringResource(R.string.aod_battery_text),
                    stringResource(R.string.aod_battery_ring),
                    stringResource(R.string.aod_battery_hidden)
                ),
                selected = settings.aodBatteryMode
            ) { onSettings(settings.copy(aodBatteryMode = it)) }

            Label(stringResource(R.string.aod_backdrop))
            ChoiceRow(
                options = listOf(
                    stringResource(R.string.aod_backdrop_none),
                    stringResource(R.string.aod_backdrop_moon),
                    stringResource(R.string.aod_backdrop_stars),
                    stringResource(R.string.aod_backdrop_waves)
                ),
                selected = settings.aodBackdrop,
                perRow = 2
            ) { onSettings(settings.copy(aodBackdrop = it)) }
            Text(
                text = stringResource(R.string.aod_backdrop_note),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )

            Label(stringResource(R.string.aod_custom_photo))
            Text(
                text = stringResource(R.string.aod_custom_photo_desc),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(onClick = onPickAodPhoto, contentPadding = PaddingValues(0.dp)) {
                    Text(
                        text = stringResource(
                            if (settings.aodPhoto.isEmpty()) R.string.aod_photo_pick
                            else R.string.aod_photo_change
                        ),
                        color = AccentBattery,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (settings.aodPhoto.isNotEmpty()) {
                    TextButton(onClick = onClearAodPhoto, contentPadding = PaddingValues(0.dp)) {
                        Text(
                            text = stringResource(R.string.aod_photo_clear),
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            BlockToggle(
                title = stringResource(R.string.setting_aod_double_tap),
                checked = settings.aodDoubleTapClose
            ) { onSettings(settings.copy(aodDoubleTapClose = it)) }
            Text(
                text = stringResource(R.string.setting_aod_double_tap_desc),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )

            BlockToggle(
                title = stringResource(R.string.setting_aod_screen_off),
                checked = settings.aodCloseOnScreenOff
            ) { onSettings(settings.copy(aodCloseOnScreenOff = it)) }
            Text(
                text = stringResource(R.string.setting_aod_screen_off_desc),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )

            BlockToggle(
                title = stringResource(R.string.setting_aod_on_screen_off),
                checked = settings.aodOnScreenOff
            ) { onSettings(settings.copy(aodOnScreenOff = it)) }
            Text(
                text = stringResource(R.string.setting_aod_on_screen_off_desc),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
            if (settings.aodOnScreenOff && !screenIntentAllowed) {
                ScreenIntentNotice(onAllowScreenIntent)
            }
            if (settings.aodOnScreenOff && !overlayAllowed) {
                OverlayNotice(onGrantOverlay)
            }

            Label(stringResource(R.string.setting_aod_brightness))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Slider(
                    value = settings.aodBrightness / 100f,
                    onValueChange = {
                        onSettings(
                            settings.copy(
                                aodBrightness = (it * 100).roundToInt().coerceIn(1, 100)
                            )
                        )
                    },
                    valueRange = 0.01f..1f,
                    modifier = Modifier.weight(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = AccentBattery,
                        activeTrackColor = AccentBattery,
                        inactiveTrackColor = Color(0xFF242424)
                    )
                )
                Text(
                    text = stringResource(R.string.percent_value, settings.aodBrightness),
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        }

        Text(
            text = stringResource(R.string.customization_footer),
            color = Color(0xFF5C5C5C),
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** Small uppercase title inside a card. */
@Composable
fun SectionTitle(text: String) {
    Text(
        text = text,
        color = TextMuted,
        fontSize = 11.sp,
        letterSpacing = 1.2.sp
    )
}

/** Small name of one control. */
@Composable
private fun Label(text: String) {
    Text(
        text = text,
        color = TextMuted,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp
    )
}

/** One line with a switch, no description. */
@Composable
private fun BlockToggle(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = title,
            color = TextMain,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f)
        )
        SmallSwitch(checked = checked, onCheckedChange = onChange)
    }
}

/** A row of equal choices, one of them picked. */
@Composable
private fun ChoiceRow(
    options: List<String>,
    selected: Int,
    perRow: Int = 3,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.withIndex().chunked(perRow).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { (index, text) ->
                    ChoiceChip(
                        text = text,
                        active = index == selected,
                        modifier = Modifier.weight(1f)
                    ) { onSelect(index) }
                }
                // Keep the chips the same width on a short last row.
                repeat(perRow - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun ChoiceChip(
    text: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) AccentBattery.copy(alpha = 0.14f) else Color(0xFF191919))
            .border(
                width = 1.dp,
                color = if (active) AccentBattery else Color(0xFF242424),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (active) AccentBattery else TextMuted,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1
        )
    }
}

/** Six ready-made accent colors, one of them picked. */
@Composable
private fun AccentRow(selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        WidgetAccentChoices.forEach { hex ->
            val active = hex.equals(selected, ignoreCase = true)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colorFromHex(hex))
                    .border(
                        width = if (active) 2.dp else 0.dp,
                        color = if (active) TextMain else Color.Transparent,
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) }
            )
        }
    }
}

/** Seconds with minus and plus buttons, one second per step. */
@Composable
private fun SecondsStepper(value: Int, onChange: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.seconds_value, value),
            color = AccentBattery,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        StepButton(
            text = "−",
            enabled = value > 3,
            onClick = { onChange((value - 1).coerceAtLeast(3)) }
        )
        StepButton(
            text = "+",
            enabled = value < 15,
            onClick = { onChange((value + 1).coerceAtMost(15)) }
        )
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .background(Color(0xFF1C1C1C), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) TextMain else Color(0xFF4A4A4A),
            fontSize = 18.sp
        )
    }
}

private fun isShown(value: String, id: String): Boolean =
    DashboardLayout.parse(value).any { it.id == id && it.visible }

private fun toggle(value: String, id: String, on: Boolean): List<DashboardCard> {
    val cards = DashboardLayout.parse(value)
    val index = cards.indexOfFirst { it.id == id }
    return DashboardLayout.setVisible(cards, index, on)
}

/** Android 14 and newer: full screen notifications are a separate permission. */
@Composable
private fun ScreenIntentNotice(onAllow: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.screen_intent_needed),
            color = Color(0xFFFFC46B),
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
        TextButton(
            onClick = onAllow,
            contentPadding = PaddingValues(0.dp)
        ) {
            Text(
                text = stringResource(R.string.action_allow),
                color = AccentBattery,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun OverlayNotice(onGrantOverlay: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.overlay_permission_needed),
            color = Color(0xFFFFC46B),
            fontSize = 12.sp,
            lineHeight = 16.sp
        )
        TextButton(
            onClick = onGrantOverlay,
            contentPadding = PaddingValues(0.dp)
        ) {
            Text(
                text = stringResource(R.string.action_allow),
                color = AccentBattery,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
