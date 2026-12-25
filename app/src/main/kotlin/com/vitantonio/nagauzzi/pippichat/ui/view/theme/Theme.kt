package com.vitantonio.nagauzzi.pippichat.ui.view.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val colorScheme = lightColorScheme(
    primary = SendEnabled,
    background = ChatBackground,
    surface = InputBarBackground
)

@Composable
internal fun PippiChatTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colorScheme, content = content)
}
