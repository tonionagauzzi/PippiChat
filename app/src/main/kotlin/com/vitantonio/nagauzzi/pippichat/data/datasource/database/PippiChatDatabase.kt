package com.vitantonio.nagauzzi.pippichat.data.datasource.database

import androidx.room3.Database
import androidx.room3.RoomDatabase

@Database(entities = [ChatMessageEntity::class], version = 1, exportSchema = true)
internal abstract class PippiChatDatabase : RoomDatabase() {
    abstract fun chatMessageDao(): ChatMessageDao
}
