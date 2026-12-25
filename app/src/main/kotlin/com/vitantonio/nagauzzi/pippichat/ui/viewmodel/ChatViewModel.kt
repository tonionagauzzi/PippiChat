package com.vitantonio.nagauzzi.pippichat.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.PippiAi
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import com.vitantonio.nagauzzi.pippichat.data.repository.chat.ChatRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.speech.SpeechPlayerRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.speech.VoiceInputRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.SystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.ui.view.model.buildChatListItems
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
import kotlinx.coroutines.withContext
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException

internal class ChatViewModel(
    private val repository: ChatRepository,
    private val ai: PippiAi,
    private val clock: Clock,
    private val systemPromptRepository: SystemPromptRepository,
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
        launchRequest { addUserMessageAndReply(text) }
    }

    fun resend(messageId: Long) {
        if (local.value.isWaitingReply) return
        launchRequest {
            val failed = repository.messages.first().find { it.id == messageId && it.failed } ?: return@launchRequest
            repository.delete(failed.id)
            addUserMessageAndReply(failed.text)
        }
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
                askAi(emptyList())
            } catch (e: CancellationException) {
                local.update { it.copy(greetingFailed = true) }
                throw e
            }
            when (result) {
                is AiResult.Success -> addAiAssistantMessage(result)
                is AiResult.Failure -> local.update { it.copy(greetingFailed = true, showsNotice = true) }
            }
        }
    }

    private suspend fun addUserMessageAndReply(text: String) {
        val message = repository.add(Sender.USER, text, clock.instant())
        val history = repository.messages.first().takeLast(HISTORY_LIMIT)
        val result = try {
            askAi(history)
        } catch (e: CancellationException) {
            withContext(NonCancellable) { repository.markFailed(message.id) }
            throw e
        }
        when (result) {
            is AiResult.Success -> addAiAssistantMessage(result)
            is AiResult.Failure -> when (result.reason) {
                Reason.BLOCKED -> {
                    repository.delete(message.id)
                    local.update { it.copy(input = message.text, showsNotice = true) }
                }
                Reason.OTHER -> {
                    repository.markFailed(message.id)
                    local.update { it.copy(showsNotice = true) }
                }
            }
        }
    }

    private suspend fun askAi(history: List<ChatMessage>): AiResult =
        ai.reply(systemPromptRepository.systemPrompt.first(), history)

    private suspend fun addAiAssistantMessage(reply: AiResult.Success) {
        repository.add(Sender.AI_ASSISTANT, reply.displayText, clock.instant(), reply.speechText)
        speechPlayerRepository.speak(reply.speechText)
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
        const val HISTORY_LIMIT = 20
    }
}

private fun String.limitCodePoints(max: Int): String =
    if (codePointCount(0, length) <= max) this else substring(0, offsetByCodePoints(0, max))
