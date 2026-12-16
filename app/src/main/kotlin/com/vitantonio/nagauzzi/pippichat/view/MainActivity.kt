package com.vitantonio.nagauzzi.pippichat.view

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vitantonio.nagauzzi.pippichat.PippiChatApp
import com.vitantonio.nagauzzi.pippichat.view.composable.ChatScreen
import com.vitantonio.nagauzzi.pippichat.view.theme.PippiChatTheme
import com.vitantonio.nagauzzi.pippichat.viewmodel.ChatViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 画面は端末のダークテーマに関係なく明るい色なので、システムバーのアイコンを常に暗い色にする
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        val container = (application as PippiChatApp).container
        setContent {
            PippiChatTheme {
                val viewModel = viewModel {
                    ChatViewModel(container.chatRepository, container.pippiAi, container.clock, container.systemPromptRepository)
                }
                // 設定画面への遷移は第 3 段階でつなぐ
                ChatScreen(viewModel = viewModel, onSettingsClick = {})
            }
        }
    }
}
