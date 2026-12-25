package com.vitantonio.nagauzzi.pippichat.ui.view.component

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.BubbleText
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.ChatBackground

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatTopBar(onNewChatClick: () -> Unit, onSettingsClick: () -> Unit) {
    TopAppBar(
        title = { Text(stringResource(R.string.pippi_name), fontWeight = FontWeight.Bold) },
        actions = {
            IconButton(onClick = onNewChatClick) {
                Icon(painterResource(R.drawable.ic_new_chat), contentDescription = stringResource(R.string.new_chat))
            }
            IconButton(onClick = onSettingsClick) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = ChatBackground,
            titleContentColor = BubbleText,
            actionIconContentColor = BubbleText
        )
    )
}
