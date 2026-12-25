package com.vitantonio.nagauzzi.pippichat.data.datasource.database

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import java.time.Instant

@Entity(tableName = "chat_messages")
internal data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sender: Sender,
    val text: String,
    val sentAtEpochMilli: Long,
    val failed: Boolean,
    val speechText: String?,
)

internal fun ChatMessageEntity.toChatMessage(): ChatMessage =
    ChatMessage(id, sender, text, Instant.ofEpochMilli(sentAtEpochMilli), failed, speechText)
