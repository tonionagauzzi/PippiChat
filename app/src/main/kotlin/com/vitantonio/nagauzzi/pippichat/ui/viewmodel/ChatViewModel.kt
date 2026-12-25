package com.vitantonio.nagauzzi.pippichat.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vitantonio.nagauzzi.pippichat.data.repository.chat.ChatRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.chat.ReplyResult
import com.vitantonio.nagauzzi.pippichat.data.repository.speech.SpeechPlayerRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.speech.VoiceInputRepository
import com.vitantonio.nagauzzi.pippichat.ui.view.model.buildChatListItems
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException

internal class ChatViewModel(
    private val repository: ChatRepository,
    private val clock: Clock,
    private val speechPlayerRepository: SpeechPlayerRepository,
    private val voiceInputRepository: VoiceInputRepository,
) : ViewModel() {
    private data class LocalState(
        val input: String = "",
        val isWaitingReply: Boolean = false,
        val isListening: Boolean = false,
        val showsNotice: Boolean = false,
        val greetingFailed: Boolean = false,
    )

    private val local = MutableStateFlow(LocalState())
    private var requestJob: Job? = null
    private var newChatJob: Job? = null
    private var listeningJob: Job? = null

    private val items = repository.messages.map { buildChatListItems(it, clock.zone) }

    val uiState: StateFlow<ChatUiState> = combine(
        items,
        local,
        voiceInputRepository.isAvailable
    ) { items, local, isVoiceInputAvailable ->
        ChatUiState(
            items = items,
            input = local.input,
            isWaitingReply = local.isWaitingReply,
            isVoiceInputAvailable = isVoiceInputAvailable,
            isListening = local.isListening,
            showsNotice = local.showsNotice,
            showsGreetingRetry = local.greetingFailed && items.isEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ChatUiState())

    init {
        viewModelScope.launch {
            if (repository.messages.first().isEmpty()) {
                requestGreeting()
            }
        }
    }

    fun onInputChange(text: String) {
        // 聞き取りを続けると、打った文が聞き取った文で上書きされてしまう
        stopListening()
        updateInput(text)
    }

    fun startListening() {
        val state = local.value
        if (state.isWaitingReply || state.isListening || state.input.isNotEmpty()) return
        // 読み上げを続けると、ぴっぴの声を聞き取ってしまう
        speechPlayerRepository.stop()
        local.update { it.copy(isListening = true) }
        // 始めた直後にやめても聞き取り中のまま残らないよう、最初の中断までは呼び出し元のまま進める
        listeningJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                voiceInputRepository.listen().collect(::updateInput)
            } finally {
                local.update { it.copy(isListening = false) }
            }
        }
    }

    fun stopListening() {
        listeningJob?.cancel()
    }

    fun send() {
        val text = local.value.input
        if (local.value.isWaitingReply || text.isBlank()) return
        local.update { it.copy(input = "") }
        launchRequest { onReplyResult(repository.send(text)) }
    }

    fun resend(messageId: Long) {
        if (local.value.isWaitingReply) return
        launchRequest { repository.resend(messageId)?.let(::onReplyResult) }
    }

    fun retryGreeting() {
        if (local.value.isWaitingReply || !local.value.greetingFailed) return
        requestGreeting()
    }

    fun startNewChat() {
        if (newChatJob?.isActive == true) return
        speechPlayerRepository.stop()
        stopListening()
        newChatJob = viewModelScope.launch {
            requestJob?.cancelAndJoin()
            repository.deleteAll()
            requestGreeting()
        }
    }

    fun cancel() {
        requestJob?.cancel()
    }

    fun speakAgain(messageId: Long) {
        stopListening()
        viewModelScope.launch {
            repository.messages
                .first()
                .find { it.id == messageId }
                ?.speechText
                ?.let(speechPlayerRepository::speak)
        }
    }

    private fun updateInput(text: String) {
        local.update { it.copy(input = text.limitCodePoints(MAX_INPUT_LENGTH)) }
    }

    private fun requestGreeting() {
        launchRequest {
            val result = try {
                repository.requestGreeting()
            } catch (e: CancellationException) {
                local.update { it.copy(greetingFailed = true) }
                throw e
            }
            when (result) {
                is ReplyResult.Success -> speechPlayerRepository.speak(result.speechText)
                is ReplyResult.Blocked, ReplyResult.Failed ->
                    local.update { it.copy(greetingFailed = true, showsNotice = true) }
            }
        }
    }

    private fun onReplyResult(result: ReplyResult) {
        when (result) {
            is ReplyResult.Success -> speechPlayerRepository.speak(result.speechText)
            is ReplyResult.Blocked -> local.update { it.copy(input = result.text, showsNotice = true) }
            ReplyResult.Failed -> local.update { it.copy(showsNotice = true) }
        }
    }

    private fun launchRequest(block: suspend () -> Unit) {
        stopListening()
        local.update { it.copy(isWaitingReply = true, showsNotice = false, greetingFailed = false) }
        // 送信の直後に停止を押されても吹き出しが残るよう、最初の中断までは呼び出し元のまま進める
        requestJob = viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                block()
            } finally {
                local.update { it.copy(isWaitingReply = false) }
            }
        }
    }

    private companion object {
        const val MAX_INPUT_LENGTH = 140
    }
}

private fun String.limitCodePoints(max: Int): String =
    if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))
