@file:OptIn(ExperimentalCoroutinesApi::class)

package com.vitantonio.nagauzzi.pippichat.viewmodel

import com.vitantonio.nagauzzi.pippichat.ai.AiResult
import com.vitantonio.nagauzzi.pippichat.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.model.Sender
import com.vitantonio.nagauzzi.pippichat.testing.InMemoryChatRepository
import com.vitantonio.nagauzzi.pippichat.testing.InMemorySystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.MainDispatcherExtension
import com.vitantonio.nagauzzi.pippichat.testing.MutableClock
import com.vitantonio.nagauzzi.pippichat.testing.ScriptedPippiAi
import com.vitantonio.nagauzzi.pippichat.view.model.ChatListItem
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
import org.junit.jupiter.api.extension.RegisterExtension
import java.time.Instant

class ChatViewModelTest {
    @JvmField
    @RegisterExtension
    val mainDispatcherExtension = MainDispatcherExtension()

    private val clock = MutableClock(Instant.parse("2026-12-16T01:00:00Z"))
    private val repository = InMemoryChatRepository()
    private val ai = ScriptedPippiAi()
    private val systemPromptRepository = InMemorySystemPromptRepository()

    @Test
    @DisplayName("最初のあいさつが済んでいるとき、メッセージを送れば吹き出しが増えて返事待ちになる")
    fun addsBubbleAndWaitsForReplyWhenMessageIsSent() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()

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
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")

        // When
        respond(ai, AiResult.Success("こんにちは！"))

