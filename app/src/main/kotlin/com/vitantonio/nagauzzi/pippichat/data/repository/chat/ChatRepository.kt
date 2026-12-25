package com.vitantonio.nagauzzi.pippichat.data.repository.chat

import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import kotlinx.coroutines.flow.Flow
import java.time.Instant

internal interface ChatRepository {
    val messages: Flow<List<ChatMessage>>

    suspend fun add(sender: Sender, text: String, sentAt: Instant, speechText: String? = null): ChatMessage

    suspend fun markFailed(id: Long)

    suspend fun delete(id: Long)

    suspend fun deleteAll()
}
