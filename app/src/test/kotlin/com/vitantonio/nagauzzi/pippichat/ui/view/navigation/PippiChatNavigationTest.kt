package com.vitantonio.nagauzzi.pippichat.ui.view.navigation

import androidx.activity.ComponentActivity
import androidx.biometric.AuthenticationRequest
import androidx.biometric.AuthenticationResult
import androidx.biometric.AuthenticationResultLauncher
import androidx.biometric.BiometricPrompt
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.vitantonio.nagauzzi.pippichat.R
import com.vitantonio.nagauzzi.pippichat.data.repository.chat.DefaultChatRepository
import com.vitantonio.nagauzzi.pippichat.testing.InMemoryChatMessageDao
import com.vitantonio.nagauzzi.pippichat.testing.InMemorySystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.MutableClock
import com.vitantonio.nagauzzi.pippichat.testing.RecordingSpeechPlayerRepository
import com.vitantonio.nagauzzi.pippichat.testing.ScriptedPippiAi
import com.vitantonio.nagauzzi.pippichat.testing.ScriptedVoiceInputRepository
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.ChatViewModel
import com.vitantonio.nagauzzi.pippichat.ui.viewmodel.SettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class PippiChatNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `画面ロックが設定されているとき、歯車を押して認証が通れば、設定画面が開く`() {
        // Given
        val authentication = ScriptedAuthentication(succeeded)
        composeRule.setNavigation(authentication)
        composeRule.assertChatIsShown()

        // When
        composeRule.clickSettings()

        // Then
        assertEquals(1, authentication.launchCount)
        composeRule.assertSettingsIsShown()
    }

    @Test
    fun `画面ロックが設定されているとき、歯車を押して認証を取り消せば、チャット画面のままになる`() {
        // Given
        val authentication = ScriptedAuthentication(canceled)
        composeRule.setNavigation(authentication)

        // When
        composeRule.clickSettings()

        // Then
        assertEquals(1, authentication.launchCount)
        composeRule.assertChatIsShown()
    }

    @Test
    fun `画面ロックが設定されているとき、歯車を押して認証に失敗すれば、チャット画面のままになる`() {
        // Given
        val authentication = ScriptedAuthentication(lockedOut)
        composeRule.setNavigation(authentication)

        // When
        composeRule.clickSettings()

        // Then
        assertEquals(1, authentication.launchCount)
        composeRule.assertChatIsShown()
    }

    @Test
    fun `画面ロックが設定されていないとき、歯車を押せば、認証を求めずに案内のダイアログが出て、閉じるとチャット画面のままになる`() {
        // Given
        val authentication = ScriptedAuthentication(succeeded)
        composeRule.setNavigation(authentication, isDeviceSecure = false)

        // When
        composeRule.clickSettings()

        // Then
        composeRule.onNodeWithText(composeRule.string(R.string.screen_lock_required_title)).assertIsDisplayed()
        assertEquals(0, authentication.launchCount)

        // When
        composeRule.onNodeWithText(composeRule.string(R.string.screen_lock_required_close)).performClick()

        // Then
        composeRule.onNodeWithText(composeRule.string(R.string.screen_lock_required_title)).assertDoesNotExist()
        composeRule.assertChatIsShown()
    }

    @Test
    fun `設定画面を開いているとき、アプリが裏に回って前面に戻れば、設定画面が閉じてチャット画面になる`() {
        // Given
        composeRule.setNavigation(ScriptedAuthentication(succeeded))
        composeRule.clickSettings()
        composeRule.assertSettingsIsShown()

        // When
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        // Then
        composeRule.assertChatIsShown()
    }

    @Test
    fun `設定画面を開いているとき、アプリが裏に回れば裏に回ったことが、前面に戻れば前面に戻ったことが伝わる`() {
        // Given
        val events = mutableListOf<String>()
        composeRule.setNavigation(
            authentication = ScriptedAuthentication(succeeded),
            onForeground = { events += "foreground" },
            onBackground = { events += "background" }
        )
        composeRule.clickSettings()
        composeRule.assertSettingsIsShown()
        assertEquals(listOf("foreground"), events)

        // When
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)

        // Then
        assertEquals(listOf("foreground", "background"), events)

        // When
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        // Then
        assertEquals(listOf("foreground", "background", "foreground"), events)
    }
}

private typealias ActivityComposeRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

private val succeeded = AuthenticationResult.Success(null, BiometricPrompt.AUTHENTICATION_RESULT_TYPE_BIOMETRIC)
private val canceled = AuthenticationResult.Error(BiometricPrompt.ERROR_USER_CANCELED, "canceled")
private val lockedOut = AuthenticationResult.Error(BiometricPrompt.ERROR_LOCKOUT, "locked out")

private class ScriptedAuthentication(
    private val result: AuthenticationResult,
) {
    var launchCount = 0
        private set

    fun createLauncher(onResult: (AuthenticationResult) -> Unit) = object : AuthenticationResultLauncher {
        override fun launch(input: AuthenticationRequest) {
            launchCount++
            onResult(result)
        }

        override fun cancel() = Unit
    }
}

private fun ActivityComposeRule.setNavigation(
    authentication: ScriptedAuthentication,
    isDeviceSecure: Boolean = true,
    onForeground: () -> Unit = {},
    onBackground: () -> Unit = {},
) {
    val systemPromptRepository = InMemorySystemPromptRepository()
    val clock = MutableClock(Instant.parse("2026-12-16T09:00:00Z"))
    val chatRepository = DefaultChatRepository(
        InMemoryChatMessageDao(),
        ScriptedPippiAi(),
        systemPromptRepository,
        clock
    )
    setContent {
        PippiChatNavigation(
            createChatViewModel = {
                ChatViewModel(
                    chatRepository,
                    clock,
                    RecordingSpeechPlayerRepository(),
                    ScriptedVoiceInputRepository()
                )
            },
            createSettingsViewModel = { SettingsViewModel(systemPromptRepository) },
            isDeviceSecure = { isDeviceSecure },
            rememberAuthenticationLauncher = { onResult -> authentication.createLauncher(onResult) },
            onForeground = onForeground,
            onBackground = onBackground
        )
    }
}

private fun ActivityComposeRule.clickSettings() {
    onNodeWithContentDescription(string(R.string.settings)).performClick()
}

private fun ActivityComposeRule.assertChatIsShown() {
    onNodeWithContentDescription(string(R.string.settings)).assertIsDisplayed()
    onNodeWithText(string(R.string.settings_title)).assertDoesNotExist()
}

private fun ActivityComposeRule.assertSettingsIsShown() {
    onNodeWithText(string(R.string.settings_title)).assertIsDisplayed()
    onNodeWithContentDescription(string(R.string.settings)).assertDoesNotExist()
}

private fun ActivityComposeRule.string(id: Int): String = activity.getString(id)
