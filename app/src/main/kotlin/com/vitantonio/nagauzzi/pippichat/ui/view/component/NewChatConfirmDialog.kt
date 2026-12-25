package com.vitantonio.nagauzzi.pippichat.ui.view.component

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.PippiChatTheme

@Composable
internal fun NewChatConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.new_chat_confirm_title)) },
        text = { Text(stringResource(R.string.new_chat_confirm_message)) },
        confirmButton = {
            DialogTextButton(text = stringResource(R.string.new_chat_confirm), onClick = onConfirm)
        },
        dismissButton = {
            DialogTextButton(text = stringResource(R.string.new_chat_cancel), onClick = onDismiss)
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
