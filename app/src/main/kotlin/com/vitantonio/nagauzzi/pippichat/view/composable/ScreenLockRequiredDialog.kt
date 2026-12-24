package com.vitantonio.nagauzzi.pippichat.view.composable

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.vitantonio.nagauzzi.pippichat.R

@Composable
internal fun ScreenLockRequiredDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.screen_lock_required_title)) },
        text = { Text(stringResource(R.string.screen_lock_required_message)) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.screen_lock_required_close))
            }
        }
    )
}
