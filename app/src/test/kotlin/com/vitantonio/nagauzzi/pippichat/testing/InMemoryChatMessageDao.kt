package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageDao
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal class InMemoryChatMessageDao : ChatMessageDao {
    private val state = MutableStateFlow(emptyList<ChatMessageEntity>())
    private var nextId = 1L

    override fun observeAll(): Flow<List<ChatMessageEntity>> = state

    override suspend fun findById(id: Long): ChatMessageEntity? = state.value.find { it.id == id }

    override suspend fun findLatest(limit: Int): List<ChatMessageEntity> = state.value.takeLast(limit)

    override suspend fun insert(message: ChatMessageEntity): Long {
        val id = nextId++
        state.update { messages -> (messages + message.copy(id = id)).sortedWith(ORDER) }
        return id
    }

    override suspend fun replace(id: Long, message: ChatMessageEntity): Long {
        val newId = nextId++
        state.update { messages ->
            (messages.filterNot { it.id == id } + message.copy(id = newId)).sortedWith(ORDER)
        }
        return newId
    }

    override suspend fun markFailed(id: Long) {
        state.update { messages -> messages.map { if (it.id == id) it.copy(failed = true) else it } }
    }

    override suspend fun delete(id: Long) {
        state.update { messages -> messages.filterNot { it.id == id } }
    }

    override suspend fun deleteAll() {
        state.value = emptyList()
    }

    private companion object {
        val ORDER = compareBy(ChatMessageEntity::sentAtEpochMilli, ChatMessageEntity::id)
    }
}
