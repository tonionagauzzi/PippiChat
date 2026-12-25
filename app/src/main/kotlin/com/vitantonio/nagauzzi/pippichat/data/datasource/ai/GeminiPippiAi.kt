package com.vitantonio.nagauzzi.pippichat.data.datasource.ai

import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FinishReason
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.content
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import kotlin.coroutines.cancellation.CancellationException

internal class GeminiPippiAi(
    private val client: GeminiClient,
) : PippiAi {
    override suspend fun reply(systemPrompt: String, history: List<ChatMessage>): AiResult {
        val response = try {
            client.generate("$systemPrompt\n\n${ReplyFormat.INSTRUCTION}", history.toContents())
        } catch (e: CancellationException) {
            throw e
        } catch (_: PromptBlockedException) {
            return AiResult.Failure(Reason.BLOCKED)
        } catch (e: ResponseStoppedException) {
            return if (e.response.isStoppedBySafety()) AiResult.Failure(Reason.BLOCKED) else AiResult.Failure(Reason.OTHER)
        } catch (_: Exception) {
            return AiResult.Failure(Reason.OTHER)
        }
        if (response.isStoppedBySafety()) return AiResult.Failure(Reason.BLOCKED)
        return response.text?.let(ReplyFormat::parse) ?: AiResult.Failure(Reason.OTHER)
    }

    private fun GenerateContentResponse.isStoppedBySafety(): Boolean =
        candidates.any { it.finishReason == FinishReason.SAFETY }

    private fun List<ChatMessage>.toContents(): List<Content> {
        // Gemini は利用者の発言なしでは返事を作れないので、最初の 1 通を作らせる指示を利用者の発言として送る。
        // 先頭がぴっぴの最初の 1 通のときも、その問いかけを文脈に残したまま会話を利用者の発言から始めるため、同じ指示を前に補う
        val turns = mutableListOf<Pair<String, MutableList<String>>>()
        if (firstOrNull()?.sender != Sender.USER) {
            turns += ROLE_USER to mutableListOf(GREETING_INSTRUCTION)
        }
        for (message in this) {
            val role = if (message.sender == Sender.USER) ROLE_USER else ROLE_MODEL
            // 読み上げ用の文のほうが、表示用の文より文脈が伝わりやすい
            val text = message.speechText ?: message.text
            // 返事のないままの子どもの発言が続くと同じ役割が並ぶので、1 つの発言にまとめる
            val last = turns.lastOrNull()
            if (last?.first == role) last.second += text else turns += role to mutableListOf(text)
        }
        return turns.map { turn -> content(turn.first) { turn.second.forEach { text(it) } } }
    }

    companion object {
        const val GREETING_INSTRUCTION = "（ここから会話を始めます。あなたから最初のあいさつをして、話しかけてください）"
        private const val ROLE_USER = "user"
        private const val ROLE_MODEL = "model"
    }
}
