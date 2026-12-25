package com.vitantonio.nagauzzi.pippichat.data.datasource.ai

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
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Named.named
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.extension.ExtensionContext
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.Arguments.arguments
import org.junit.jupiter.params.provider.ArgumentsProvider
import org.junit.jupiter.params.provider.ArgumentsSource
import org.junit.jupiter.params.support.ParameterDeclarations
import java.io.IOException
import java.time.Instant
import java.util.stream.Stream

class GeminiPippiAiTest {
    @Test
    @DisplayName("履歴が空のとき、返事を求めればプロンプトと返事の形の指示とあいさつの指示が送られる")
    fun sendsPromptWithReplyFormatAndGreetingInstructionWhenHistoryIsEmpty() = runTest {
        // Given
        val client = RecordingGeminiClient { response(replyJson("やっほー", "やっほー")) }

        // When
        GeminiPippiAi(client).reply("プロンプト", emptyList())

        // Then
        assertEquals("プロンプト\n\n${ReplyFormat.INSTRUCTION}", client.systemPrompt)
        assertEquals(listOf("user"), client.contents.map { it.role })
        assertEquals(listOf(GeminiPippiAi.GREETING_INSTRUCTION), client.contents.single().texts())
    }

    @Test
    @DisplayName("利用者とAIの発言があるとき、返事を求めれば送り手に応じた役割で送られる")
    fun mapsSendersToRoles() = runTest {
        // Given
        val client = RecordingGeminiClient { response(replyJson("うん", "うん")) }
        val history = listOf(
            message(1, Sender.USER, "こんにちは"),
            message(2, Sender.AI_ASSISTANT, "やっほー"),
            message(3, Sender.USER, "あそぼう")
        )

        // When
        GeminiPippiAi(client).reply("プロンプト", history)

        // Then
        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf("こんにちは", "やっほー", "あそぼう"), client.contents.flatMap { it.texts() })
    }

    @Test
    @DisplayName("AIの発言に読み上げ用の文があるとき、返事を求めれば読み上げ用の文が送られる")
    fun sendsSpeechTextOfAiMessages() = runTest {
        // Given
        val client = RecordingGeminiClient { response(replyJson("うん", "うん")) }
        val history = listOf(
            message(1, Sender.USER, "こうえん いった"),
            message(2, Sender.AI_ASSISTANT, "こうえんであそんだんだね！").copy(speechText = "公園で遊んだんだね！"),
            message(3, Sender.USER, "うん")
        )

        // When
        GeminiPippiAi(client).reply("プロンプト", history)

        // Then
        assertEquals(listOf("こうえん いった", "公園で遊んだんだね！", "うん"), client.contents.flatMap { it.texts() })
    }

    @Test
    @DisplayName("履歴がAIの発言から始まるとき、返事を求めれば先頭にあいさつの指示が補われる")
    fun prependsGreetingInstructionWhenHistoryStartsWithAi() = runTest {
        // Given
        val client = RecordingGeminiClient { response(replyJson("いいね", "いいね")) }
        val history = listOf(
            message(1, Sender.AI_ASSISTANT, "なにしてあそんだの？"),
            message(2, Sender.USER, "こうえん")
        )

        // When
        GeminiPippiAi(client).reply("プロンプト", history)

        // Then
        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf(GeminiPippiAi.GREETING_INSTRUCTION), client.contents.first().texts())
        assertEquals(listOf("なにしてあそんだの？"), client.contents[1].texts())
    }

    @Test
    @DisplayName("利用者の発言が続くとき、返事を求めれば1つの発言にまとめて送られる")
    fun mergesConsecutiveUserMessages() = runTest {
        // Given
        val client = RecordingGeminiClient { response(replyJson("そうなんだ", "そうなんだ")) }
        val history = listOf(
            message(1, Sender.AI_ASSISTANT, "やっほー"),
            message(2, Sender.USER, "ねえ").copy(failed = true),
            message(3, Sender.USER, "きいて")
        )

        // When
        GeminiPippiAi(client).reply("プロンプト", history)

        // Then
        assertEquals(listOf("user", "model", "user"), client.contents.map { it.role })
        assertEquals(listOf("ねえ", "きいて"), client.contents.last().texts())
    }

    @Test
    @DisplayName("2つの形の返事が届くとき、返事を求めれば読み上げ用と表示用の文で成功になる")
    fun succeedsWithSpeechTextAndDisplayText() = runTest {
        // When
        val result = replyWith { response(replyJson("公園で遊んだんだね！", "こうえんであそんだんだね！")) }

        // Then
        assertEquals(AiResult.Success(displayText = "こうえんであそんだんだね！", speechText = "公園で遊んだんだね！"), result)
    }

    @Test
    @DisplayName("2つの文の末尾に改行があるとき、返事を求めれば改行を除いた文で成功になる")
    fun trimsTrailingNewlineFromReply() = runTest {
        // When
        val result = replyWith { response(replyJson("やあ！\\n", "やっほー！\\n")) }

        // Then
        assertEquals(AiResult.Success(displayText = "やっほー！", speechText = "やあ！"), result)
    }

    @ParameterizedTest(name = "{0}")
    @ArgumentsSource(FailedReplies::class)
    @DisplayName("有効な返事が得られないとき、返事を求めれば失敗になる")
    fun failsWhenNoValidReplyIsAvailable(generate: () -> GenerateContentResponse) = runTest {
        // When
        val result = replyWith(generate)

        // Then
        assertEquals(AiResult.Failure(Reason.OTHER), result)
    }

    @ParameterizedTest(name = "{0}")
    @ArgumentsSource(BlockedReplies::class)
    @DisplayName("プロンプトや応答が拒否されるとき、返事を求めればブロックになる")
    fun isBlockedWhenPromptOrResponseIsRejected(generate: () -> GenerateContentResponse) = runTest {
        // When
        val result = replyWith(generate)

        // Then
        assertEquals(AiResult.Failure(Reason.BLOCKED), result)
    }

    @Test
    @DisplayName("返事を求めている間に取り消されれば、失敗にせず取り消しの例外を投げる")
    fun rethrowsCancellation() = runTest {
        // When/Then
        assertThrows<CancellationException> { replyWith { throw CancellationException("cancelled") } }
    }
}

