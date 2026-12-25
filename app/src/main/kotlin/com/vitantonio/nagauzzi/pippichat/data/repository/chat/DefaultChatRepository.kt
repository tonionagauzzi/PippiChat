package com.vitantonio.nagauzzi.pippichat.data.repository.chat

import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.PippiAi
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageDao
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageEntity
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.toChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.SystemPromptRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Clock
import kotlin.coroutines.cancellation.CancellationException

internal class DefaultChatRepository(
    private val dao: ChatMessageDao,
    private val ai: PippiAi,
    private val systemPromptRepository: SystemPromptRepository,
    private val clock: Clock,
) : ChatRepository {
    override val messages: Flow<List<ChatMessage>> =
        dao.observeAll().map { entities -> entities.map { it.toChatMessage() } }

    override suspend fun send(text: String): ReplyResult =
        saveAndReply(text) { dao.insert(it) }

    override suspend fun resend(messageId: Long): ReplyResult? {
        val failed = dao.findById(messageId)?.takeIf { it.failed } ?: return null
        return saveAndReply(failed.text) { dao.replace(failed.id, it) }
    }

    override suspend fun requestGreeting(): ReplyResult =
        when (val result = askAi(emptyList())) {
            is AiResult.Success -> saveReply(result)
            // 入力欄に戻す発言がないので、ブロックもほかの失敗と区別しない
            is AiResult.Failure -> ReplyResult.Failed
        }

    override suspend fun deleteAll() {
        dao.deleteAll()
    }

    private suspend fun saveAndReply(text: String, save: suspend (ChatMessageEntity) -> Long): ReplyResult {
        // 保存の途中で止まると、残った発言の ID が分からず失敗の印を付けられないので、保存だけは最後まで進める
        val id = withContext(NonCancellable) { save(createMessage(Sender.USER, text)) }
        val result = try {
            askAi(dao.findLatest(HISTORY_LIMIT).map { it.toChatMessage() })
        } catch (e: CancellationException) {
            withContext(NonCancellable) { dao.markFailed(id) }
            throw e
        }
        return when (result) {
            is AiResult.Success -> saveReply(result)
            is AiResult.Failure -> when (result.reason) {
                Reason.BLOCKED -> {
                    dao.delete(id)
                    ReplyResult.Blocked(text)
                }
                Reason.OTHER -> {
                    dao.markFailed(id)
                    ReplyResult.Failed
                }
            }
        }
    }

    private suspend fun askAi(history: List<ChatMessage>): AiResult =
        ai.reply(systemPromptRepository.systemPrompt.first(), history)

    private suspend fun saveReply(reply: AiResult.Success): ReplyResult {
        dao.insert(createMessage(Sender.AI_ASSISTANT, reply.displayText, reply.speechText))
        return ReplyResult.Success(reply.speechText)
    }

    private fun createMessage(sender: Sender, text: String, speechText: String? = null) =
        ChatMessageEntity(
            sender = sender,
            text = text,
            sentAtEpochMilli = clock.millis(),
            failed = false,
            speechText = speechText
        )

    private companion object {
        const val HISTORY_LIMIT = 20
    }
}
