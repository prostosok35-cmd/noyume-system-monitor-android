package com.noyume.systemmonitor.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R

private const val STEP_COUNT = 3

/**
 * First launch walkthrough: what the app shows, which permissions it needs,
 * and how to start. Shown once, before the main screen.
 */
@Composable
fun OnboardingScreen(
    notificationsGranted: Boolean,
    overlayAllowed: Boolean,
    batteryExempt: Boolean,
    /** Android 14 and newer hide the full screen intent behind one more switch. */
    screenIntentAllowed: Boolean,
    onNotifications: () -> Unit,
    onOverlay: () -> Unit,
    onBattery: () -> Unit,
    onScreenIntent: () -> Unit,
    onFinish: () -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    // The fourth permission exists only on Android 14 and newer.
    val screenIntentNeeded = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScreenBackground)
            // The screen sits above the app content, so it must take its own taps.
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name_short),
                    color = TextMain,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.app_tagline),
                    color = TextMuted,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp
                )
            }

            Spacer(modifier = Modifier.height(18.dp))
            StepBar(step = step, total = STEP_COUNT)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                when (step) {
                    0 -> WelcomeStep()
                    1 -> PermissionStep(
                        notificationsGranted = notificationsGranted,
                        overlayAllowed = overlayAllowed,
                        batteryExempt = batteryExempt,
                        screenIntentNeeded = screenIntentNeeded,
                        screenIntentAllowed = screenIntentAllowed,
                        onNotifications = onNotifications,
                        onOverlay = onOverlay,
                        onBattery = onBattery,
                        onScreenIntent = onScreenIntent
                    )

                    else -> FinishStep()
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left group takes the room it can get, so the main button
                // always stays inside the screen.
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onFinish,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.onboarding_skip),
                            color = TextMuted,
                            fontSize = 13.sp
                        )
                    }
                    if (step > 0) {
                        TextButton(onClick = { step-- }) {
                            Text(
                                text = stringResource(R.string.onboarding_back),
                                color = TextMuted,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                Button(
                    onClick = { if (step < STEP_COUNT - 1) step++ else onFinish() },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBattery,
                        contentColor = Color.Black
                    )
                ) {
                    Text(
                        text = stringResource(
                            if (step < STEP_COUNT - 1) R.string.onboarding_next
                            else R.string.onboarding_start
                        ),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/** Three thin segments: one filled for each passed step. */
@Composable
private fun StepBar(step: Int, total: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        repeat(total) { index ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (index <= step) AccentBattery else Color(0xFF222222)
                    )
            )
        }
    }
}

@Composable
private fun WelcomeStep() {
    Column {
        Spacer(modifier = Modifier.height(34.dp))
        Text(
            // The title is short on purpose: it must fit a narrow screen.
            text = stringResource(R.string.onboarding_welcome_title),
            color = TextMain,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_welcome_text),
            color = TextMuted,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
        Spacer(modifier = Modifier.height(28.dp))
        FeatureRow(R.drawable.ic_battery, AccentBattery, R.string.card_battery, R.string.onboarding_feature_battery)
        Spacer(modifier = Modifier.height(16.dp))
        FeatureRow(R.drawable.ic_cpu, AccentCpu, R.string.card_cpu, R.string.onboarding_feature_cpu)
        Spacer(modifier = Modifier.height(16.dp))
        FeatureRow(R.drawable.ic_network, AccentNetwork, R.string.card_network, R.string.onboarding_feature_network)
    }
}

@Composable
private fun FeatureRow(iconRes: Int, accent: Color, titleRes: Int, textRes: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Column {
            Text(
                text = stringResource(titleRes),
                color = TextMain,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(textRes),
                color = TextMuted,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun PermissionStep(
    notificationsGranted: Boolean,
    overlayAllowed: Boolean,
    batteryExempt: Boolean,
    screenIntentNeeded: Boolean,
    screenIntentAllowed: Boolean,
    onNotifications: () -> Unit,
    onOverlay: () -> Unit,
    onBattery: () -> Unit,
    onScreenIntent: () -> Unit
) {
    Column {
        Spacer(modifier = Modifier.height(34.dp))
        Text(
            text = stringResource(R.string.onboarding_perm_title),
            color = TextMain,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.onboarding_perm_text),
            color = TextMuted,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
        Spacer(modifier = Modifier.height(20.dp))
        PermissionRow(
            title = stringResource(R.string.perm_notifications),
            description = stringResource(R.string.perm_notifications_desc),
            granted = notificationsGranted,
            onClick = onNotifications
        )
        Spacer(modifier = Modifier.height(10.dp))
        PermissionRow(
            title = stringResource(R.string.perm_overlay),
            description = stringResource(R.string.perm_overlay_desc),
            granted = overlayAllowed,
            onClick = onOverlay
        )
        Spacer(modifier = Modifier.height(10.dp))
        PermissionRow(
            title = stringResource(R.string.perm_battery),
            description = stringResource(R.string.perm_battery_desc),
            granted = batteryExempt,
            onClick = onBattery
        )
        if (screenIntentNeeded) {
            Spacer(modifier = Modifier.height(10.dp))
            PermissionRow(
                title = stringResource(R.string.perm_screen_intent),
                description = stringResource(R.string.perm_screen_intent_desc),
                granted = screenIntentAllowed,
                onClick = onScreenIntent
            )
        }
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
            .clip(RoundedCornerShape(16.dp))
            .background(CardBackground)
            .padding(horizontal = 16.dp, vertical = 14.dp),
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
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        if (granted) {
            Text(
                text = stringResource(R.string.onboarding_perm_done),
                color = AccentBattery,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        } else {
            TextButton(onClick = onClick) {
                Text(
                    text = stringResource(R.string.action_allow),
                    color = AccentBattery,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun FinishStep() {
    Column {
        Spacer(modifier = Modifier.height(34.dp))
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(AccentBattery.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_battery),
                contentDescription = null,
                tint = AccentBattery,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.onboarding_finish_title),
            color = TextMain,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.onboarding_finish_text),
            color = TextMuted,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
    }
}
