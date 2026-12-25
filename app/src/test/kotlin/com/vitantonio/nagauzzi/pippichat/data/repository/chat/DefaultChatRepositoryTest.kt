@file:OptIn(ExperimentalCoroutinesApi::class)

package com.vitantonio.nagauzzi.pippichat.data.repository.chat

import android.app.Application
import androidx.room3.Room
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.AiResult.Failure.Reason
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.PippiAi
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageDao
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.ChatMessageEntity
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.PippiChatDatabase
import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.testing.InMemoryChatMessageDao
import com.vitantonio.nagauzzi.pippichat.testing.InMemorySystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.MutableClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import kotlin.coroutines.cancellation.CancellationException

@RunWith(RobolectricTestRunner::class)
class DefaultChatRepositoryTest {
    private val databases = TestDatabases()
    private val ai = StubPippiAi()
    private val systemPromptRepository = InMemorySystemPromptRepository()
    private val clock = MutableClock(TIME)

    @After
    fun tearDown() {
        databases.deleteAll()
    }

    @Test
    fun `発言を送って返事が届けば、発言と返事が別々のIDで保存され、読み上げ用の文が結果で返る`() = runTest {
        // Given
        val repository = createRepository()
        ai.onReply = { AiResult.Success(displayText = "こうえんだね", speechText = "公園だね") }

        // When
        val result = repository.send("こうえん いった")

        // Then
        val (message, reply) = repository.messages.first()
        assertEquals(ChatMessage(message.id, Sender.USER, "こうえん いった", TIME), message)
        assertEquals(ChatMessage(reply.id, Sender.AI_ASSISTANT, "こうえんだね", TIME, speechText = "公園だね"), reply)
        assertNotEquals(message.id, reply.id)
        assertEquals(ReplyResult.Success("公園だね"), result)
    }

    @Test
    fun `時計が前の時刻に戻ったあとで返事が届いても、履歴は時刻順に並ぶ`() = runTest {
        // Given
        val repository = createRepository()
        clock.now = TIME.plusSeconds(60)
        ai.onReply = {
            clock.now = TIME
            success("さき")
        }

        // When
        repository.send("あと")

        // Then
        assertEquals(listOf("さき", "あと"), repository.messages.first().map { it.text })
    }

    @Test
    fun `履歴があるとき、送った発言の返事が作れなければ、その発言だけに失敗の印が付く`() = runTest {
        // Given
        val repository = createRepository()
        repository.requestGreeting()
        ai.onReply = { AiResult.Failure(Reason.OTHER) }

        // When
        val result = repository.send("こんにちは")

        // Then
        val messages = repository.messages.first()
        assertEquals(listOf("やっほー", "こんにちは"), messages.map { it.text })
        assertEquals(listOf(false, true), messages.map { it.failed })
        assertEquals(ReplyResult.Failed, result)
    }

    @Test
    fun `履歴があるとき、送った発言がブロックされれば、その発言だけが消えて文が結果で返る`() = runTest {
        // Given
        val repository = createRepository()
        repository.requestGreeting()
        ai.onReply = { AiResult.Failure(Reason.BLOCKED) }

        // When
        val result = repository.send("わるいことば")

        // Then
        assertEquals(listOf("やっほー"), repository.messages.first().map { it.text })
        assertEquals(ReplyResult.Blocked("わるいことば"), result)
    }

    @Test
    fun `返事を待つとき、キャンセルすれば、発言に失敗の印が付いてキャンセルの例外がそのまま届く`() = runTest {
        // Given
        val repository = createRepository()
        val asked = CompletableDeferred<Unit>()
        ai.onReply = {
            asked.complete(Unit)
            awaitCancellation()
        }
        var outcome: Result<ReplyResult>? = null
        val job = launch { outcome = runCatching { repository.send("こんにちは") } }
        asked.await()

        // When
        job.cancel()
        job.join()

        // Then
        assertTrue(outcome?.exceptionOrNull() is CancellationException)
        val message = repository.messages.first().single()
        assertEquals("こんにちは", message.text)
        assertTrue(message.failed)
    }

    @Test
    fun `発言を保存している途中のとき、キャンセルすれば、AIを呼ばずに発言へ失敗の印が付く`() = runTest {
        // Given
        val dao = SlowSaveDao(databases.openInMemory().chatMessageDao())
        val repository = createRepository(dao)
        var outcome: Result<ReplyResult>? = null
        val job = launch { outcome = runCatching { repository.send("こんにちは") } }
        dao.saving.await()

        // When
        job.cancel()
        dao.finishSaving.complete(Unit)
        job.join()

        // Then
        assertTrue(outcome?.exceptionOrNull() is CancellationException)
        val message = repository.messages.first().single()
        assertEquals("こんにちは", message.text)
        assertTrue(message.failed)
        assertTrue(ai.histories.isEmpty())
    }

