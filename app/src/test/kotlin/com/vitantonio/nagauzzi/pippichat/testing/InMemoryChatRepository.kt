package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import com.vitantonio.nagauzzi.pippichat.data.repository.chat.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant

internal class InMemoryChatRepository : ChatRepository {
    private val state = MutableStateFlow(emptyList<ChatMessage>())
    private var nextId = 1L

    override val messages: StateFlow<List<ChatMessage>> = state

    override suspend fun add(sender: Sender, text: String, sentAt: Instant, speechText: String?): ChatMessage {
        val message = ChatMessage(nextId++, sender, text, sentAt, speechText = speechText)
        state.update { it + message }
        return message
    }

    override suspend fun markFailed(id: Long) {
        state.update { messages ->
            messages.map { if (it.id == id) it.copy(failed = true) else it }
        }
    }

    override suspend fun delete(id: Long) {
        state.update { messages -> messages.filterNot { it.id == id } }
    }

    override suspend fun deleteAll() {
        state.value = emptyList()
    }
}
