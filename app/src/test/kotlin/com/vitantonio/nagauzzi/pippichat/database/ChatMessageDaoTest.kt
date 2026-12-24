package com.vitantonio.nagauzzi.pippichat.database

import androidx.room3.Room
import com.vitantonio.nagauzzi.pippichat.model.Sender
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class ChatMessageDaoTest {
    private lateinit var database: PippiChatDatabase
    private lateinit var dao: ChatMessageDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<PippiChatDatabase>(RuntimeEnvironment.getApplication()).build()
        dao = database.chatMessageDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `送信時刻が前後するとき、一覧を読めば時刻順に並び、同じ時刻なら追加順になる`() = runTest {
        // Given
        dao.insert(entity("あと", sentAtEpochMilli = TIME + 1))
        dao.insert(entity("さき1"))
        dao.insert(entity("さき2"))

        // When
        val messages = dao.observeAll().first()

        // Then
        assertEquals(listOf("さき1", "さき2", "あと"), messages.map { it.text })
    }

    @Test
    fun `メッセージを追加すれば、付けられたIDが返り内容が保存される`() = runTest {
        // When
        val id = dao.insert(entity("あ", sender = Sender.AI_ASSISTANT))

        // Then
        val stored = dao.observeAll().first().single()
        assertEquals(id, stored.id)
        assertEquals(Sender.AI_ASSISTANT, stored.sender)
        assertEquals(TIME, stored.sentAtEpochMilli)
    }

    @Test
    fun `メッセージが2件あるとき、片方に失敗の印を付ければその1件だけに付く`() = runTest {
        // Given
        val first = dao.insert(entity("あ"))
        val second = dao.insert(entity("い"))

        // When
        dao.markFailed(second)

        // Then
        assertEquals(listOf(false, true), dao.observeAll().first().map { it.failed })
        assertEquals(listOf(first, second), dao.observeAll().first().map { it.id })
    }

    @Test
    fun `メッセージが2件あるとき、片方を削除すればその1件だけが消える`() = runTest {
        // Given
        dao.insert(entity("あ"))
        val second = dao.insert(entity("い"))

        // When
        dao.delete(second)

        // Then
        assertEquals(listOf("あ"), dao.observeAll().first().map { it.text })
    }

    @Test
    fun `メッセージが2件あるとき、全件を削除すれば一覧が空になる`() = runTest {
        // Given
        dao.insert(entity("あ"))
        dao.insert(entity("い"))

        // When
        dao.deleteAll()

        // Then
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun `一覧を購読しているとき、追加や変更や削除をすれば、そのたびに新しい一覧が届く`() = runTest {
        // Given
        val emissions = Channel<List<ChatMessageEntity>>(Channel.UNLIMITED)
        backgroundScope.launch { dao.observeAll().collect { emissions.send(it) } }
        assertTrue(emissions.receive().isEmpty())

        // When
        val id = dao.insert(entity("あ"))

        // Then
        assertEquals(listOf("あ"), emissions.receive().map { it.text })

        // When
        dao.markFailed(id)

        // Then
        assertTrue(emissions.receive().single().failed)

        // When
        dao.delete(id)

        // Then
        assertTrue(emissions.receive().isEmpty())
    }
}

private const val TIME = 1_797_000_000_000L

private fun entity(text: String, sentAtEpochMilli: Long = TIME, sender: Sender = Sender.USER) =
    ChatMessageEntity(sender = sender, text = text, sentAtEpochMilli = sentAtEpochMilli, failed = false)
