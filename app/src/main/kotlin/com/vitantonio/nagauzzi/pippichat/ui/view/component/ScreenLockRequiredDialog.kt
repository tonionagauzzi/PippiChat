package com.vitantonio.nagauzzi.pippichat.ui.view.component

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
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
            DialogTextButton(text = stringResource(R.string.screen_lock_required_close), onClick = onDismiss)
        }
    )
}
