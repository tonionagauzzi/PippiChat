package com.vitantonio.nagauzzi.pippichat.ui.view.navigation

import android.app.KeyguardManager
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.compose.rememberAuthenticationLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.vitantonio.nagauzzi.pippichat.AppContainer
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.ui.view.component.ScreenLockRequiredDialog
import com.vitantonio.nagauzzi.pippichat.ui.view.screen.ChatScreen
import com.vitantonio.nagauzzi.pippichat.ui.view.screen.SettingsScreen
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.ChatViewModel
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.SettingsViewModel

@Composable
internal fun PippiChatNavigation(container: AppContainer) {
    // 画面が作り直されたときに設定画面が認証なしで復元されないよう、戻るスタックは保存しない
    val backStack = remember { mutableStateListOf<PippiChatRoute>(PippiChatRoute.Chat) }
    // 設定画面を開いている間はチャット画面が外れるので、どちらの画面から裏に回っても読み上げが止まるようここで見る
    LifecycleStartEffect(container.speechPlayerRepository) {
        container.speechPlayerRepository.onForeground()
        onStopOrDispose { container.speechPlayerRepository.onBackground() }
    }
    NavDisplay(
        backStack = backStack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        entryProvider = entryProvider {
            entry<PippiChatRoute.Chat> {
                val viewModel = viewModel {
                    ChatViewModel(
                        container.chatRepository,
                        container.pippiAi,
                        container.clock,
                        container.systemPromptRepository,
                        container.speechPlayerRepository,
                        container.voiceInputRepository
                    )
                }
                ChatEntry(
                    viewModel = viewModel,
                    onAuthenticated = {
                        if (backStack.last() != PippiChatRoute.Settings) {
                            backStack.add(PippiChatRoute.Settings)
                        }
                    }
                )
            }
            entry<PippiChatRoute.Settings> {
                val viewModel = viewModel { SettingsViewModel(container.systemPromptRepository) }
                // 裏に回したまま端末を渡されても設定画面に入れないよう、離れたら閉じて次は認証し直させる
                LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                    backStack.remove(PippiChatRoute.Settings)
                }
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { backStack.remove(PippiChatRoute.Settings) }
                )
            }
        }
    )
}

@Composable
private fun ChatEntry(viewModel: ChatViewModel, onAuthenticated: () -> Unit) {
    val context = LocalContext.current
    val authTitle = stringResource(R.string.settings_auth_title)
    var showsScreenLockRequired by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberAuthenticationLauncher { result ->
        if (result.isSuccess()) onAuthenticated()
    }
    ChatScreen(
        viewModel = viewModel,
        onSettingsClick = {
            // 知りたいのは画面ロックの有無なので、生体認証の登録状況が混ざる canAuthenticate ではなく isDeviceSecure で確かめる
            if (context.getSystemService(KeyguardManager::class.java).isDeviceSecure) {
                launcher.launch(
                    AuthenticationRequest.biometricRequest(authTitle, Biometric.Fallback.DeviceCredential) {
                        setMinStrength(Biometric.Strength.Class3())
                    }
                )
            } else {
                showsScreenLockRequired = true
            }
        }
    )
    if (showsScreenLockRequired) {
        ScreenLockRequiredDialog(onDismiss = { showsScreenLockRequired = false })
    }
}
