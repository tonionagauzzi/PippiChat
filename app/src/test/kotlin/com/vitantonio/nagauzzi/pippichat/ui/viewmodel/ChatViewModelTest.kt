@file:OptIn(ExperimentalCoroutinesApi::class)

package com.vitantonio.nagauzzi.pippichat.ui.viewmodel

import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.testing.InMemoryChatRepository
import com.vitantonio.nagauzzi.pippichat.testing.InMemorySystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.MainDispatcherExtension
import com.vitantonio.nagauzzi.pippichat.testing.MutableClock
import com.vitantonio.nagauzzi.pippichat.testing.RecordingSpeechPlayerRepository
import com.vitantonio.nagauzzi.pippichat.testing.ScriptedPippiAi
import com.vitantonio.nagauzzi.pippichat.testing.ScriptedVoiceInputRepository
import com.vitantonio.nagauzzi.pippichat.ui.view.model.ChatListItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.time.Instant

@ExtendWith(MainDispatcherExtension::class)
class ChatViewModelTest {
    private val fakes = Fakes()

    @Test
    @DisplayName("最初のあいさつが済んでいるとき、メッセージを送れば吹き出しが増えて返事待ちになる")
    fun addsBubbleAndWaitsForReplyWhenMessageIsSent() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)

        // When
        sendText(viewModel, "こんにちは")

        // Then
        val state = viewModel.uiState.value
        assertEquals(Sender.USER, viewModel.bubbles().last().sender)
        assertEquals("こんにちは", viewModel.bubbles().last().text)
        assertEquals("", state.input)
        assertTrue(state.isWaitingReply)
        assertFalse(state.canSend)
    }

    @Test
    @DisplayName("返事待ちのとき、AIの返事が届けばAIの吹き出しが増えて返事待ちが終わる")
    fun addsAiBubbleAndStopsWaitingWhenReplyArrives() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")

        // When
        respond(fakes.ai, success("こんにちは！"))

        // Then
        val last = viewModel.bubbles().last()
        assertEquals(Sender.AI_ASSISTANT, last.sender)
        assertEquals("こんにちは！", last.text)
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals(DEFAULT_SYSTEM_PROMPT, fakes.aiCalls.last().systemPrompt)
    }

    @Test
    @DisplayName("返事待ちのとき、AIの返事が届けば表示用と読み上げ用の文が保存される")
    fun savesDisplayTextAndSpeechTextWhenReplyArrives() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こうえん いった")

        // When
        respond(fakes.ai, AiResult.Success(displayText = "こうえんだね", speechText = "公園だね"))

        // Then
        val messages = fakes.messages()
        assertEquals("こうえんだね", messages.last().text)
        assertEquals("公園だね", messages.last().speechText)
        assertEquals(null, messages[1].speechText)
    }

    @Test
    @DisplayName("入力が140文字を超えるとき、送れば先頭の140文字だけが送られる")
    fun sendsOnlyFirst140Characters() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)

        // When
        sendText(viewModel, "あ".repeat(141))

        // Then
        assertEquals("あ".repeat(140), viewModel.bubbles().last().text)
    }

    @Test
    @DisplayName("絵文字を141個入力すれば、1個を1文字と数えて140個までになる")
    fun countsEmojiAsOneCharacterInInputLimit() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)

        // When
        viewModel.onInputChange("🍎".repeat(141))
        runCurrent()

        // Then
        assertEquals("🍎".repeat(140), viewModel.uiState.value.input)
    }

    @Test
    @DisplayName("入力が空白だけのとき、送っても吹き出しは増えず返事待ちにならない")
    fun doesNotSendBlankInput() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)

        // When
        sendText(viewModel, "  ")

        // Then
        assertEquals(1, viewModel.bubbles().size)
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    @DisplayName("返事待ちのとき、次のメッセージを送っても送られず入力欄に残る")
    fun keepsNextMessageInInputWhileWaitingForReply() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "いち")

        // When
        sendText(viewModel, "に")

        // Then
        assertEquals(listOf("やっほー", "いち"), viewModel.bubbles().map { it.text })
        assertEquals("に", viewModel.uiState.value.input)
        assertFalse(viewModel.uiState.value.canSend)
        assertEquals(2, fakes.aiCalls.size)
    }

    @Test
    @DisplayName("返事待ちのとき、停止すれば再送の印だけが付き、遅れて届いた返事は無視される")
    fun marksMessageAsFailedAndIgnoresLateReplyWhenCanceled() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")

        // When
        viewModel.cancel()
        runCurrent()

        // Then
        val state = viewModel.uiState.value
        val last = viewModel.bubbles().last()
        assertEquals("こんにちは", last.text)
        assertTrue(last.failed)
        assertFalse(state.isWaitingReply)
        assertFalse(state.showsNotice)

        // When
        respond(fakes.ai, success("おそいへんじ"))

        // Then
        assertEquals("こんにちは", viewModel.bubbles().last().text)
    }

    @Test
    @DisplayName("返事待ちのとき、返事の取得に失敗すれば再送の印とお知らせが出る")
    fun showsFailedMarkAndNoticeWhenReplyFails() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")

        // When
        respond(fakes.ai, AiResult.Failure(Reason.OTHER))

        // Then
        val state = viewModel.uiState.value
        assertTrue(viewModel.bubbles().last().failed)
        assertFalse(state.isWaitingReply)
        assertTrue(state.showsNotice)
    }

    @Test
    @DisplayName("返事の取得に失敗したとき、再送して返事が届けば再送の印とお知らせが消える")
    fun clearsFailedMarkAndNoticeWhenResendSucceeds() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")
        respond(fakes.ai, AiResult.Failure(Reason.OTHER))
        val failedId = viewModel.bubbles().last().id

        // When
        viewModel.resend(failedId)
        runCurrent()

        // Then
        assertTrue(viewModel.uiState.value.isWaitingReply)

        // When
        respond(fakes.ai, success("こんにちは！"))

        // Then
        val state = viewModel.uiState.value
        assertEquals(listOf("やっほー", "こんにちは", "こんにちは！"), viewModel.bubbles().map { it.text })
        assertTrue(viewModel.bubbles().none { it.failed })
        assertFalse(state.showsNotice)
        assertEquals(
            "こんにちは",
            fakes.aiCalls
                .last()
                .history
                .last()
                .text
        )
    }

    @Test
    @DisplayName("失敗のあとに会話が続いたとき、再送すれば今の時刻で末尾に移る")
    fun movesResentMessageToEndWithCurrentTime() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "いち")
        respond(fakes.ai, AiResult.Failure(Reason.OTHER))
        val failedId = viewModel.bubbles().last().id
        sendText(viewModel, "に")
        respond(fakes.ai, success("にだね"))
        fakes.clock.now = fakes.clock.now.plusSeconds(120)

        // When
        viewModel.resend(failedId)
        runCurrent()

        // Then
        val messages = fakes.messages()
        assertEquals(listOf("やっほー", "に", "にだね", "いち"), messages.map { it.text })
        assertEquals(fakes.clock.now, messages.last().sentAt)
        assertFalse(messages.last().failed)
    }

    @Test
    @DisplayName("返事待ちのとき、失敗したメッセージを再送しても何も変わらない")
    fun ignoresResendWhileWaitingForReply() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "いち")
        viewModel.cancel()
        runCurrent()
        val failedId = viewModel.bubbles().last().id
        sendText(viewModel, "に")

        // When
        viewModel.resend(failedId)
        runCurrent()

        // Then
        assertEquals(listOf("やっほー", "いち", "に"), viewModel.bubbles().map { it.text })
        assertTrue(viewModel.bubbles()[1].failed)
    }

    @Test
    @DisplayName("返事待ちのとき、ブロックされれば吹き出しが消えて文が入力欄に戻りお知らせが出る")
    fun restoresInputAndShowsNoticeWhenMessageIsBlocked() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "わるいことば")

        // When
        respond(fakes.ai, AiResult.Failure(Reason.BLOCKED))

        // Then
        val state = viewModel.uiState.value
        assertEquals(listOf("やっほー"), viewModel.bubbles().map { it.text })
        assertTrue(viewModel.bubbles().none { it.failed })
        assertEquals("わるいことば", state.input)
        assertTrue(state.showsNotice)
        assertFalse(state.isWaitingReply)
    }

    @Test
    @DisplayName("履歴が空のとき、画面を開けばAIに最初のあいさつを求める")
    fun requestsGreetingWhenHistoryIsEmpty() = runTest {
        // When
        val viewModel = createViewModel(fakes)

        // Then
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertEquals(emptyList<Any>(), fakes.aiCalls.single().history)
        assertEquals(DEFAULT_SYSTEM_PROMPT, fakes.aiCalls.single().systemPrompt)

        // When
        respond(fakes.ai, success("やっほー"))

        // Then
        assertEquals(Sender.AI_ASSISTANT, viewModel.bubbles().single().sender)
        assertEquals("やっほー", viewModel.bubbles().single().text)
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    @DisplayName("履歴があるとき、画面を開いても最初のあいさつを求めない")
    fun doesNotRequestGreetingWhenHistoryExists() = runTest {
        // Given
        fakes.repository.add(Sender.AI_ASSISTANT, "やっほー", fakes.clock.now)

        // When
        val viewModel = createViewModel(fakes)

        // Then
        assertTrue(fakes.aiCalls.isEmpty())
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals(1, viewModel.bubbles().size)
    }

    @Test
    @DisplayName("最初のあいさつに失敗したとき、再試行して返事が届けばお知らせと再試行の案内が消える")
    fun clearsNoticeAndGreetingRetryWhenRetrySucceeds() = runTest {
        // Given/When
        val viewModel = createViewModelAfterFailedGreeting(fakes)

        // Then
        assertTrue(viewModel.uiState.value.showsNotice)
        assertTrue(viewModel.uiState.value.showsGreetingRetry)
        assertFalse(viewModel.uiState.value.isWaitingReply)

        // When
        viewModel.retryGreeting()
        runCurrent()

        // Then
        assertFalse(viewModel.uiState.value.showsGreetingRetry)

        // When
        respond(fakes.ai, success("やっほー"))

        // Then
        val state = viewModel.uiState.value
        assertFalse(state.showsNotice)
        assertFalse(state.showsGreetingRetry)
        assertEquals("やっほー", viewModel.bubbles().single().text)
    }

    @Test
    @DisplayName("最初のあいさつを待つとき、ブロックされればお知らせと再試行の案内が出る")
    fun showsNoticeAndGreetingRetryWhenGreetingIsBlocked() = runTest {
        // Given
        val viewModel = createViewModel(fakes)

        // When
        respond(fakes.ai, AiResult.Failure(Reason.BLOCKED))

        // Then
        assertTrue(viewModel.uiState.value.showsNotice)
        assertTrue(viewModel.uiState.value.showsGreetingRetry)
    }

    @Test
    @DisplayName("最初のあいさつを待つとき、停止すればお知らせは出ず再試行の案内だけが出る")
    fun showsOnlyGreetingRetryWhenGreetingIsCanceled() = runTest {
        // Given
        val viewModel = createViewModel(fakes)

        // When
        viewModel.cancel()
        runCurrent()

        // Then
        assertFalse(viewModel.uiState.value.showsNotice)
        assertTrue(viewModel.uiState.value.showsGreetingRetry)
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    @DisplayName("最初のあいさつに失敗したとき、自分から送ればお知らせと再試行の案内が消えて返事待ちになる")
    fun clearsNoticeAndGreetingRetryWhenUserSendsMessage() = runTest {
        // Given
        val viewModel = createViewModelAfterFailedGreeting(fakes)

        // When
        sendText(viewModel, "こんにちは")

        // Then
        val state = viewModel.uiState.value
        assertEquals("こんにちは", viewModel.bubbles().single().text)
        assertFalse(state.showsGreetingRetry)
        assertFalse(state.showsNotice)
        assertTrue(state.isWaitingReply)
        assertEquals(
            "こんにちは",
            fakes.aiCalls
                .last()
                .history
                .single()
                .text
        )
    }

    @Test
    @DisplayName("履歴が20件を超えるとき、メッセージを送れば最新の20件だけがAIに渡される")
    fun passesOnlyLatest20MessagesToAi() = runTest {
        // Given
        repeat(25) { fakes.repository.add(if (it % 2 == 0) Sender.AI_ASSISTANT else Sender.USER, "$it", fakes.clock.now) }
        val viewModel = createViewModel(fakes)

        // When
        sendText(viewModel, "さいご")

        // Then
        val history = fakes.aiCalls.single().history
        assertEquals(20, history.size)
        assertEquals((6..24).map { "$it" } + "さいご", history.map { it.text })
    }

    @Test
    @DisplayName("時計の地域が東京のとき、最初のあいさつが届けば東京の日付と時刻で表示される")
    fun showsDateAndTimeInClockZone() = runTest {
        // Given
        fakes.clock.now = Instant.parse("2026-12-15T15:30:00Z")

        // When
        val viewModel = createViewModelAfterGreeting(fakes)

        // Then
        assertEquals(
            "12/16",
            (
                viewModel.uiState.value.items
                    .first() as ChatListItem.DateSeparator
            ).label
        )
        assertEquals("00:30", viewModel.bubbles().single().time)
    }

    @Test
    @DisplayName("会話の途中でプロンプトを保存したとき、メッセージを送れば新しいプロンプトで返事を求める")
    fun usesNewPromptSavedDuringConversation() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        fakes.systemPromptRepository.save("あたらしい プロンプト")

        // When
        sendText(viewModel, "こんにちは")

        // Then
        assertEquals("あたらしい プロンプト", fakes.aiCalls.last().systemPrompt)
    }

    @Test
    @DisplayName("プロンプトを保存済みのとき、画面を開けばそのプロンプトで最初のあいさつを求める")
    fun requestsGreetingWithSavedPrompt() = runTest {
        // Given
        fakes.systemPromptRepository.save("あたらしい プロンプト")

        // When
        createViewModel(fakes)

        // Then
        assertEquals("あたらしい プロンプト", fakes.aiCalls.single().systemPrompt)
    }

    @Test
    @DisplayName("会話の履歴があるとき、プロンプトを保存しても履歴は残る")
    fun keepsHistoryWhenPromptIsSaved() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")
        respond(fakes.ai, success("こんにちは！"))

        // When
        fakes.systemPromptRepository.save("あたらしい プロンプト")
        runCurrent()

        // Then
        assertEquals(listOf("やっほー", "こんにちは", "こんにちは！"), viewModel.bubbles().map { it.text })
    }

    @Test
    @DisplayName("会話の履歴があるとき、新しいチャットを始めれば履歴が消えて最初のあいさつからやり直しになる")
    fun clearsHistoryAndRequestsGreetingAgainWhenNewChatStarts() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")
        respond(fakes.ai, success("こんにちは！"))

        // When
        viewModel.startNewChat()
        runCurrent()

        // Then
        assertTrue(fakes.messages().isEmpty())
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertEquals(emptyList<Any>(), fakes.aiCalls.last().history)

        // When
        respond(fakes.ai, success("またあえたね"))

        // Then
        assertEquals(listOf("またあえたね"), viewModel.bubbles().map { it.text })
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    @DisplayName("返事待ちのとき、新しいチャットを始めれば遅れて届いた返事は履歴に入らない")
    fun ignoresLateReplyAfterNewChatStarts() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")
        val pending = fakes.aiCalls.last()

        // When
        viewModel.startNewChat()
        runCurrent()
        pending.result.complete(success("おそいへんじ"))
        runCurrent()

        // Then
        assertTrue(fakes.messages().isEmpty())
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertFalse(viewModel.uiState.value.showsGreetingRetry)
        assertEquals(emptyList<Any>(), fakes.aiCalls.last().history)
    }

    @Test
    @DisplayName("最初のあいさつに失敗したとき、新しいチャットを始めればお知らせと再試行の案内が消えてあいさつを求め直す")
    fun clearsNoticeAndRequestsGreetingAgainWhenNewChatStartsAfterFailure() = runTest {
        // Given
        val viewModel = createViewModelAfterFailedGreeting(fakes)

        // When
        viewModel.startNewChat()
        runCurrent()

        // Then
        assertFalse(viewModel.uiState.value.showsNotice)
        assertFalse(viewModel.uiState.value.showsGreetingRetry)
        assertEquals(2, fakes.aiCalls.size)
    }

    @Test
    @DisplayName("ブロックされて履歴が空になっても、最初のあいさつを求め直さない")
    fun doesNotRequestGreetingAgainWhenBlockedMessageEmptiesHistory() = runTest {
        // Given
        val viewModel = createViewModelAfterFailedGreeting(fakes)
        sendText(viewModel, "わるいことば")

        // When
        respond(fakes.ai, AiResult.Failure(Reason.BLOCKED))

        // Then
        assertTrue(fakes.messages().isEmpty())
        assertEquals(2, fakes.aiCalls.size)
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals("わるいことば", viewModel.uiState.value.input)
    }

    @Test
    @DisplayName("履歴が空のとき、最初のあいさつが届けば読み上げ用の文で読み上げる")
    fun speaksGreetingWhenItArrives() = runTest {
        // Given
        createViewModel(fakes)

        // When
        respond(fakes.ai, AiResult.Success(displayText = "きょうはなにをしたの？", speechText = "今日は何をしたの？"))

        // Then
        assertEquals(listOf("今日は何をしたの？"), fakes.speechPlayerRepository.spokenTexts)
    }

    @Test
    @DisplayName("返事待ちのとき、AIの返事が届けば読み上げ用の文で読み上げる")
    fun speaksReplyWhenItArrives() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こうえん いった")
        fakes.speechPlayerRepository.spokenTexts.clear()

        // When
        respond(fakes.ai, AiResult.Success(displayText = "こうえんだね", speechText = "公園だね"))

        // Then
        assertEquals(listOf("公園だね"), fakes.speechPlayerRepository.spokenTexts)
    }

    @Test
    @DisplayName("返事待ちのとき、返事の取得に失敗すれば何も読み上げない")
    fun speaksNothingWhenReplyFails() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")
        fakes.speechPlayerRepository.spokenTexts.clear()

        // When
        respond(fakes.ai, AiResult.Failure(Reason.OTHER))

        // Then
        assertEquals(emptyList<String>(), fakes.speechPlayerRepository.spokenTexts)
    }

    @Test
    @DisplayName("履歴があるとき、画面を開いただけでは読み上げない")
    fun speaksNothingWhenHistoryIsShown() = runTest {
        // Given
        fakes.repository.add(Sender.AI_ASSISTANT, "こうえんだね", fakes.clock.now, speechText = "公園だね")

        // When
        createViewModel(fakes)

        // Then
        assertEquals(emptyList<String>(), fakes.speechPlayerRepository.spokenTexts)
    }

    @Test
    @DisplayName("AIの吹き出しがあるとき、その吹き出しを押せば読み上げ用の文で読み上げる")
    fun speaksSpeechTextWhenAiBubbleIsPressed() = runTest {
        // Given
        val message = fakes.repository.add(Sender.AI_ASSISTANT, "こうえんだね", fakes.clock.now, speechText = "公園だね")
        fakes.repository.add(Sender.AI_ASSISTANT, "またね", fakes.clock.now, speechText = "またね")
        val viewModel = createViewModel(fakes)

        // When
        viewModel.speakAgain(message.id)
        runCurrent()

        // Then
        assertEquals(listOf("公園だね"), fakes.speechPlayerRepository.spokenTexts)
    }

    @Test
    @DisplayName("子どもの吹き出しがあるとき、その吹き出しを指定しても読み上げない")
    fun speaksNothingWhenUserBubbleIsPressed() = runTest {
        // Given
        val message = fakes.repository.add(Sender.USER, "こんにちは", fakes.clock.now)
        val viewModel = createViewModel(fakes)

        // When
        viewModel.speakAgain(message.id)
        runCurrent()

        // Then
        assertEquals(emptyList<String>(), fakes.speechPlayerRepository.spokenTexts)
    }

    @Test
    @DisplayName("返事を読み上げているとき、新しいチャットを始めれば読み上げが止まる")
    fun stopsSpeakingWhenNewChatStarts() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)

        // When
        viewModel.startNewChat()
        runCurrent()

        // Then
        assertEquals(1, fakes.speechPlayerRepository.stopCount)
    }

    @Test
    @DisplayName("入力欄が空のとき、聞き取りを始めれば聞き取り中になり読み上げが止まる")
    fun stopsSpeakingAndListensWhenListeningStarts() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        assertEquals(InputButton.START_LISTENING, viewModel.uiState.value.inputButton)

        // When
        startListening(viewModel)

        // Then
        val state = viewModel.uiState.value
        assertTrue(state.isListening)
        assertEquals(InputButton.STOP_LISTENING, state.inputButton)
        assertTrue(fakes.voiceInputRepository.isListening)
        assertEquals(1, fakes.speechPlayerRepository.stopCount)
    }

    @Test
    @DisplayName("聞き取り中のとき、文が続けて届けば漢字まじりのまま入力欄の文が伸び、送らずに聞き取りが続く")
    fun growsInputWhileListeningWithoutSending() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)
        hear(fakes.voiceInputRepository, "公園に行った")
        assertEquals("公園に行った", viewModel.uiState.value.input)

        // When
        hear(fakes.voiceInputRepository, "公園に行ったブランコした")

        // Then
        val state = viewModel.uiState.value
        assertEquals("公園に行ったブランコした", state.input)
        assertTrue(state.isListening)
        assertEquals(InputButton.STOP_LISTENING, state.inputButton)
        assertEquals(1, viewModel.bubbles().size)
    }

    @Test
    @DisplayName("聞き取り中のとき、140文字を超える文が届けば先頭の140文字だけが入力欄に入り、聞き取りは続く")
    fun limitsHeardTextTo140Characters() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)

        // When
        hear(fakes.voiceInputRepository, "あ".repeat(141))

        // Then
        assertEquals("あ".repeat(140), viewModel.uiState.value.input)
        assertTrue(viewModel.uiState.value.isListening)
    }

    @Test
    @DisplayName("聞き取った文が入力欄にあるとき、止めれば文が残って送れるようになり、遅れて届いた文は入らない")
    fun keepsHeardTextWhenListeningIsStopped() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)
        hear(fakes.voiceInputRepository, "公園に行った")

        // When
        viewModel.stopListening()
        hear(fakes.voiceInputRepository, "公園に行ったブランコした")

        // Then
        val state = viewModel.uiState.value
        assertEquals("公園に行った", state.input)
        assertFalse(state.isListening)
        assertFalse(fakes.voiceInputRepository.isListening)
        assertEquals(InputButton.SEND, state.inputButton)
        assertTrue(state.canSend)
    }

    @Test
    @DisplayName("何も聞き取っていないとき、止めれば入力欄は空のままで、もう一度聞き取りを始められる")
    fun keepsInputEmptyWhenStoppedBeforeHearing() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)

        // When
        viewModel.stopListening()
        runCurrent()

        // Then
        val state = viewModel.uiState.value
        assertEquals("", state.input)
        assertFalse(state.isListening)
        assertEquals(InputButton.START_LISTENING, state.inputButton)
    }

    @Test
    @DisplayName("聞き取った文が入力欄にあるとき、音声認識の側から終われば文が残り、案内文は出ない")
    fun keepsHeardTextWhenRecognitionEnds() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)
        hear(fakes.voiceInputRepository, "公園に行った")

        // When
        fakes.voiceInputRepository.finish()
        runCurrent()

        // Then
        val state = viewModel.uiState.value
        assertEquals("公園に行った", state.input)
        assertFalse(state.isListening)
        assertFalse(state.showsNotice)
    }

    @Test
    @DisplayName("聞き取り中のとき、キーボードで打てば聞き取りを終えて打った文を残す")
    fun keepsTypedTextAndStopsListeningWhenUserTypes() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)
        hear(fakes.voiceInputRepository, "公園に行った")

        // When
        viewModel.onInputChange("公園に行ったよ")
        hear(fakes.voiceInputRepository, "公園に行ったブランコした")

        // Then
        val state = viewModel.uiState.value
        assertEquals("公園に行ったよ", state.input)
        assertFalse(state.isListening)
        assertEquals(InputButton.SEND, state.inputButton)
    }

    @Test
    @DisplayName("入力欄に文があるとき、聞き取りを始めようとしても始まらず文が残る")
    fun doesNotListenWhenInputHasText() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        viewModel.onInputChange("こんにちは")
        runCurrent()

        // When
        startListening(viewModel)

        // Then
        val state = viewModel.uiState.value
        assertFalse(fakes.voiceInputRepository.isListening)
        assertEquals("こんにちは", state.input)
        assertEquals(InputButton.SEND, state.inputButton)
    }

    @Test
    @DisplayName("返事待ちのとき、聞き取りを始めようとしても始まらず、マイクのボタンも出ない")
    fun doesNotListenWhileWaitingForReply() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")

        // When
        startListening(viewModel)

        // Then
        assertFalse(fakes.voiceInputRepository.isListening)
        assertEquals(InputButton.SEND, viewModel.uiState.value.inputButton)
    }

    @Test
    @DisplayName("聞き取り中のとき、失敗したメッセージを再送すれば聞き取りを終える")
    fun stopsListeningWhenMessageIsResent() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        sendText(viewModel, "こんにちは")
        respond(fakes.ai, AiResult.Failure(Reason.OTHER))
        startListening(viewModel)

        // When
        viewModel.resend(viewModel.bubbles().last().id)
        runCurrent()

        // Then
        assertFalse(fakes.voiceInputRepository.isListening)
        assertFalse(viewModel.uiState.value.isListening)
        assertTrue(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    @DisplayName("聞き取り中のとき、AIの吹き出しを押せば聞き取りを終えて読み上げる")
    fun stopsListeningAndSpeaksWhenAiBubbleIsPressed() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)
        fakes.speechPlayerRepository.spokenTexts.clear()

        // When
        viewModel.speakAgain(viewModel.bubbles().single().id)
        runCurrent()

        // Then
        assertFalse(fakes.voiceInputRepository.isListening)
        assertFalse(viewModel.uiState.value.isListening)
        assertEquals(listOf("やっほー（読み上げ用）"), fakes.speechPlayerRepository.spokenTexts)
    }

    @Test
    @DisplayName("聞き取り中のとき、新しいチャットを始めれば聞き取りを終える")
    fun stopsListeningWhenNewChatStarts() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)

        // When
        viewModel.startNewChat()
        runCurrent()

        // Then
        assertFalse(fakes.voiceInputRepository.isListening)
        assertFalse(viewModel.uiState.value.isListening)
    }

    @Test
    @DisplayName("音声認識が使えない端末のとき、画面を開けばマイクではなく送信ボタンが出る")
    fun showsSendButtonWhenVoiceInputIsUnavailable() = runTest {
        // Given
        fakes.voiceInputRepository.isAvailable.value = false

        // When
        val viewModel = createViewModelAfterGreeting(fakes)

        // Then
        val state = viewModel.uiState.value
        assertEquals(InputButton.SEND, state.inputButton)
        assertFalse(state.canSend)
    }

    @Test
    @DisplayName("聞き取り中のとき、音声認識が使えないと分かって終われば、マイクではなく送信ボタンが出る")
    fun showsSendButtonWhenVoiceInputBecomesUnavailable() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        startListening(viewModel)

        // When
        fakes.voiceInputRepository.isAvailable.value = false
        fakes.voiceInputRepository.finish()
        runCurrent()

        // Then
        val state = viewModel.uiState.value
        assertFalse(state.isListening)
        assertEquals(InputButton.SEND, state.inputButton)
    }

    @Test
    @DisplayName("聞き取っていないとき、音声認識が使えなくなれば、マイクが消えて送信ボタンが出る")
    fun hidesMicrophoneWhenVoiceInputBecomesUnavailableWhileNotListening() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting(fakes)
        assertEquals(InputButton.START_LISTENING, viewModel.uiState.value.inputButton)

        // When
        fakes.voiceInputRepository.isAvailable.value = false
        runCurrent()

        // Then
        val state = viewModel.uiState.value
        assertFalse(state.isVoiceInputAvailable)
        assertEquals(InputButton.SEND, state.inputButton)
    }
}