        // Then
        val last = viewModel.bubbles().last()
        assertEquals(Sender.AI_ASSISTANT, last.sender)
        assertEquals("こんにちは！", last.text)
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals(DEFAULT_SYSTEM_PROMPT, ai.calls.last().systemPrompt)
    }

    @Test
    @DisplayName("入力が140文字を超えるとき、送れば先頭の140文字だけが送られる")
    fun sendsOnlyFirst140Characters() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()

        // When
        sendText(viewModel, "あ".repeat(141))

        // Then
        assertEquals("あ".repeat(140), viewModel.bubbles().last().text)
    }

    @Test
    @DisplayName("絵文字を141個入力すれば、1個を1文字と数えて140個までになる")
    fun countsEmojiAsOneCharacterInInputLimit() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()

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
        val viewModel = createViewModelAfterGreeting()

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
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "いち")

        // When
        sendText(viewModel, "に")

        // Then
        assertEquals(listOf("やっほー", "いち"), viewModel.bubbles().map { it.text })
        assertEquals("に", viewModel.uiState.value.input)
        assertFalse(viewModel.uiState.value.canSend)
        assertEquals(2, ai.calls.size)
    }

    @Test
    @DisplayName("返事待ちのとき、停止すれば再送の印だけが付き、遅れて届いた返事は無視される")
    fun marksMessageAsFailedAndIgnoresLateReplyWhenCanceled() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()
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
        respond(ai, AiResult.Success("おそい へんじ"))

        // Then
        assertEquals("こんにちは", viewModel.bubbles().last().text)
    }

    @Test
    @DisplayName("返事待ちのとき、返事の取得に失敗すれば再送の印とお知らせが出る")
    fun showsFailedMarkAndNoticeWhenReplyFails() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")

        // When
        respond(ai, AiResult.Failure(Reason.OTHER))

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
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        respond(ai, AiResult.Failure(Reason.OTHER))
        val failedId = viewModel.bubbles().last().id

        // When
        viewModel.resend(failedId)
        runCurrent()

        // Then
        assertTrue(viewModel.uiState.value.isWaitingReply)

        // When
        respond(ai, AiResult.Success("こんにちは！"))

        // Then
        val state = viewModel.uiState.value
        assertEquals(listOf("やっほー", "こんにちは", "こんにちは！"), viewModel.bubbles().map { it.text })
        assertTrue(viewModel.bubbles().none { it.failed })
        assertFalse(state.showsNotice)
        assertEquals(
            "こんにちは",
            ai.calls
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
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "いち")
        respond(ai, AiResult.Failure(Reason.OTHER))
        val failedId = viewModel.bubbles().last().id
        sendText(viewModel, "に")
        respond(ai, AiResult.Success("にだね"))
        clock.now = clock.now.plusSeconds(120)

        // When
        viewModel.resend(failedId)
        runCurrent()

        // Then
        val messages = repository.messages.first()
        assertEquals(listOf("やっほー", "に", "にだね", "いち"), messages.map { it.text })
        assertEquals(clock.now, messages.last().sentAt)
        assertFalse(messages.last().failed)
    }

    @Test
    @DisplayName("返事待ちのとき、失敗したメッセージを再送しても何も変わらない")
    fun ignoresResendWhileWaitingForReply() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()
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
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "わるいことば")

        // When
        respond(ai, AiResult.Failure(Reason.BLOCKED))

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
        val viewModel = createViewModel()
        runCurrent()

        // Then
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertEquals(emptyList<Any>(), ai.calls.single().history)
        assertEquals(DEFAULT_SYSTEM_PROMPT, ai.calls.single().systemPrompt)

        // When
        respond(ai, AiResult.Success("やっほー"))

        // Then
        assertEquals(Sender.AI_ASSISTANT, viewModel.bubbles().single().sender)
        assertEquals("やっほー", viewModel.bubbles().single().text)
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    @DisplayName("履歴があるとき、画面を開いても最初のあいさつを求めない")
    fun doesNotRequestGreetingWhenHistoryExists() = runTest {
        // Given
        repository.add(Sender.AI_ASSISTANT, "やっほー", clock.now)

        // When
        val viewModel = createViewModel()
        runCurrent()

        // Then
        assertTrue(ai.calls.isEmpty())
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals(1, viewModel.bubbles().size)
    }

    @Test
    @DisplayName("最初のあいさつに失敗したとき、再試行して返事が届けばお知らせと再試行の案内が消える")
    fun clearsNoticeAndGreetingRetryWhenRetrySucceeds() = runTest {
        // Given/When
        val viewModel = createViewModelAfterFailedGreeting()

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
        respond(ai, AiResult.Success("やっほー"))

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
        val viewModel = createViewModel()
        runCurrent()

        // When
        respond(ai, AiResult.Failure(Reason.BLOCKED))

        // Then
        assertTrue(viewModel.uiState.value.showsNotice)
        assertTrue(viewModel.uiState.value.showsGreetingRetry)
    }

    @Test
    @DisplayName("最初のあいさつを待つとき、停止すればお知らせは出ず再試行の案内だけが出る")
    fun showsOnlyGreetingRetryWhenGreetingIsCanceled() = runTest {
        // Given
        val viewModel = createViewModel()
        runCurrent()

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
        val viewModel = createViewModelAfterFailedGreeting()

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
            ai.calls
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
        repeat(25) { repository.add(if (it % 2 == 0) Sender.AI_ASSISTANT else Sender.USER, "$it", clock.now) }
        val viewModel = createViewModel()
        runCurrent()

        // When
        sendText(viewModel, "さいご")

        // Then
        val history = ai.calls.single().history
        assertEquals(20, history.size)
        assertEquals((6..24).map { "$it" } + "さいご", history.map { it.text })
    }

    @Test
    @DisplayName("時計の地域が東京のとき、最初のあいさつが届けば東京の日付と時刻で表示される")
    fun showsDateAndTimeInClockZone() = runTest {
        // Given
        clock.now = Instant.parse("2026-12-15T15:30:00Z")

        // When
        val viewModel = createViewModelAfterGreeting()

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
        val viewModel = createViewModelAfterGreeting()
        systemPromptRepository.save("あたらしい プロンプト")

        // When
        sendText(viewModel, "こんにちは")

        // Then
        assertEquals("あたらしい プロンプト", ai.calls.last().systemPrompt)
    }

    @Test
    @DisplayName("プロンプトを保存済みのとき、画面を開けばそのプロンプトで最初のあいさつを求める")
    fun requestsGreetingWithSavedPrompt() = runTest {
        // Given
        systemPromptRepository.save("あたらしい プロンプト")

        // When
        createViewModel()
        runCurrent()

        // Then
        assertEquals("あたらしい プロンプト", ai.calls.single().systemPrompt)
    }

    @Test
    @DisplayName("会話の履歴があるとき、プロンプトを保存しても履歴は残る")
    fun keepsHistoryWhenPromptIsSaved() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        respond(ai, AiResult.Success("こんにちは！"))

        // When
        systemPromptRepository.save("あたらしい プロンプト")
        runCurrent()

        // Then
        assertEquals(listOf("やっほー", "こんにちは", "こんにちは！"), viewModel.bubbles().map { it.text })
    }

    @Test
    @DisplayName("会話の履歴があるとき、リセットすれば履歴が消えて最初のあいさつからやり直しになる")
    fun clearsHistoryAndRequestsGreetingAgainWhenReset() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        respond(ai, AiResult.Success("こんにちは！"))

        // When
        viewModel.resetHistory()
        runCurrent()

        // Then
        assertTrue(repository.messages.first().isEmpty())
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertEquals(emptyList<Any>(), ai.calls.last().history)

        // When
        respond(ai, AiResult.Success("また あえたね"))

        // Then
        assertEquals(listOf("また あえたね"), viewModel.bubbles().map { it.text })
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    @DisplayName("返事待ちのとき、リセットすれば遅れて届いた返事は履歴に入らない")
    fun ignoresLateReplyAfterReset() = runTest {
        // Given
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        val pending = ai.calls.last()

        // When
        viewModel.resetHistory()
        runCurrent()
        pending.result.complete(AiResult.Success("おそい へんじ"))
        runCurrent()

        // Then
        assertTrue(repository.messages.first().isEmpty())
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertFalse(viewModel.uiState.value.showsGreetingRetry)
        assertEquals(emptyList<Any>(), ai.calls.last().history)
    }

    @Test
    @DisplayName("最初のあいさつに失敗したとき、リセットすればお知らせと再試行の案内が消えてあいさつを求め直す")
    fun clearsNoticeAndRequestsGreetingAgainWhenResetAfterFailure() = runTest {
        // Given
        val viewModel = createViewModelAfterFailedGreeting()

        // When
        viewModel.resetHistory()
        runCurrent()

        // Then
        assertFalse(viewModel.uiState.value.showsNotice)
        assertFalse(viewModel.uiState.value.showsGreetingRetry)
        assertEquals(2, ai.calls.size)
    }

    @Test
    @DisplayName("ブロックされて履歴が空になっても、最初のあいさつを求め直さない")
    fun doesNotRequestGreetingAgainWhenBlockedMessageEmptiesHistory() = runTest {
        // Given
        val viewModel = createViewModelAfterFailedGreeting()
        sendText(viewModel, "わるいことば")

        // When
        respond(ai, AiResult.Failure(Reason.BLOCKED))

        // Then
        assertTrue(repository.messages.first().isEmpty())
        assertEquals(2, ai.calls.size)
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals("わるいことば", viewModel.uiState.value.input)
    }

    private fun createViewModel() = ChatViewModel(repository, ai, clock, systemPromptRepository)

    private fun TestScope.createViewModelAfterGreeting(): ChatViewModel {
        val viewModel = createViewModel()
        runCurrent()
        respond(ai, AiResult.Success("やっほー"))
        return viewModel
    }

    private fun TestScope.createViewModelAfterFailedGreeting(): ChatViewModel {
        val viewModel = createViewModel()
        runCurrent()
        respond(ai, AiResult.Failure(Reason.OTHER))
        return viewModel
    }
}

private fun ChatViewModel.bubbles() = uiState.value.items.filterIsInstance<ChatListItem.Bubble>()

private fun TestScope.respond(ai: ScriptedPippiAi, result: AiResult) {
    ai.respond(result)
    runCurrent()
}

private fun TestScope.sendText(viewModel: ChatViewModel, text: String) {
    viewModel.onInputChange(text)
    viewModel.send()
    runCurrent()
}
