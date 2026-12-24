package com.vitantonio.nagauzzi.pippichat.repository

import com.vitantonio.nagauzzi.pippichat.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.model.Sender
import kotlinx.coroutines.flow.Flow
import java.time.Instant

internal interface ChatRepository {
    val messages: Flow<List<ChatMessage>>

    suspend fun add(sender: Sender, text: String, sentAt: Instant, speechText: String? = null): ChatMessage

    suspend fun markFailed(id: Long)

    suspend fun delete(id: Long)

    suspend fun deleteAll()
}
