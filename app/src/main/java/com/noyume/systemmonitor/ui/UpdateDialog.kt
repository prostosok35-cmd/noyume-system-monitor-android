package com.noyume.systemmonitor.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.update.UpdateInfo
import kotlin.math.roundToInt

/**
 * Dark dialog that offers to download a newer release.
 *
 * While the file comes down the dialog keeps the progress bar on screen, so the
 * user sees that something happens. [progress] is 0..1, or null when the
 * download has not started.
 */
@Composable
fun UpdateDialog(
    info: UpdateInfo,
    progress: Float?,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val shown by animateFloatAsState(
        targetValue = progress ?: 0f,
        animationSpec = tween(durationMillis = 350, easing = LinearEasing),
        label = "download"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111111),
        titleContentColor = Color(0xFF00FFCC),
        textContentColor = Color(0xFFCCCCCC),
        title = {
            Text(
                text = stringResource(
                    if (progress == null) R.string.update_title else R.string.update_downloading
                )
            )
        },
        text = {
            if (progress == null) {
                Text(text = stringResource(R.string.update_text, info.version))
            } else {
                Column {
                    Text(
                        text = stringResource(R.string.update_text, info.version),
                        color = Color(0xFF8A8A8A),
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { shown },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                        color = Color(0xFF00FFCC),
                        trackColor = Color(0xFF232323)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${(shown * 100).roundToInt()}%",
                        color = Color(0xFF00FFCC),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            if (progress == null) {
                TextButton(onClick = onDownload) {
                    Text(text = stringResource(R.string.update_download))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.update_minimize))
                }
            }
        },
        dismissButton = {
            if (progress == null) {
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.update_later))
                }
            }
        }
    )
}
