package com.vitantonio.nagauzzi.pippichat.data.datasource.ai

import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage

internal fun interface PippiAi {
    // 履歴が空のときは、ぴっぴから話しかける最初の 1 通を返す
    suspend fun reply(systemPrompt: String, history: List<ChatMessage>): AiResult
}

internal sealed interface AiResult {
    data class Success(
        val displayText: String,
        val speechText: String,
    ) : AiResult

    data class Failure(
        val reason: Reason,
    ) : AiResult {
        enum class Reason {
            BLOCKED,
            OTHER,
        }
    }
}
