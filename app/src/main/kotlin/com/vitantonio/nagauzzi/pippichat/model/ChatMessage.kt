package com.vitantonio.nagauzzi.pippichat.model

import java.time.Instant

enum class Sender {
    CHILD,
    PIPPI,
}

data class ChatMessage(
    val id: Long,
    val sender: Sender,
    val text: String,
    val sentAt: Instant,
    val failed: Boolean = false,
)
