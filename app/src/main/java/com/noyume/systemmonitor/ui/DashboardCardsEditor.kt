package com.noyume.systemmonitor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.data.DashboardCard
import com.noyume.systemmonitor.data.DashboardLayout

/** Small switch with the app colors, for compact lists. */
@Composable
fun SmallSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.Black,
            checkedTrackColor = AccentBattery,
            uncheckedThumbColor = Color(0xFF9E9E9E),
            uncheckedTrackColor = Color(0xFF2A2A2A),
            uncheckedBorderColor = Color.Transparent
        )
    )
}

/** Title of one card in the editor. */
@Composable
fun cardName(id: String): String = stringResource(
    when (id) {
        DashboardLayout.BATTERY -> R.string.card_battery
        DashboardLayout.CPU -> R.string.card_cpu
        else -> R.string.card_network
    }
)

/**
 * List of the main screen cards: move with the arrows, hide with the switch.
 * [onChange] gets the whole new list, so one place saves it.
 */
@Composable
fun DashboardCardsEditor(
    cards: List<DashboardCard>,
    onChange: (List<DashboardCard>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        cards.forEachIndexed { index, card ->
            key(card.id) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = cardName(card.id),
                        color = if (card.visible) TextMain else TextMuted,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    ArrowButton(
                        up = true,
                        enabled = index > 0,
                        onClick = { onChange(DashboardLayout.move(cards, index, -1)) }
                    )
                    ArrowButton(
                        up = false,
                        enabled = index < cards.lastIndex,
                        onClick = { onChange(DashboardLayout.move(cards, index, 1)) }
                    )
                    SmallSwitch(
                        checked = card.visible,
                        onCheckedChange = { onChange(DashboardLayout.setVisible(cards, index, it)) }
                    )
                }
            }
        }
    }
}

/** Triangle-free arrow: the same chevron turned up or down. */
@Composable
private fun ArrowButton(up: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = stringResource(
                if (up) R.string.move_up else R.string.move_down
            ),
            tint = if (enabled) TextMuted else Color(0xFF2E2E2E),
            modifier = Modifier
                .size(16.dp)
                .rotate(if (up) -90f else 90f)
        )
    }
}
