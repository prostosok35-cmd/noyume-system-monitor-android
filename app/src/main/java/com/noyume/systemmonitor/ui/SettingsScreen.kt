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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.BuildConfig
import com.noyume.systemmonitor.Diag
import com.noyume.systemmonitor.R

/** Permissions, service control and app information. */
@Composable
fun SettingsScreen(
    notificationsGranted: Boolean,
    overlayAllowed: Boolean,
    batteryExempt: Boolean,
    running: Boolean,
    remindUnplug: Boolean,
    unplugLevel: Int,
    remindPlug: Boolean,
    plugLevel: Int,
    overheatAlert: Boolean,
    cpuTempLimit: Int,
    batteryTempLimit: Int,
    onNotifications: () -> Unit,
    onOverlay: () -> Unit,
    onBattery: () -> Unit,
    onRemindUnplug: (Boolean) -> Unit,
    onUnplugLevel: (Int) -> Unit,
    onRemindPlug: (Boolean) -> Unit,
    onPlugLevel: (Int) -> Unit,
    onOverheat: (Boolean) -> Unit,
    onCpuTempLimit: (Int) -> Unit,
    onBatteryTempLimit: (Int) -> Unit,
    onOpenSensors: () -> Unit,
    onCheckUpdates: () -> Unit
) {
    val diag by Diag.lines.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        ScreenHeader(
            title = stringResource(R.string.screen_settings),
            subtitle = stringResource(R.string.settings_subtitle)
        )

        Spacer(modifier = Modifier.height(2.dp))

        CardSurface {
            Text(
                text = stringResource(R.string.section_permissions),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            PermissionRow(
                title = stringResource(R.string.perm_notifications),
                description = stringResource(R.string.perm_notifications_desc),
                granted = notificationsGranted,
                onClick = onNotifications
            )
            PermissionRow(
                title = stringResource(R.string.perm_overlay),
                description = stringResource(R.string.perm_overlay_desc),
                granted = overlayAllowed,
                onClick = onOverlay
            )
            PermissionRow(
                title = stringResource(R.string.perm_battery),
                description = stringResource(R.string.perm_battery_desc),
                granted = batteryExempt,
                onClick = onBattery
            )
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_reminders),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            SwitchRow(
                title = stringResource(R.string.setting_remind_unplug),
                description = stringResource(R.string.setting_remind_unplug_desc),
                checked = remindUnplug,
                onCheckedChange = onRemindUnplug
            )
            if (remindUnplug) {
                LevelStepper(
                    value = unplugLevel,
                    onChange = onUnplugLevel,
                    minimum = 50,
                    maximum = 100
                )
            }
            SwitchRow(
                title = stringResource(R.string.setting_remind_plug),
                description = stringResource(R.string.setting_remind_plug_desc),
                checked = remindPlug,
                onCheckedChange = onRemindPlug
            )
            if (remindPlug) {
                LevelStepper(
                    value = plugLevel,
                    onChange = onPlugLevel,
                    minimum = 5,
                    maximum = 50
                )
            }
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_overheat),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            SwitchRow(
                title = stringResource(R.string.setting_overheat),
                description = stringResource(R.string.setting_overheat_desc),
                checked = overheatAlert,
                onCheckedChange = onOverheat
            )
            if (overheatAlert) {
                Text(
                    text = stringResource(R.string.label_cpu_temp),
                    color = TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp
                )
                LevelStepper(
                    value = cpuTempLimit,
                    onChange = onCpuTempLimit,
                    minimum = 40,
                    maximum = 100,
                    valueRes = R.string.temp_limit_value
                )
                Text(
                    text = stringResource(R.string.label_battery_temp),
                    color = TextMuted,
                    fontSize = 11.sp,
                    letterSpacing = 0.8.sp
                )
                LevelStepper(
                    value = batteryTempLimit,
                    onChange = onBatteryTempLimit,
                    minimum = 35,
                    maximum = 60,
                    valueRes = R.string.temp_limit_value
                )
            }
        }

        CardSurface {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.section_monitoring),
                        color = TextMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(
                            if (running) R.string.monitoring_on else R.string.monitoring_off
                        ),
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.monitoring_energy_note),
                        color = TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            if (running) AccentBattery else Color(0xFF3A3A3A),
                            CircleShape
                        )
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSensors)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.screen_sensors),
                    color = AccentBattery,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_diag),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            if (diag.isEmpty()) {
                Text(
                    text = stringResource(R.string.diag_empty),
                    color = TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            } else {
                diag.forEach { line ->
                    Text(
                        text = line,
                        color = TextMain,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
        }

        CardSurface {
            Text(
                text = stringResource(R.string.section_about),
                color = TextMuted,
                fontSize = 11.sp,
                letterSpacing = 1.2.sp
            )
            InfoLine(
                label = stringResource(R.string.label_version),
                value = BuildConfig.VERSION_NAME
            )
            InfoLine(
                label = stringResource(R.string.label_package),
                value = BuildConfig.APPLICATION_ID
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onCheckUpdates)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.action_check_updates),
                    color = AccentBattery,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** A value with minus and plus buttons, step 5. */
@Composable
private fun LevelStepper(
    value: Int,
    onChange: (Int) -> Unit,
    minimum: Int,
    maximum: Int,
    valueRes: Int = R.string.level_value
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(valueRes, value),
            color = AccentBattery,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        StepButton(
            text = "−",
            enabled = value - 5 >= minimum,
            onClick = { onChange((value - 5).coerceAtLeast(minimum)) }
        )
        StepButton(
            text = "+",
            enabled = value + 5 <= maximum,
            onClick = { onChange((value + 5).coerceAtMost(maximum)) }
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

@Composable
private fun PermissionRow(
    title: String,
    description: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextMain,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }
        Text(
            text = stringResource(
                if (granted) R.string.permission_granted else R.string.permission_missing
            ),
            color = if (granted) AccentBattery else Color(0xFFFFC46B),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            color = TextMain,
            fontSize = 13.sp
        )
    }
}
