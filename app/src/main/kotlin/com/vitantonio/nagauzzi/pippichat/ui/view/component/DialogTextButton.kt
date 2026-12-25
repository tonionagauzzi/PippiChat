package com.vitantonio.nagauzzi.pippichat.ui.view.component

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.DialogButtonText

@Composable
internal fun DialogTextButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(text = text, color = DialogButtonText, fontWeight = FontWeight.Bold)
    }
}