private class FailedReplies : ArgumentsProvider {
    override fun provideArguments(parameters: ParameterDeclarations, context: ExtensionContext): Stream<out Arguments> {
        val stopped = responseStopped(response("やっ", FinishReason.MAX_TOKENS))
        return Stream.of(
            replyCase("返事が空白だけのとき、返事を求めれば失敗になる") { response(" ") },
            replyCase("返事がJSONでないとき、返事を求めれば失敗になる") { response("やっほー") },
            replyCase("返事のJSONが途中で切れているとき、返事を求めれば失敗になる") { response("""{"speechText": "やあ""") },
            replyCase("返事がJSONの配列のとき、返事を求めれば失敗になる") { response("""["やあ", "やっほー"]""") },
            replyCase("読み上げ用の文が欠けているとき、返事を求めれば失敗になる") { response("""{"displayText": "やっほー"}""") },
            replyCase("表示用の文が欠けているとき、返事を求めれば失敗になる") { response("""{"speechText": "やあ"}""") },
            replyCase("読み上げ用の文が空白だけのとき、返事を求めれば失敗になる") { response(replyJson(" ", "やっほー")) },
            replyCase("表示用の文が空のとき、返事を求めれば失敗になる") { response(replyJson("やあ", "")) },
            replyCase("表示用の文がnullのとき、返事を求めれば失敗になる") { response("""{"speechText": "やあ", "displayText": null}""") },
            replyCase("返事に文がないとき、返事を求めれば失敗になる") { response(null) },
            replyCase("安全性以外の理由で応答が止まる例外が起きるとき、返事を求めれば失敗になる") { throw stopped },
            replyCase("通信に失敗するとき、返事を求めれば失敗になる") { throw IOException("offline") }
        )
    }
}

private class BlockedReplies : ArgumentsProvider {
    override fun provideArguments(parameters: ParameterDeclarations, context: ExtensionContext): Stream<out Arguments> {
        val stopped = responseStopped(response("", FinishReason.SAFETY))
        return Stream.of(
            replyCase("安全性を理由に終わった応答が届くとき、返事を求めればブロックになる") { response("", FinishReason.SAFETY) },
            replyCase("プロンプトを拒否する例外が起きるとき、返事を求めればブロックになる") { throw promptBlocked() },
            replyCase("安全性を理由に応答が止まる例外が起きるとき、返事を求めればブロックになる") { throw stopped }
        )
    }
}

private fun replyCase(name: String, generate: () -> GenerateContentResponse): Arguments = arguments(named(name, generate))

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

private fun replyJson(speechText: String, displayText: String) =
    """{"speechText": "$speechText", "displayText": "$displayText"}"""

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
