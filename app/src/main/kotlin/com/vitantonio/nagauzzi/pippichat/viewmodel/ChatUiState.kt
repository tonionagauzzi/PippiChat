package com.vitantonio.nagauzzi.pippichat.viewmodel

import com.vitantonio.nagauzzi.pippichat.view.model.ChatListItem

internal data class ChatUiState(
    val items: List<ChatListItem> = emptyList(),
    val input: String = "",
    val isWaitingReply: Boolean = false,
    val showsNotice: Boolean = false,
    val showsGreetingRetry: Boolean = false,
) {
    val canSend: Boolean get() = !isWaitingReply && input.isNotBlank()
}
