package com.vitantonio.nagauzzi.pippichat.data.repository.chat

import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import kotlinx.coroutines.flow.Flow

internal interface ChatRepository {
    val messages: Flow<List<ChatMessage>>

    suspend fun send(text: String): ReplyResult

    // 再送できる発言がないときは null を返す
    suspend fun resend(messageId: Long): ReplyResult?

    suspend fun requestGreeting(): ReplyResult

    suspend fun deleteAll()
}
