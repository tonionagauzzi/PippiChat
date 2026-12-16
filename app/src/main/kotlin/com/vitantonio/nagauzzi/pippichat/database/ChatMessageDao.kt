package com.vitantonio.nagauzzi.pippichat.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatMessageDao {
    // 同じ時刻に保存した吹き出しは、保存した順に並べる
    @Query("SELECT * FROM chat_messages ORDER BY sentAtEpochMilli, id")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insert(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET failed = :failed WHERE id = :id")
    suspend fun updateFailed(id: Long, failed: Boolean)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAll()
}
