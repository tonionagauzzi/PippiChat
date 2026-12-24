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

    @After
    fun tearDown() {
        openDatabases.forEach { it.close() }
        context.deleteDatabase(DATABASE_NAME)
    }

    @Test
    fun addReturnsTheStoredMessageWithDistinctIds() = runTest {
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())

        val first = repository.add(Sender.USER, "こんにちは", time)
        val second = repository.add(Sender.AI_ASSISTANT, "やっほー", time.plusSeconds(1))

        assertEquals(listOf(first, second), repository.messages.first())
        assertNotEquals(first.id, second.id)
        assertEquals(ChatMessage(first.id, Sender.USER, "こんにちは", time, failed = false), first)
    }

    @Test
    fun messagesAreOrderedBySentTime() = runTest {
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())

        repository.add(Sender.USER, "あと", time.plusSeconds(60))
        repository.add(Sender.AI_ASSISTANT, "さき", time)

        assertEquals(listOf("さき", "あと"), repository.messages.first().map { it.text })
    }

    @Test
    fun markFailedSetsTheMark() = runTest {
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        val first = repository.add(Sender.USER, "あ", time)
        val second = repository.add(Sender.USER, "い", time)

        repository.markFailed(second.id)

        assertEquals(listOf(first, second.copy(failed = true)), repository.messages.first())
    }

    @Test
    fun deleteRemovesTheMessage() = runTest {
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        val first = repository.add(Sender.AI_ASSISTANT, "やっほー", time)
        val second = repository.add(Sender.USER, "あ", time)

        repository.delete(second.id)

        assertEquals(listOf(first), repository.messages.first())
    }

    @Test
    fun deleteAllRemovesEveryMessage() = runTest {
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        repository.add(Sender.AI_ASSISTANT, "やっほー", time)
        repository.add(Sender.USER, "あ", time)

        repository.deleteAll()

        assertTrue(repository.messages.first().isEmpty())
    }

    @Test
    fun messagesRemainAfterReopeningTheDatabase() = runTest {
        val firstDatabase = openFile(context, openDatabases)
        val before = RoomChatRepository(firstDatabase.chatMessageDao())
        val greeting = before.add(Sender.AI_ASSISTANT, "やっほー", time)
        val failed = before.add(Sender.USER, "こんにちは", time.plusSeconds(1))
        before.markFailed(failed.id)
        firstDatabase.close()
        openDatabases -= firstDatabase

        val after = RoomChatRepository(openFile(context, openDatabases).chatMessageDao())

        assertEquals(listOf(greeting, failed.copy(failed = true)), after.messages.first())
    }

    @Test
    fun messagesEmitAfterEveryChange() = runTest {
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        val emissions = Channel<List<ChatMessage>>(Channel.UNLIMITED)
        backgroundScope.launch { repository.messages.collect { emissions.send(it) } }
        assertTrue(emissions.receive().isEmpty())

        val message = repository.add(Sender.USER, "あ", time)
        assertEquals(listOf(message), emissions.receive())

        repository.markFailed(message.id)
        assertTrue(emissions.receive().single().failed)

        repository.add(Sender.AI_ASSISTANT, "やっほー", time)
        assertEquals(2, emissions.receive().size)

        repository.deleteAll()
        assertTrue(emissions.receive().isEmpty())
    }
}

private const val DATABASE_NAME = "room-chat-repository-test.db"

private fun openInMemory(context: Application, openDatabases: MutableList<PippiChatDatabase>): PippiChatDatabase =
    Room.inMemoryDatabaseBuilder<PippiChatDatabase>(context).build().also { openDatabases += it }

private fun openFile(context: Application, openDatabases: MutableList<PippiChatDatabase>): PippiChatDatabase =
    Room.databaseBuilder<PippiChatDatabase>(context, DATABASE_NAME).build().also { openDatabases += it }
