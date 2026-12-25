package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.PippiAi
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import kotlinx.coroutines.CompletableDeferred

internal class ScriptedPippiAi : PippiAi {
    class Call(
        val systemPrompt: String,
        val history: List<ChatMessage>,
        val result: CompletableDeferred<AiResult>,
    )

    val calls = mutableListOf<Call>()

    override suspend fun reply(systemPrompt: String, history: List<ChatMessage>): AiResult {
        val call = Call(systemPrompt, history, CompletableDeferred())
        calls += call
        return call.result.await()
    }

    fun respond(result: AiResult) {
        calls.last().result.complete(result)
    }
}