private class Fakes {
    val clock = MutableClock(Instant.parse("2026-12-16T01:00:00Z"))
    val repository = InMemoryChatRepository()
    val ai = ScriptedPippiAi()
    val systemPromptRepository = InMemorySystemPromptRepository()
    val speechPlayerRepository = RecordingSpeechPlayerRepository()
    val voiceInputRepository = ScriptedVoiceInputRepository()
    val aiCalls get() = ai.calls

    suspend fun messages() = repository.messages.first()
}

private fun TestScope.createViewModel(fakes: Fakes): ChatViewModel {
    val viewModel = ChatViewModel(
        fakes.repository,
        fakes.ai,
        fakes.clock,
        fakes.systemPromptRepository,
        fakes.speechPlayerRepository,
        fakes.voiceInputRepository
    )
    runCurrent()
    return viewModel
}

private fun TestScope.createViewModelAfterGreeting(fakes: Fakes): ChatViewModel {
    val viewModel = createViewModel(fakes)
    respond(fakes.ai, success("やっほー"))
    return viewModel
}

private fun TestScope.createViewModelAfterFailedGreeting(fakes: Fakes): ChatViewModel {
    val viewModel = createViewModel(fakes)
    respond(fakes.ai, AiResult.Failure(Reason.OTHER))
    return viewModel
}

private fun ChatViewModel.bubbles() = uiState.value.items.filterIsInstance<ChatListItem.Bubble>()

private fun success(displayText: String) = AiResult.Success(displayText = displayText, speechText = "$displayText（読み上げ用）")

private fun TestScope.respond(ai: ScriptedPippiAi, result: AiResult) {
    ai.respond(result)
    runCurrent()
}

private fun TestScope.sendText(viewModel: ChatViewModel, text: String) {
    viewModel.onInputChange(text)
    viewModel.send()
    runCurrent()
}

private fun TestScope.startListening(viewModel: ChatViewModel) {
    viewModel.startListening()
    runCurrent()
}

private fun TestScope.hear(voiceInputRepository: ScriptedVoiceInputRepository, text: String) {
    voiceInputRepository.hear(text)
    runCurrent()
}
