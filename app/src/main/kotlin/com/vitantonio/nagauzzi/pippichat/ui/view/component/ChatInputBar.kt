package com.vitantonio.nagauzzi.pippichat.ui.view.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.BubbleText
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.InputBarBackground
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.InputFieldBackground
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.ListeningBackground
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.SendEnabled
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.InputButton

@Composable
internal fun ChatInputBar(
    input: String,
    inputButton: InputButton,
    canSend: Boolean,
    isWaitingReply: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
) {
    Surface(color = InputBarBackground) {
        Row(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = input,
                onValueChange = onInputChange,
                modifier = Modifier.weight(1f),
                maxLines = 4,
                shape = RoundedCornerShape(20.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = InputFieldBackground,
                    unfocusedContainerColor = InputFieldBackground,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = BubbleText,
                    unfocusedTextColor = BubbleText
                )
            )
            if (isWaitingReply) {
                IconButton(onClick = onCancel) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stop),
                        contentDescription = stringResource(R.string.stop),
                        tint = BubbleText
                    )
                }
            }
            when (inputButton) {
                InputButton.SEND -> IconButton(
                    onClick = onSend,
                    enabled = canSend,
                    colors = IconButtonDefaults.iconButtonColors(
                        contentColor = SendEnabled,
                        disabledContentColor = Color.LightGray
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_send),
                        contentDescription = stringResource(R.string.send)
                    )
                }
                InputButton.START_LISTENING -> IconButton(
                    onClick = onStartListening,
                    colors = IconButtonDefaults.iconButtonColors(contentColor = SendEnabled)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mic),
                        contentDescription = stringResource(R.string.start_listening)
                    )
                }
                InputButton.STOP_LISTENING -> IconButton(
                    onClick = onStopListening,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = ListeningBackground,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mic),
                        contentDescription = stringResource(R.string.stop_listening)
                    )
                }
            }
        }
    }
}
