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
    fun `履歴に2件を追加すれば、別々のIDが付いた保存内容が返る`() = runTest {
        // Given
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())

        // When
        val first = repository.add(Sender.USER, "こんにちは", time)
        val second = repository.add(Sender.AI_ASSISTANT, "やっほー", time.plusSeconds(1))

        // Then
        assertEquals(listOf(first, second), repository.messages.first())
        assertNotEquals(first.id, second.id)
        assertEquals(ChatMessage(first.id, Sender.USER, "こんにちは", time, failed = false), first)
    }

    @Test
    fun `送信時刻の遅いメッセージを先に追加しても、履歴は時刻順に並ぶ`() = runTest {
        // Given
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())

        // When
        repository.add(Sender.USER, "あと", time.plusSeconds(60))
        repository.add(Sender.AI_ASSISTANT, "さき", time)

        // Then
        assertEquals(listOf("さき", "あと"), repository.messages.first().map { it.text })
    }

    @Test
    fun `履歴が2件あるとき、片方に失敗の印を付ければもう片方は変わらない`() = runTest {
        // Given
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        val first = repository.add(Sender.USER, "あ", time)
        val second = repository.add(Sender.USER, "い", time)

        // When
        repository.markFailed(second.id)

        // Then
        assertEquals(listOf(first, second.copy(failed = true)), repository.messages.first())
    }

    @Test
    fun `履歴が2件あるとき、片方を削除すればもう片方だけが残る`() = runTest {
        // Given
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        val first = repository.add(Sender.AI_ASSISTANT, "やっほー", time)
        val second = repository.add(Sender.USER, "あ", time)

        // When
        repository.delete(second.id)

        // Then
        assertEquals(listOf(first), repository.messages.first())
    }

    @Test
    fun `履歴が2件あるとき、全件を削除すれば履歴が空になる`() = runTest {
        // Given
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        repository.add(Sender.AI_ASSISTANT, "やっほー", time)
        repository.add(Sender.USER, "あ", time)

        // When
        repository.deleteAll()

        // Then
        assertTrue(repository.messages.first().isEmpty())
    }

    @Test
    fun `ファイルに履歴を保存したとき、データベースを開き直しても履歴と失敗の印が残る`() = runTest {
        // Given
        val firstDatabase = openFile(context, openDatabases)
        val before = RoomChatRepository(firstDatabase.chatMessageDao())
        val greeting = before.add(Sender.AI_ASSISTANT, "やっほー", time)
        val failed = before.add(Sender.USER, "こんにちは", time.plusSeconds(1))
        before.markFailed(failed.id)
        firstDatabase.close()
        openDatabases -= firstDatabase

        // When
        val after = RoomChatRepository(openFile(context, openDatabases).chatMessageDao())

        // Then
        assertEquals(listOf(greeting, failed.copy(failed = true)), after.messages.first())
    }

    @Test
    fun `履歴を購読しているとき、追加や変更や全件の削除をすれば、そのたびに新しい履歴が届く`() = runTest {
        // Given
        val repository = RoomChatRepository(openInMemory(context, openDatabases).chatMessageDao())
        val emissions = Channel<List<ChatMessage>>(Channel.UNLIMITED)
        backgroundScope.launch { repository.messages.collect { emissions.send(it) } }
        assertTrue(emissions.receive().isEmpty())

        // When
        val message = repository.add(Sender.USER, "あ", time)

        // Then
        assertEquals(listOf(message), emissions.receive())

        // When
        repository.markFailed(message.id)

        // Then
        assertTrue(emissions.receive().single().failed)

        // When
        repository.add(Sender.AI_ASSISTANT, "やっほー", time)

        // Then
        assertEquals(2, emissions.receive().size)

        // When
        repository.deleteAll()

        // Then
        assertTrue(emissions.receive().isEmpty())
    }
}

private const val DATABASE_NAME = "room-chat-repository-test.db"

private fun openInMemory(context: Application, openDatabases: MutableList<PippiChatDatabase>): PippiChatDatabase =
    Room.inMemoryDatabaseBuilder<PippiChatDatabase>(context).build().also { openDatabases += it }

private fun openFile(context: Application, openDatabases: MutableList<PippiChatDatabase>): PippiChatDatabase =
    Room.databaseBuilder<PippiChatDatabase>(context, DATABASE_NAME).build().also { openDatabases += it }