    @Test
    fun `再送する発言を保存している途中のとき、キャンセルすれば、置き換えた発言に失敗の印が付く`() = runTest {
        // Given
        val actualDao = databases.openInMemory().chatMessageDao()
        val failedId = actualDao.insert(entity("こんにちは", Sender.USER).copy(failed = true))
        val dao = SlowSaveDao(actualDao)
        val repository = createRepository(dao)
        var outcome: Result<ReplyResult?>? = null
        val job = launch { outcome = runCatching { repository.resend(failedId) } }
        dao.saving.await()

        // When
        job.cancel()
        dao.finishSaving.complete(Unit)
        job.join()

        // Then
        assertTrue(outcome?.exceptionOrNull() is CancellationException)
        val message = repository.messages.first().single()
        assertNotEquals(failedId, message.id)
        assertEquals("こんにちは", message.text)
        assertTrue(message.failed)
        assertTrue(ai.histories.isEmpty())
    }

    @Test
    fun `履歴が20件を超えるとき、発言を送れば最新の20件だけがAIに渡される`() = runTest {
        // Given
        val dao = databases.openInMemory().chatMessageDao()
        repeat(25) { dao.insert(entity("$it", if (it % 2 == 0) Sender.AI_ASSISTANT else Sender.USER)) }
        val repository = createRepository(dao)

        // When
        repository.send("さいご")

        // Then
        assertEquals((6..24).map { "$it" } + "さいご", ai.histories.single().map { it.text })
    }

    @Test
    fun `会話の途中でプロンプトを保存したとき、発言を送れば新しいプロンプトで返事を求める`() = runTest {
        // Given
        val repository = createRepository()
        repository.requestGreeting()
        systemPromptRepository.save("あたらしい プロンプト")

        // When
        repository.send("こんにちは")

        // Then
        assertEquals(listOf(DEFAULT_SYSTEM_PROMPT, "あたらしい プロンプト"), ai.systemPrompts)
    }

    @Test
    fun `失敗のあとに会話が続いたとき、再送すれば今の時刻で末尾に移る`() = runTest {
        // Given
        val repository = createRepository()
        ai.onReply = { AiResult.Failure(Reason.OTHER) }
        repository.send("いち")
        val failed = repository.messages.first().single()
        ai.onReply = { success("にだね") }
        repository.send("に")
        clock.now = TIME.plusSeconds(120)
        ai.onReply = { success("いちだね") }

        // When
        val result = repository.resend(failed.id)

        // Then
        val messages = repository.messages.first()
        assertEquals(listOf("に", "にだね", "いち", "いちだね"), messages.map { it.text })
        assertEquals(clock.now, messages[2].sentAt)
        assertTrue(messages.none { it.failed })
        assertEquals(listOf("に", "にだね", "いち"), ai.histories.last().map { it.text })
        assertEquals(ReplyResult.Success("いちだね（読み上げ用）"), result)
    }

    @Test
    fun `失敗した発言があるとき、再送すれば、発言が履歴から一度も消えずに置き換わる`() = runTest {
        // Given
        val repository = createRepository(InMemoryChatMessageDao())
        ai.onReply = { AiResult.Failure(Reason.OTHER) }
        repository.send("こんにちは")
        val failed = repository.messages.first().single()
        val histories = mutableListOf<List<ChatMessage>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.messages.collect { histories += it }
        }
        ai.onReply = { success("こんにちは！") }

        // When
        repository.resend(failed.id)

