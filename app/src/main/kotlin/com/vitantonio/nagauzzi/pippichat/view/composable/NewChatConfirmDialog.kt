package com.vitantonio.nagauzzi.pippichat.view.composable

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.view.theme.PippiChatTheme

@Composable
internal fun NewChatConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_chat_confirm_title)) },
        text = { Text(stringResource(R.string.new_chat_confirm_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.new_chat_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.new_chat_cancel))
            }
        }
    )
}

@Preview
@Composable
private fun NewChatConfirmDialogPreview() {
    PippiChatTheme {
        NewChatConfirmDialog(onConfirm = {}, onDismiss = {})
    }
}
