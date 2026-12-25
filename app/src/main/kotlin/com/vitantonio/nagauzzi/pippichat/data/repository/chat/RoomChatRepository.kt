package com.vitantonio.nagauzzi.pippichat.data.repository.chat

import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageDao
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageEntity
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.toChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

internal class RoomChatRepository(
    private val dao: ChatMessageDao,
) : ChatRepository {
    override val messages: Flow<List<ChatMessage>> =
        dao.observeAll().map { entities -> entities.map { it.toChatMessage() } }

    override suspend fun add(sender: Sender, text: String, sentAt: Instant, speechText: String?): ChatMessage {
        val entity = ChatMessageEntity(
            sender = sender,
            text = text,
            sentAtEpochMilli = sentAt.toEpochMilli(),
            failed = false,
            speechText = speechText
        )
        val id = dao.insert(entity)
        return entity.copy(id = id).toChatMessage()
    }

    override suspend fun markFailed(id: Long) {
        dao.markFailed(id)
    }

    override suspend fun delete(id: Long) {
        dao.delete(id)
    }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }
}
