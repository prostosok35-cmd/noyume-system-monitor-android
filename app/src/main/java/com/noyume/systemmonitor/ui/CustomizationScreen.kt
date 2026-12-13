package com.noyume.systemmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.DashboardCard
import com.noyume.systemmonitor.data.DashboardLayout

/**
 * Switches for the notification, the floating window and the AOD screen,
 * and the build of the main screen and of the floating window.
 */
@Composable
fun CustomizationScreen(
    notificationCpuTemp: Boolean,
    floatingWidget: Boolean,
    autoAodOnCharge: Boolean,
    overlayAllowed: Boolean,
    dashboardCards: String,
    widgetBlocks: String,
    onNotificationCpuTemp: (Boolean) -> Unit,
    onFloatingWidget: (Boolean) -> Unit,
    onAutoAod: (Boolean) -> Unit,
    onGrantOverlay: () -> Unit,
    onDashboardCards: (List<DashboardCard>) -> Unit,
    onWidgetBlocks: (List<DashboardCard>) -> Unit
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
                cards = DashboardLayout.parse(dashboardCards),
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
                title = stringResource(R.string.setting_notification_cpu),
                description = stringResource(R.string.setting_notification_cpu_desc),
                checked = notificationCpuTemp,
                onCheckedChange = onNotificationCpuTemp
            )
        }

        CardSurface {
            SwitchRow(
                title = stringResource(R.string.setting_floating_widget),
                description = stringResource(R.string.setting_floating_widget_desc),
                checked = floatingWidget,
                onCheckedChange = onFloatingWidget
            )
            if (!overlayAllowed) {
                OverlayNotice(onGrantOverlay)
            }
        }

        CardSurface {
            SectionTitle(stringResource(R.string.section_widget_blocks))
            BlockToggle(
                title = stringResource(R.string.widget_block_battery),
                checked = isShown(widgetBlocks, DashboardLayout.BATTERY)
            ) { on -> onWidgetBlocks(toggle(widgetBlocks, DashboardLayout.BATTERY, on)) }
            BlockToggle(
                title = stringResource(R.string.widget_block_cpu),
                checked = isShown(widgetBlocks, DashboardLayout.CPU)
            ) { on -> onWidgetBlocks(toggle(widgetBlocks, DashboardLayout.CPU, on)) }
            BlockToggle(
                title = stringResource(R.string.widget_block_speed),
                checked = isShown(widgetBlocks, DashboardLayout.NETWORK)
            ) { on -> onWidgetBlocks(toggle(widgetBlocks, DashboardLayout.NETWORK, on)) }
            Text(
                text = stringResource(R.string.widget_blocks_hint),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 16.sp
            )
        }

        CardSurface {
            SwitchRow(
                title = stringResource(R.string.setting_auto_aod),
                description = stringResource(R.string.setting_auto_aod_desc),
                checked = autoAodOnCharge,
                onCheckedChange = onAutoAod
            )
            if (autoAodOnCharge && !overlayAllowed) {
                OverlayNotice(onGrantOverlay)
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

/** One line of the floating window set. */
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

private fun isShown(value: String, id: String): Boolean =
    DashboardLayout.parse(value).any { it.id == id && it.visible }

private fun toggle(value: String, id: String, on: Boolean): List<DashboardCard> {
    val cards = DashboardLayout.parse(value)
    val index = cards.indexOfFirst { it.id == id }
    return DashboardLayout.setVisible(cards, index, on)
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
