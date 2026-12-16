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

    @Test
    fun passesSystemPromptAndAsksForGreetingWhenHistoryIsEmpty() = runTest {
        val client = RecordingGeminiClient { response("やっほー") }

        GeminiPippiAi(client).reply("プロンプト", emptyList())

        assertEquals("プロンプト", client.systemPrompt)
        assertEquals(listOf("user"), client.contents.map { it.role })
        assertEquals(listOf(GeminiPippiAi.GREETING_INSTRUCTION), client.contents.single().texts())
    }

    @Test
    fun mapsChildToUserAndPippiToModel() = runTest {
        val client = RecordingGeminiClient { response("うん") }
        val history = listOf(
            message(1, Sender.CHILD, "こんにちは"),
            message(2, Sender.PIPPI, "やっほー"),
            message(3, Sender.CHILD, "あそぼう")
        )

        GeminiPippiAi(client).reply("プロンプト", history)

        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf("こんにちは", "やっほー", "あそぼう"), client.contents.flatMap { it.texts() })
    }

    @Test
    fun startsWithGreetingInstructionWhenHistoryStartsWithPippi() = runTest {
        val client = RecordingGeminiClient { response("いいね") }
        val history = listOf(
            message(1, Sender.PIPPI, "なにして あそんだの？"),
            message(2, Sender.CHILD, "こうえん")
        )

        GeminiPippiAi(client).reply("プロンプト", history)

        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf(GeminiPippiAi.GREETING_INSTRUCTION), client.contents.first().texts())
        assertEquals(listOf("なにして あそんだの？"), client.contents[1].texts())
    }

    @Test
    fun mergesConsecutiveChildMessagesIntoOneUserTurn() = runTest {
        val client = RecordingGeminiClient { response("そうなんだ") }
        val history = listOf(
            message(1, Sender.PIPPI, "やっほー"),
            message(2, Sender.CHILD, "ねえ").copy(failed = true),
            message(3, Sender.CHILD, "きいて")
        )

        GeminiPippiAi(client).reply("プロンプト", history)

        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf("ねえ", "きいて"), client.contents.last().texts())
    }

    @Test
    fun returnsTrimmedTextOnSuccess() = runTest {
        val ai = GeminiPippiAi(RecordingGeminiClient { response("やっほー！\n") })

        assertEquals(AiResult.Success("やっほー！"), ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun returnsFailureWhenReplyIsBlank() = runTest {
        val ai = GeminiPippiAi(RecordingGeminiClient { response(" ") })

        assertEquals(AiResult.Failure, ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun returnsFailureWhenReplyHasNoText() = runTest {
        val ai = GeminiPippiAi(RecordingGeminiClient { response(null) })

        assertEquals(AiResult.Failure, ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun returnsBlockedWhenResponseFinishedBySafety() = runTest {
        val ai = GeminiPippiAi(RecordingGeminiClient { response("", FinishReason.SAFETY) })

        assertEquals(AiResult.Blocked, ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun returnsBlockedWhenPromptIsBlocked() = runTest {
        val ai = GeminiPippiAi(RecordingGeminiClient { throw promptBlocked() })

        assertEquals(AiResult.Blocked, ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun returnsBlockedWhenResponseIsStoppedBySafety() = runTest {
        val stopped = responseStopped(response("", FinishReason.SAFETY))
        val ai = GeminiPippiAi(RecordingGeminiClient { throw stopped })

        assertEquals(AiResult.Blocked, ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun returnsFailureWhenResponseIsStoppedForOtherReason() = runTest {
        val stopped = responseStopped(response("やっ", FinishReason.MAX_TOKENS))
        val ai = GeminiPippiAi(RecordingGeminiClient { throw stopped })

        assertEquals(AiResult.Failure, ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun returnsFailureWhenRequestFails() = runTest {
        val ai = GeminiPippiAi(RecordingGeminiClient { throw IOException("offline") })

        assertEquals(AiResult.Failure, ai.reply("プロンプト", emptyList()))
    }

    @Test
    fun rethrowsCancellation() = runTest {
        val ai = GeminiPippiAi(RecordingGeminiClient { throw CancellationException("cancelled") })

        val thrown = runCatching { ai.reply("プロンプト", emptyList()) }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
    }
}
