package com.vitantonio.nagauzzi.pippichat.model

import java.time.Instant

internal enum class Sender {
    USER,
    AI_ASSISTANT,
}

internal data class ChatMessage(
    val id: Long,
    val sender: Sender,
    val text: String,
    val sentAt: Instant,
    val failed: Boolean = false,
    val speechText: String? = null,
)
