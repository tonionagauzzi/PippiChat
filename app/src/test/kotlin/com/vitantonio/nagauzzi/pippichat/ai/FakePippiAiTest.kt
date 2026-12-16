package com.vitantonio.nagauzzi.pippichat.ai

import com.vitantonio.nagauzzi.pippichat.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.model.Sender
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class FakePippiAiTest {
    private val ai = FakePippiAi()

    @Test
    fun returnsGreetingWhenHistoryIsEmpty() = runTest {
        val result = ai.reply(DEFAULT_SYSTEM_PROMPT, emptyList())

        assertEquals(AiResult.Success(FakePippiAi.GREETING), result)
    }

    @Test
    fun returnsFixedReplyAfterWaiting() = runTest {
        val history = listOf(ChatMessage(1, Sender.CHILD, "こんにちは", Instant.EPOCH))

        val result = ai.reply(DEFAULT_SYSTEM_PROMPT, history)

        assertEquals(AiResult.Success(FakePippiAi.REPLY), result)
        assertEquals(1500L, currentTime)
    }
}
