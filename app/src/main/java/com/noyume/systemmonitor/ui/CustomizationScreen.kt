package com.noyume.systemmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R

/** Switches for the notification, the floating window and the AOD screen. */
@Composable
fun CustomizationScreen(
    notificationCpuTemp: Boolean,
    floatingWidget: Boolean,
    autoAodOnCharge: Boolean,
    overlayAllowed: Boolean,
    onNotificationCpuTemp: (Boolean) -> Unit,
    onFloatingWidget: (Boolean) -> Unit,
    onAutoAod: (Boolean) -> Unit,
    onGrantOverlay: () -> Unit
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
