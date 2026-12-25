package com.vitantonio.nagauzzi.pippichat.ui.view.navigation

import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationRequest.Biometric
import androidx.biometric.AuthenticationResult
import androidx.biometric.AuthenticationResultLauncher
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.ui.view.component.ScreenLockRequiredDialog
import com.vitantonio.nagauzzi.pippichat.ui.view.screen.ChatScreen
import com.vitantonio.nagauzzi.pippichat.ui.view.screen.SettingsScreen
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.ChatViewModel
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.SettingsViewModel

@Composable
internal fun PippiChatNavigation(
    createChatViewModel: () -> ChatViewModel,
    createSettingsViewModel: () -> SettingsViewModel,
    isDeviceSecure: () -> Boolean,
    rememberAuthenticationLauncher: @Composable (onResult: (AuthenticationResult) -> Unit) -> AuthenticationResultLauncher,
    onForeground: () -> Unit,
    onBackground: () -> Unit,
) {
    // 画面が作り直されたときに設定画面が認証なしで復元されないよう、戻るスタックは保存しない
    val backStack = remember { mutableStateListOf<PippiChatRoute>(PippiChatRoute.Chat) }
    val currentOnForeground by rememberUpdatedState(onForeground)
    val currentOnBackground by rememberUpdatedState(onBackground)
    // 設定画面を開いている間はチャット画面が外れるので、どちらの画面から裏に回っても読み上げが止まるようここで見る
    LifecycleStartEffect(Unit) {
        currentOnForeground()
        onStopOrDispose { currentOnBackground() }
    }
    NavDisplay(
        backStack = backStack,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator()
        ),
        entryProvider = entryProvider {
            entry<PippiChatRoute.Chat> {
                val viewModel = viewModel { createChatViewModel() }
                ChatEntry(
                    viewModel = viewModel,
                    isDeviceSecure = isDeviceSecure,
                    rememberAuthenticationLauncher = rememberAuthenticationLauncher,
                    onAuthenticated = {
                        if (backStack.last() != PippiChatRoute.Settings) {
                            backStack.add(PippiChatRoute.Settings)
                        }
                    }
                )
            }
            entry<PippiChatRoute.Settings> {
                val viewModel = viewModel { createSettingsViewModel() }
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
private fun ChatEntry(
    viewModel: ChatViewModel,
    isDeviceSecure: () -> Boolean,
    rememberAuthenticationLauncher: @Composable (onResult: (AuthenticationResult) -> Unit) -> AuthenticationResultLauncher,
    onAuthenticated: () -> Unit,
) {
    val authTitle = stringResource(R.string.settings_auth_title)
    var showsScreenLockRequired by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberAuthenticationLauncher { result ->
        if (result.isSuccess()) onAuthenticated()
    }
    ChatScreen(
        viewModel = viewModel,
        onSettingsClick = {
            if (isDeviceSecure()) {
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
