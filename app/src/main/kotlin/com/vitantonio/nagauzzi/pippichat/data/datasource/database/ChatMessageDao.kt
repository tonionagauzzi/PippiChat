package com.vitantonio.nagauzzi.pippichat.data.datasource.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
internal interface ChatMessageDao {
    // 同じ時刻に保存した吹き出しは、保存した順に並べる
    @Query("SELECT * FROM chat_messages ORDER BY sentAtEpochMilli, id")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE id = :id")
    suspend fun findById(id: Long): ChatMessageEntity?

    @Query(
        """
        SELECT * FROM (SELECT * FROM chat_messages ORDER BY sentAtEpochMilli DESC, id DESC LIMIT :limit)
        ORDER BY sentAtEpochMilli, id
        """
    )
    suspend fun findLatest(limit: Int): List<ChatMessageEntity>

    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET failed = 1 WHERE id = :id")
    suspend fun markFailed(id: Long)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAll()
}
