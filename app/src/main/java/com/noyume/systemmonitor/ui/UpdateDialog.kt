package com.noyume.systemmonitor.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.noyume.systemmonitor.R
import com.noyume.systemmonitor.update.UpdateInfo

/** Dark dialog that offers to download a newer release. */
@Composable
fun UpdateDialog(
    info: UpdateInfo,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF111111),
        titleContentColor = Color(0xFF00FFCC),
        textContentColor = Color(0xFFCCCCCC),
        title = { Text(text = stringResource(R.string.update_title)) },
        text = { Text(text = stringResource(R.string.update_text, info.version)) },
        confirmButton = {
            TextButton(onClick = onDownload) {
                Text(text = stringResource(R.string.update_download))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.update_later))
            }
        }
    )
}
