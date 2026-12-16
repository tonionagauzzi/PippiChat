package com.vitantonio.nagauzzi.pippichat.ai

import com.vitantonio.nagauzzi.pippichat.model.ChatMessage
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class FakePippiAi(
    private val latency: Duration = 1500.milliseconds,
) : PippiAi {
    override suspend fun reply(systemPrompt: String, history: List<ChatMessage>): AiResult {
        delay(latency)
        return AiResult.Success(if (history.isEmpty()) GREETING else REPLY)
    }

    companion object {
        const val GREETING = "やっほー！ ぴっぴだよ。きょうは なにを して あそんだの？"
        const val REPLY = "そうなんだ！ おしえてくれて ありがとう。それから どうなったの？"
    }
}
