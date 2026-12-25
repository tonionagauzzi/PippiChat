package com.vitantonio.nagauzzi.pippichat.ui.viewmodel

import com.vitantonio.nagauzzi.pippichat.ui.view.model.ChatListItem

internal data class ChatUiState(
    val items: List<ChatListItem> = emptyList(),
    val input: String = "",
    val isWaitingReply: Boolean = false,
    val isVoiceInputAvailable: Boolean = false,
    val isListening: Boolean = false,
    val showsNotice: Boolean = false,
    val showsGreetingRetry: Boolean = false,
) {
    val canSend: Boolean get() = !isWaitingReply && input.isNotBlank()

    val inputButton: InputButton
        get() = when {
            isListening -> InputButton.STOP_LISTENING
            isVoiceInputAvailable && !isWaitingReply && input.isEmpty() -> InputButton.START_LISTENING
            else -> InputButton.SEND
        }
}

internal enum class InputButton {
    SEND,
    START_LISTENING,
    STOP_LISTENING,
}