        // Then
        assertEquals(
            listOf(listOf("こんにちは"), listOf("こんにちは"), listOf("こんにちは", "こんにちは！")),
            histories.map { history -> history.map { it.text } }
        )
        assertEquals(listOf(true, false, false), histories.map { it.first().failed })
    }

    @Test
    fun `失敗の印がない発言やないIDを指定したとき、再送しても何も変わらず、AIも呼ばれない`() = runTest {
        // Given
        val repository = createRepository()
        repository.send("こんにちは")
        val before = repository.messages.first()

        // When
        val notFailed = repository.resend(before.first().id)
        val missing = repository.resend(before.last().id + 1)

        // Then
        assertNull(notFailed)
        assertNull(missing)
        assertEquals(before, repository.messages.first())
        assertEquals(1, ai.histories.size)
    }

    @Test
    fun `プロンプトを保存済みのとき、最初のあいさつを求めれば、そのプロンプトと空の履歴で作られて保存される`() = runTest {
        // Given
        val repository = createRepository()
        systemPromptRepository.save("あたらしい プロンプト")

        // When
        val result = repository.requestGreeting()

        // Then
        assertEquals("あたらしい プロンプト", ai.systemPrompts.single())
        assertTrue(ai.histories.single().isEmpty())
        val greeting = repository.messages.first().single()
        assertEquals(Sender.AI_ASSISTANT, greeting.sender)
        assertEquals("やっほー", greeting.text)
        assertEquals(ReplyResult.Success("やっほー（読み上げ用）"), result)
    }

    @Test
    fun `最初のあいさつがブロックされても、ほかの理由で作れなくても、何も保存されず失敗になる`() = runTest {
        Reason.entries.forEach { reason ->
            // Given
            val repository = createRepository()
            ai.onReply = { AiResult.Failure(reason) }

            // When
            val result = repository.requestGreeting()

            // Then
            assertEquals(ReplyResult.Failed, result)
            assertTrue(repository.messages.first().isEmpty())
        }
    }

    @Test
    fun `履歴が2件あるとき、全件を削除すれば履歴が空になる`() = runTest {
        // Given
        val repository = createRepository()
        repository.send("こんにちは")
        assertEquals(2, repository.messages.first().size)

        // When
        repository.deleteAll()

        // Then
        assertTrue(repository.messages.first().isEmpty())
    }

    @Test
    fun `ファイルに履歴を保存したとき、データベースを開き直しても履歴と読み上げ用の文と失敗の印が残る`() = runTest {
        // Given
        val firstDatabase = databases.openFile()
        val before = createRepository(firstDatabase.chatMessageDao())
        before.requestGreeting()
        ai.onReply = { AiResult.Failure(Reason.OTHER) }
        before.send("こんにちは")
        val saved = before.messages.first()
        databases.close(firstDatabase)

        // When
        val after = createRepository(databases.openFile().chatMessageDao())

        // Then
        val restored = after.messages.first()
        assertEquals(saved, restored)
        assertEquals(listOf("やっほー（読み上げ用）", null), restored.map { it.speechText })
        assertEquals(listOf(false, true), restored.map { it.failed })
    }

    @Test
    fun `履歴を購読しているとき、発言の保存や失敗や返事や全件の削除のたびに、新しい履歴が届く`() = runTest {
        // Given
        val repository = createRepository()
        val emissions = repository.messages.produceIn(backgroundScope)
        assertTrue(emissions.receive().isEmpty())
        val reply = CompletableDeferred<AiResult>()
        ai.onReply = { reply.await() }

        // When
        val job = launch { repository.send("あ") }

        // Then
        assertFalse(emissions.receive().single().failed)

        // When
        reply.complete(AiResult.Failure(Reason.OTHER))
        job.join()

        // Then
        assertTrue(emissions.receive().single().failed)

        // When
        ai.onReply = { success("やっほー") }
        repository.requestGreeting()

        // Then
        assertEquals(2, emissions.receive().size)

        // When
        repository.deleteAll()

        // Then
        assertTrue(emissions.receive().isEmpty())
    }

    private fun createRepository(dao: ChatMessageDao = databases.openInMemory().chatMessageDao()) =
        DefaultChatRepository(dao, ai, systemPromptRepository, clock)
}

private const val DATABASE_NAME = "default-chat-repository-test.db"

private val TIME = Instant.parse("2026-12-16T01:00:00Z")

private fun success(displayText: String) = AiResult.Success(displayText = displayText, speechText = "$displayText（読み上げ用）")

private fun entity(text: String, sender: Sender) = ChatMessageEntity(
    sender = sender,
    text = text,
    sentAtEpochMilli = TIME.toEpochMilli(),
    failed = false,
    speechText = null
)

private class StubPippiAi : PippiAi {
    val systemPrompts = mutableListOf<String>()
    val histories = mutableListOf<List<ChatMessage>>()
    var onReply: suspend () -> AiResult = { success("やっほー") }

    override suspend fun reply(systemPrompt: String, history: List<ChatMessage>): AiResult {
        systemPrompts += systemPrompt
        histories += history
        return onReply()
    }
}

private class SlowSaveDao(
    private val dao: ChatMessageDao,
) : ChatMessageDao by dao {
    val saving = CompletableDeferred<Unit>()
    val finishSaving = CompletableDeferred<Unit>()

    override suspend fun insert(message: ChatMessageEntity): Long = dao.insert(message).also { waitToFinish() }

    override suspend fun replace(id: Long, message: ChatMessageEntity): Long =
        dao.replace(id, message).also { waitToFinish() }

    private suspend fun waitToFinish() {
        saving.complete(Unit)
        finishSaving.await()
    }
}

private class TestDatabases {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val openDatabases = mutableListOf<PippiChatDatabase>()

    fun openInMemory(): PippiChatDatabase =
        Room.inMemoryDatabaseBuilder<PippiChatDatabase>(context).build().also { openDatabases += it }

    fun openFile(): PippiChatDatabase =
        Room.databaseBuilder<PippiChatDatabase>(context, DATABASE_NAME).build().also { openDatabases += it }

    fun close(database: PippiChatDatabase) {
        database.close()
        openDatabases -= database
    }

    fun deleteAll() {
        openDatabases.forEach { it.close() }
        context.deleteDatabase(DATABASE_NAME)
    }
}
