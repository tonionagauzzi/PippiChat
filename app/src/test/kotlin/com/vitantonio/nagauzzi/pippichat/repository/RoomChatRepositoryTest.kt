package com.vitantonio.nagauzzi.pippichat.repository

import android.app.Application
import androidx.room3.Room
import com.vitantonio.nagauzzi.pippichat.database.PippiChatDatabase
import com.vitantonio.nagauzzi.pippichat.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.model.Sender
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class RoomChatRepositoryTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val time = Instant.parse("2026-12-16T01:00:00Z")
    private val openDatabases = mutableListOf<PippiChatDatabase>()

    private fun openInMemory(): PippiChatDatabase =
        Room.inMemoryDatabaseBuilder<PippiChatDatabase>(context).build().also { openDatabases += it }

    private fun openFile(): PippiChatDatabase =
        Room.databaseBuilder<PippiChatDatabase>(context, DATABASE_NAME).build().also { openDatabases += it }

    @After
    fun tearDown() {
        openDatabases.forEach { it.close() }
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun addReturnsTheStoredMessageWithDistinctIds() = runTest {
        val repository = RoomChatRepository(openInMemory().chatMessageDao())

        val first = repository.add(Sender.CHILD, "こんにちは", time)
        val second = repository.add(Sender.PIPPI, "やっほー", time.plusSeconds(1))

        assertEquals(listOf(first, second), repository.messages.first())
        assertNotEquals(first.id, second.id)
        assertEquals(ChatMessage(first.id, Sender.CHILD, "こんにちは", time, failed = false), first)
    }

    @Test
    fun messagesAreOrderedBySentTime() = runTest {
        val repository = RoomChatRepository(openInMemory().chatMessageDao())

        repository.add(Sender.CHILD, "あと", time.plusSeconds(60))
        repository.add(Sender.PIPPI, "さき", time)

        assertEquals(listOf("さき", "あと"), repository.messages.first().map { it.text })
    }

    @Test
    fun markFailedSetsAndClearsTheMark() = runTest {
        val repository = RoomChatRepository(openInMemory().chatMessageDao())
        val first = repository.add(Sender.CHILD, "あ", time)
        val second = repository.add(Sender.CHILD, "い", time)

        repository.markFailed(second.id, failed = true)
        assertEquals(listOf(first, second.copy(failed = true)), repository.messages.first())

        repository.markFailed(second.id, failed = false)
        assertEquals(listOf(first, second), repository.messages.first())
    }

    @Test
    fun deleteRemovesTheMessage() = runTest {
        val repository = RoomChatRepository(openInMemory().chatMessageDao())
        val first = repository.add(Sender.PIPPI, "やっほー", time)
        val second = repository.add(Sender.CHILD, "あ", time)

        repository.delete(second.id)

        assertEquals(listOf(first), repository.messages.first())
    }

    @Test
    fun deleteAllRemovesEveryMessage() = runTest {
        val repository = RoomChatRepository(openInMemory().chatMessageDao())
        repository.add(Sender.PIPPI, "やっほー", time)
        repository.add(Sender.CHILD, "あ", time)

        repository.deleteAll()

        assertTrue(repository.messages.first().isEmpty())
    }

    @Test
    fun messagesRemainAfterReopeningTheDatabase() = runTest {
        val firstDatabase = openFile()
        val before = RoomChatRepository(firstDatabase.chatMessageDao())
        val greeting = before.add(Sender.PIPPI, "やっほー", time)
        val failed = before.add(Sender.CHILD, "こんにちは", time.plusSeconds(1))
        before.markFailed(failed.id, failed = true)
        firstDatabase.close()
        openDatabases -= firstDatabase

        val after = RoomChatRepository(openFile().chatMessageDao())

        assertEquals(listOf(greeting, failed.copy(failed = true)), after.messages.first())
    }

    @Test
    fun messagesEmitAfterEveryChange() = runTest {
        val repository = RoomChatRepository(openInMemory().chatMessageDao())
        val emissions = Channel<List<ChatMessage>>(Channel.UNLIMITED)
        backgroundScope.launch { repository.messages.collect { emissions.send(it) } }
        assertTrue(emissions.receive().isEmpty())

        val message = repository.add(Sender.CHILD, "あ", time)
        assertEquals(listOf(message), emissions.receive())

        repository.markFailed(message.id, failed = true)
        assertTrue(emissions.receive().single().failed)

        repository.markFailed(message.id, failed = false)
        assertFalse(emissions.receive().single().failed)

        repository.add(Sender.PIPPI, "やっほー", time)
        assertEquals(2, emissions.receive().size)

        repository.deleteAll()
        assertTrue(emissions.receive().isEmpty())
    }

    companion object {
        private const val DATABASE_NAME = "room-chat-repository-test.db"
    }
}
