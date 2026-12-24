package com.vitantonio.nagauzzi.pippichat.ai

import com.google.firebase.ai.InferenceSource
import com.google.firebase.ai.type.Candidate
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FinishReason
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.TextPart
import com.google.firebase.ai.type.content
import com.vitantonio.nagauzzi.pippichat.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.model.Sender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class GeminiPippiAiTest {
    private class RecordingGeminiClient(
        private val generate: () -> GenerateContentResponse,
    ) : GeminiClient {
        var systemPrompt: String? = null
        var contents: List<Content> = emptyList()

        override suspend fun generate(systemPrompt: String, contents: List<Content>): GenerateContentResponse {
            this.systemPrompt = systemPrompt
            this.contents = contents
            return generate()
        }
    }

    // SDK の応答、候補、例外はコンストラクターが internal なので、リフレクションで作る
    @OptIn(PublicPreviewAPI::class)
    private fun response(text: String?, finishReason: FinishReason? = FinishReason.STOP): GenerateContentResponse {
        val candidate = Candidate::class.java.declaredConstructors
            .single { it.parameterCount == 7 }
            .newInstance(content("model") { if (text != null) text(text) }, emptyList<Any>(), null, finishReason, null, null, null)
        return GenerateContentResponse::class.java.declaredConstructors
            .single { it.parameterCount == 5 }
            .newInstance(listOf(candidate), InferenceSource.IN_CLOUD, null, null, null) as GenerateContentResponse
    }

    private fun promptBlocked(): PromptBlockedException =
        PromptBlockedException::class.java
            .getConstructor(String::class.java, Throwable::class.java)
            .newInstance("blocked", null)

    private fun responseStopped(response: GenerateContentResponse): ResponseStoppedException =
        ResponseStoppedException::class.java
            .getConstructor(GenerateContentResponse::class.java, Throwable::class.java)
            .newInstance(response, null)

    private fun message(id: Long, sender: Sender, text: String) = ChatMessage(id, sender, text, Instant.EPOCH)

    private fun Content.texts() = parts.filterIsInstance<TextPart>().map { it.text }

    private suspend fun replyWith(generate: () -> GenerateContentResponse): AiResult =
        GeminiPippiAi(RecordingGeminiClient(generate)).reply("プロンプト", emptyList())

    @Test
    fun passesSystemPromptAndAsksForGreetingWhenHistoryIsEmpty() = runTest {
        val client = RecordingGeminiClient { response("やっほー") }

        GeminiPippiAi(client).reply("プロンプト", emptyList())

        assertEquals("プロンプト", client.systemPrompt)
        assertEquals(listOf("user"), client.contents.map { it.role })
        assertEquals(listOf(GeminiPippiAi.GREETING_INSTRUCTION), client.contents.single().texts())
    }

    @Test
    fun mapsSenderToGeminiRole() = runTest {
        val client = RecordingGeminiClient { response("うん") }
        val history = listOf(
            message(1, Sender.USER, "こんにちは"),
            message(2, Sender.AI_ASSISTANT, "やっほー"),
            message(3, Sender.USER, "あそぼう")
        )

        GeminiPippiAi(client).reply("プロンプト", history)

        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf("こんにちは", "やっほー", "あそぼう"), client.contents.flatMap { it.texts() })
    }

    @Test
    fun startsWithGreetingInstructionWhenHistoryStartsWithAiAssistant() = runTest {
        val client = RecordingGeminiClient { response("いいね") }
        val history = listOf(
            message(1, Sender.AI_ASSISTANT, "なにして あそんだの？"),
            message(2, Sender.USER, "こうえん")
        )

        GeminiPippiAi(client).reply("プロンプト", history)

        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf(GeminiPippiAi.GREETING_INSTRUCTION), client.contents.first().texts())
        assertEquals(listOf("なにして あそんだの？"), client.contents[1].texts())
    }

    @Test
    fun mergesConsecutiveUserMessagesIntoOneTurn() = runTest {
        val client = RecordingGeminiClient { response("そうなんだ") }
        val history = listOf(
            message(1, Sender.AI_ASSISTANT, "やっほー"),
            message(2, Sender.USER, "ねえ").copy(failed = true),
            message(3, Sender.USER, "きいて")
        )

        GeminiPippiAi(client).reply("プロンプト", history)

        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf("ねえ", "きいて"), client.contents.last().texts())
    }

    @Test
    fun returnsTrimmedTextOnSuccess() = runTest {
        assertEquals(AiResult.Success("やっほー！"), replyWith { response("やっほー！\n") })
    }

    @Test
    fun returnsFailureWhenReplyIsBlank() = runTest {
        assertEquals(AiResult.Failure(Reason.OTHER), replyWith { response(" ") })
    }

    @Test
    fun returnsFailureWhenReplyHasNoText() = runTest {
        assertEquals(AiResult.Failure(Reason.OTHER), replyWith { response(null) })
    }

    @Test
    fun returnsBlockedWhenResponseFinishedBySafety() = runTest {
        assertEquals(AiResult.Failure(Reason.BLOCKED), replyWith { response("", FinishReason.SAFETY) })
    }

    @Test
    fun returnsBlockedWhenPromptIsBlocked() = runTest {
        assertEquals(AiResult.Failure(Reason.BLOCKED), replyWith { throw promptBlocked() })
    }

    @Test
    fun returnsBlockedWhenResponseIsStoppedBySafety() = runTest {
        val stopped = responseStopped(response("", FinishReason.SAFETY))
        assertEquals(AiResult.Failure(Reason.BLOCKED), replyWith { throw stopped })
    }

    @Test
    fun returnsFailureWhenResponseIsStoppedForOtherReason() = runTest {
        val stopped = responseStopped(response("やっ", FinishReason.MAX_TOKENS))
        assertEquals(AiResult.Failure(Reason.OTHER), replyWith { throw stopped })
    }

    @Test
    fun returnsFailureWhenRequestFails() = runTest {
        assertEquals(AiResult.Failure(Reason.OTHER), replyWith { throw IOException("offline") })
    }

    @Test
    fun rethrowsCancellation() = runTest {
        val thrown = runCatching { replyWith { throw CancellationException("cancelled") } }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
    }
}
