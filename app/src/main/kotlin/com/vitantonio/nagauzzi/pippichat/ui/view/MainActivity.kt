package com.vitantonio.nagauzzi.pippichat.ui.view

import android.app.KeyguardManager
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.compose.rememberAuthenticationLauncher
import com.vitantonio.nagauzzi.pippichat.PippiChatApp
import com.vitantonio.nagauzzi.pippichat.ui.view.navigation.PippiChatNavigation
import com.vitantonio.nagauzzi.pippichat.ui.view.theme.PippiChatTheme

internal class MainActivity : ComponentActivity() {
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
                PippiChatNavigation(
                    createChatViewModel = container::createChatViewModel,
                    createSettingsViewModel = container::createSettingsViewModel,
                    // 知りたいのは画面ロックの有無なので、生体認証の登録状況が混ざる canAuthenticate ではなく isDeviceSecure で確かめる
                    isDeviceSecure = { getSystemService(KeyguardManager::class.java).isDeviceSecure },
                    rememberAuthenticationLauncher = { onResult -> rememberAuthenticationLauncher(onResult) },
                    onForeground = container.speechPlayerRepository::onForeground,
                    onBackground = container.speechPlayerRepository::onBackground
                )
            }
        }
    }
}
