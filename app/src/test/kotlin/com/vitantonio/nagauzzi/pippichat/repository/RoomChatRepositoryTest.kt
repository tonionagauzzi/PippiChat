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
    private val databases = TestDatabases()

    @After
    fun tearDown() {
        databases.deleteAll()
    }

    @Test
    fun `履歴に2件を追加すれば、別々のIDが付いた保存内容が返る`() = runTest {
        // Given
        val repository = RoomChatRepository(databases.openInMemory().chatMessageDao())

        // When
        val first = repository.add(Sender.USER, "こんにちは", TIME)
        val second = repository.add(Sender.AI_ASSISTANT, "やっほー", TIME.plusSeconds(1))

        // Then
        assertEquals(listOf(first, second), repository.messages.first())
        assertNotEquals(first.id, second.id)
        assertEquals(ChatMessage(first.id, Sender.USER, "こんにちは", TIME, failed = false), first)
    }

    @Test
    fun `送信時刻の遅いメッセージを先に追加しても、履歴は時刻順に並ぶ`() = runTest {
        // Given
        val repository = RoomChatRepository(databases.openInMemory().chatMessageDao())

        // When
        repository.add(Sender.USER, "あと", TIME.plusSeconds(60))
        repository.add(Sender.AI_ASSISTANT, "さき", TIME)

        // Then
        assertEquals(listOf("さき", "あと"), repository.messages.first().map { it.text })
    }

    @Test
    fun `履歴が2件あるとき、片方に失敗の印を付ければもう片方は変わらない`() = runTest {
        // Given
        val repository = RoomChatRepository(databases.openInMemory().chatMessageDao())
        val first = repository.add(Sender.USER, "あ", TIME)
        val second = repository.add(Sender.USER, "い", TIME)

        // When
        repository.markFailed(second.id)

        // Then
        assertEquals(listOf(first, second.copy(failed = true)), repository.messages.first())
    }

    @Test
    fun `履歴が2件あるとき、片方を削除すればもう片方だけが残る`() = runTest {
        // Given
        val repository = RoomChatRepository(databases.openInMemory().chatMessageDao())
        val first = repository.add(Sender.AI_ASSISTANT, "やっほー", TIME)
        val second = repository.add(Sender.USER, "あ", TIME)

        // When
        repository.delete(second.id)

        // Then
        assertEquals(listOf(first), repository.messages.first())
    }

    @Test
    fun `履歴が2件あるとき、全件を削除すれば履歴が空になる`() = runTest {
        // Given
        val repository = RoomChatRepository(databases.openInMemory().chatMessageDao())
        repository.add(Sender.AI_ASSISTANT, "やっほー", TIME)
        repository.add(Sender.USER, "あ", TIME)

        // When
        repository.deleteAll()

        // Then
        assertTrue(repository.messages.first().isEmpty())
    }

    @Test
    fun `ファイルに履歴を保存したとき、データベースを開き直しても履歴と失敗の印が残る`() = runTest {
        // Given
        val firstDatabase = databases.openFile()
        val before = RoomChatRepository(firstDatabase.chatMessageDao())
        val greeting = before.add(Sender.AI_ASSISTANT, "やっほー", TIME)
        val failed = before.add(Sender.USER, "こんにちは", TIME.plusSeconds(1))
        before.markFailed(failed.id)
        databases.close(firstDatabase)

        // When
        val after = RoomChatRepository(databases.openFile().chatMessageDao())

        // Then
        assertEquals(listOf(greeting, failed.copy(failed = true)), after.messages.first())
    }

    @Test
    fun `履歴を購読しているとき、追加や変更や全件の削除をすれば、そのたびに新しい履歴が届く`() = runTest {
        // Given
        val repository = RoomChatRepository(databases.openInMemory().chatMessageDao())
        val emissions = Channel<List<ChatMessage>>(Channel.UNLIMITED)
        backgroundScope.launch { repository.messages.collect { emissions.send(it) } }
        assertTrue(emissions.receive().isEmpty())

        // When
        val message = repository.add(Sender.USER, "あ", TIME)

        // Then
        assertEquals(listOf(message), emissions.receive())

        // When
        repository.markFailed(message.id)

        // Then
        assertTrue(emissions.receive().single().failed)

        // When
        repository.add(Sender.AI_ASSISTANT, "やっほー", TIME)

        // Then
        assertEquals(2, emissions.receive().size)

        // When
        repository.deleteAll()

        // Then
        assertTrue(emissions.receive().isEmpty())
    }
}

private const val DATABASE_NAME = "room-chat-repository-test.db"

private val TIME = Instant.parse("2026-12-16T01:00:00Z")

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
