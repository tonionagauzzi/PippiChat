package com.vitantonio.nagauzzi.pippichat.viewmodel

import com.vitantonio.nagauzzi.pippichat.ai.AiResult
import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.model.Sender
import com.vitantonio.nagauzzi.pippichat.testing.InMemoryChatRepository
import com.vitantonio.nagauzzi.pippichat.testing.InMemorySystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.MainDispatcherRule
import com.vitantonio.nagauzzi.pippichat.testing.MutableClock
import com.vitantonio.nagauzzi.pippichat.testing.ScriptedPippiAi
import com.vitantonio.nagauzzi.pippichat.view.model.ChatListItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val clock = MutableClock(Instant.parse("2026-12-16T01:00:00Z"))
    private val repository = InMemoryChatRepository()
    private val ai = ScriptedPippiAi()
    private val systemPromptRepository = InMemorySystemPromptRepository()

    private fun createViewModel() = ChatViewModel(repository, ai, clock, systemPromptRepository)

    private fun ChatViewModel.bubbles() = uiState.value.items.filterIsInstance<ChatListItem.Bubble>()

    private fun TestScope.createViewModelAfterGreeting(): ChatViewModel {
        val viewModel = createViewModel()
        runCurrent()
        ai.respond(AiResult.Success("やっほー"))
        runCurrent()
        return viewModel
    }

    private fun TestScope.sendText(viewModel: ChatViewModel, text: String) {
        viewModel.onInputChange(text)
        viewModel.send()
        runCurrent()
    }

    @Test
    fun sendingAddsChildBubbleAndWaitsForReply() = runTest {
        val viewModel = createViewModelAfterGreeting()

        sendText(viewModel, "こんにちは")

        val state = viewModel.uiState.value
        assertEquals(Sender.CHILD, viewModel.bubbles().last().sender)
        assertEquals("こんにちは", viewModel.bubbles().last().text)
        assertEquals("", state.input)
        assertTrue(state.isWaitingReply)
        assertFalse(state.canSend)
    }

    @Test
    fun replyAddsPippiBubble() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")

        ai.respond(AiResult.Success("こんにちは！"))
        runCurrent()

        val last = viewModel.bubbles().last()
        assertEquals(Sender.PIPPI, last.sender)
        assertEquals("こんにちは！", last.text)
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals(DEFAULT_SYSTEM_PROMPT, ai.calls.last().systemPrompt)
    }

    @Test
    fun inputIsCutAt140CharactersSoLongerTextCannotBeSent() = runTest {
        val viewModel = createViewModelAfterGreeting()

        sendText(viewModel, "あ".repeat(141))

        assertEquals("あ".repeat(140), viewModel.bubbles().last().text)
    }

    @Test
    fun inputLimitCountsCharactersOutsideTheBasicPlaneAsOne() = runTest {
        val viewModel = createViewModelAfterGreeting()

        viewModel.onInputChange("🍎".repeat(141))
        runCurrent()

        assertEquals("🍎".repeat(140), viewModel.uiState.value.input)
    }

    @Test
    fun blankInputCannotBeSent() = runTest {
        val viewModel = createViewModelAfterGreeting()

        sendText(viewModel, "  ")

        assertEquals(1, viewModel.bubbles().size)
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    fun cannotSendWhileWaitingButCanType() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "いち")

        sendText(viewModel, "に")

        assertEquals(listOf("やっほー", "いち"), viewModel.bubbles().map { it.text })
        assertEquals("に", viewModel.uiState.value.input)
        assertFalse(viewModel.uiState.value.canSend)
        assertEquals(2, ai.calls.size)
    }

    @Test
    fun cancelKeepsBubbleMarkedForResendWithoutNotice() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")

        viewModel.cancel()
        runCurrent()

        val state = viewModel.uiState.value
        val last = viewModel.bubbles().last()
        assertEquals("こんにちは", last.text)
        assertTrue(last.failed)
        assertFalse(state.isWaitingReply)
        assertFalse(state.showsNotice)

        ai.respond(AiResult.Success("おそい へんじ"))
        runCurrent()
        assertEquals("こんにちは", viewModel.bubbles().last().text)
    }

    @Test
    fun failureMarksBubbleForResendAndShowsNotice() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")

        ai.respond(AiResult.Failure)
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(viewModel.bubbles().last().failed)
        assertFalse(state.isWaitingReply)
        assertTrue(state.showsNotice)
    }

    @Test
    fun successfulResendClearsMarkAndNotice() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        ai.respond(AiResult.Failure)
        runCurrent()
        val failedId = viewModel.bubbles().last().id

        viewModel.resend(failedId)
        runCurrent()
        assertTrue(viewModel.uiState.value.isWaitingReply)
        ai.respond(AiResult.Success("こんにちは！"))
        runCurrent()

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
    fun resendMovesMessageToTheEndWithCurrentTime() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "いち")
        ai.respond(AiResult.Failure)
        runCurrent()
        val failedId = viewModel.bubbles().last().id
        sendText(viewModel, "に")
        ai.respond(AiResult.Success("にだね"))
        runCurrent()
        clock.now = clock.now.plusSeconds(120)

        viewModel.resend(failedId)
        runCurrent()

        val messages = repository.messages.first()
        assertEquals(listOf("やっほー", "に", "にだね", "いち"), messages.map { it.text })
        assertEquals(clock.now, messages.last().sentAt)
        assertFalse(messages.last().failed)
    }

    @Test
    fun cannotResendWhileWaiting() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "いち")
        viewModel.cancel()
        runCurrent()
        val failedId = viewModel.bubbles().last().id
        sendText(viewModel, "に")

        viewModel.resend(failedId)
        runCurrent()

        assertEquals(listOf("やっほー", "いち", "に"), viewModel.bubbles().map { it.text })
        assertTrue(viewModel.bubbles()[1].failed)
    }

    @Test
    fun blockedRemovesBubbleRestoresInputAndShowsNoticeWithoutResendMark() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "わるいことば")

        ai.respond(AiResult.Blocked)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(listOf("やっほー"), viewModel.bubbles().map { it.text })
        assertTrue(viewModel.bubbles().none { it.failed })
        assertEquals("わるいことば", state.input)
        assertTrue(state.showsNotice)
        assertFalse(state.isWaitingReply)
    }

    @Test
    fun emptyHistoryAsksAiForTheFirstMessage() = runTest {
        val viewModel = createViewModel()
        runCurrent()

        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertEquals(emptyList<Any>(), ai.calls.single().history)
        assertEquals(DEFAULT_SYSTEM_PROMPT, ai.calls.single().systemPrompt)

        ai.respond(AiResult.Success("やっほー"))
        runCurrent()

        assertEquals(Sender.PIPPI, viewModel.bubbles().single().sender)
        assertEquals("やっほー", viewModel.bubbles().single().text)
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    fun existingHistoryDoesNotAskForTheFirstMessage() = runTest {
        repository.add(Sender.PIPPI, "やっほー", clock.now)

        val viewModel = createViewModel()
        runCurrent()

        assertTrue(ai.calls.isEmpty())
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals(1, viewModel.bubbles().size)
    }

    @Test
    fun failedFirstMessageShowsNoticeAndRetryThenRetrySucceeds() = runTest {
        val viewModel = createViewModel()
        runCurrent()
        ai.respond(AiResult.Failure)
        runCurrent()

        assertTrue(viewModel.uiState.value.showsNotice)
        assertTrue(viewModel.uiState.value.showsGreetingRetry)
        assertFalse(viewModel.uiState.value.isWaitingReply)

        viewModel.retryGreeting()
        runCurrent()
        assertFalse(viewModel.uiState.value.showsGreetingRetry)
        ai.respond(AiResult.Success("やっほー"))
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.showsNotice)
        assertFalse(state.showsGreetingRetry)
        assertEquals("やっほー", viewModel.bubbles().single().text)
    }

    @Test
    fun blockedFirstMessageIsTreatedAsFailure() = runTest {
        val viewModel = createViewModel()
        runCurrent()

        ai.respond(AiResult.Blocked)
        runCurrent()

        assertTrue(viewModel.uiState.value.showsNotice)
        assertTrue(viewModel.uiState.value.showsGreetingRetry)
    }

    @Test
    fun cancelledFirstMessageShowsRetryWithoutNotice() = runTest {
        val viewModel = createViewModel()
        runCurrent()

        viewModel.cancel()
        runCurrent()

        assertFalse(viewModel.uiState.value.showsNotice)
        assertTrue(viewModel.uiState.value.showsGreetingRetry)
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    fun childCanSendFirstWhenFirstMessageFailed() = runTest {
        val viewModel = createViewModel()
        runCurrent()
        ai.respond(AiResult.Failure)
        runCurrent()

        sendText(viewModel, "こんにちは")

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
    fun aiReceivesOnlyTheLatest20Messages() = runTest {
        repeat(25) { repository.add(if (it % 2 == 0) Sender.PIPPI else Sender.CHILD, "$it", clock.now) }
        val viewModel = createViewModel()
        runCurrent()

        sendText(viewModel, "さいご")

        val history = ai.calls.single().history
        assertEquals(20, history.size)
        assertEquals((6..24).map { "$it" } + "さいご", history.map { it.text })
    }

    @Test
    fun itemsAreFormattedWithTheClockZone() = runTest {
        clock.now = Instant.parse("2026-12-15T15:30:00Z")
        val viewModel = createViewModelAfterGreeting()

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
    fun replyAfterSavingAPromptUsesTheNewPrompt() = runTest {
        val viewModel = createViewModelAfterGreeting()

        systemPromptRepository.save("あたらしい プロンプト")
        sendText(viewModel, "こんにちは")

        assertEquals("あたらしい プロンプト", ai.calls.last().systemPrompt)
    }

    @Test
    fun firstMessageUsesTheSavedPrompt() = runTest {
        systemPromptRepository.save("あたらしい プロンプト")

        createViewModel()
        runCurrent()

        assertEquals("あたらしい プロンプト", ai.calls.single().systemPrompt)
    }

    @Test
    fun savingAPromptKeepsTheHistory() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        ai.respond(AiResult.Success("こんにちは！"))
        runCurrent()

        systemPromptRepository.save("あたらしい プロンプト")
        runCurrent()

        assertEquals(listOf("やっほー", "こんにちは", "こんにちは！"), viewModel.bubbles().map { it.text })
    }

    @Test
    fun resetClearsTheHistoryAndAsksForTheFirstMessage() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        ai.respond(AiResult.Success("こんにちは！"))
        runCurrent()

        viewModel.resetHistory()
        runCurrent()

        assertTrue(repository.messages.first().isEmpty())
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertEquals(emptyList<Any>(), ai.calls.last().history)

        ai.respond(AiResult.Success("また あえたね"))
        runCurrent()

        assertEquals(listOf("また あえたね"), viewModel.bubbles().map { it.text })
        assertFalse(viewModel.uiState.value.isWaitingReply)
    }

    @Test
    fun resetWhileWaitingDropsThePendingReply() = runTest {
        val viewModel = createViewModelAfterGreeting()
        sendText(viewModel, "こんにちは")
        val pending = ai.calls.last()

        viewModel.resetHistory()
        runCurrent()
        pending.result.complete(AiResult.Success("おそい へんじ"))
        runCurrent()

        assertTrue(repository.messages.first().isEmpty())
        assertTrue(viewModel.uiState.value.isWaitingReply)
        assertFalse(viewModel.uiState.value.showsGreetingRetry)
        assertEquals(emptyList<Any>(), ai.calls.last().history)
    }

    @Test
    fun resetClearsTheNoticeAndRetry() = runTest {
        val viewModel = createViewModel()
        runCurrent()
        ai.respond(AiResult.Failure)
        runCurrent()

        viewModel.resetHistory()
        runCurrent()

        assertFalse(viewModel.uiState.value.showsNotice)
        assertFalse(viewModel.uiState.value.showsGreetingRetry)
        assertEquals(2, ai.calls.size)
    }

    @Test
    fun historyEmptiedByBlockDoesNotAskForTheFirstMessage() = runTest {
        val viewModel = createViewModel()
        runCurrent()
        ai.respond(AiResult.Failure)
        runCurrent()
        sendText(viewModel, "わるいことば")

        ai.respond(AiResult.Blocked)
        runCurrent()

        assertTrue(repository.messages.first().isEmpty())
        assertEquals(2, ai.calls.size)
        assertFalse(viewModel.uiState.value.isWaitingReply)
        assertEquals("わるいことば", viewModel.uiState.value.input)
    }
}
