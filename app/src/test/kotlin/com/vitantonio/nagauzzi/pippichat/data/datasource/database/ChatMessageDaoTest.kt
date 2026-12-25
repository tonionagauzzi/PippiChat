package com.vitantonio.nagauzzi.pippichat.data.datasource.database

import androidx.room3.Room
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `メッセージが2件あるとき、IDを指定して読めばその1件が返り、ないIDなら何も返らない`() = runTest {
        // Given
        dao.insert(entity("あ"))
        val second = dao.insert(entity("い"))

        // When
        val found = dao.findById(second)
        val missing = dao.findById(second + 1)

        // Then
        assertEquals("い", found?.text)
        assertNull(missing)
    }

    @Test
    fun `送信時刻が前後する3件があるとき、直近の2件を読めば、時刻の遅い2件が時刻順に並ぶ`() = runTest {
        // Given
        dao.insert(entity("あと", sentAtEpochMilli = TIME + 1))
        dao.insert(entity("さき1"))
        dao.insert(entity("さき2"))

        // When
        val messages = dao.findLatest(2)

        // Then
        assertEquals(listOf("さき2", "あと"), messages.map { it.text })
    }

    @Test
    fun `読み上げ用の文があるメッセージとないメッセージを追加すれば、一覧でもその有無のまま読み出せる`() = runTest {
        // When
        dao.insert(entity("こうえんだね", sender = Sender.AI_ASSISTANT).copy(speechText = "公園だね"))
        dao.insert(entity("うん"))

        // Then
        assertEquals(listOf("公園だね", null), dao.observeAll().first().map { it.speechText })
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
    fun `メッセージが2件あるとき、片方を置き換えれば、元の1件が消えて新しいIDの1件が増える`() = runTest {
        // Given
        val first = dao.insert(entity("あ").copy(failed = true))
        val second = dao.insert(entity("い"))

        // When
        val replaced = dao.replace(first, entity("あ", sentAtEpochMilli = TIME + 1))

        // Then
        val messages = dao.observeAll().first()
        assertEquals(listOf(second, replaced), messages.map { it.id })
        assertEquals(listOf("い", "あ"), messages.map { it.text })
        assertTrue(messages.none { it.failed })
    }

    @Test
    fun `メッセージを置き換えるとき、新しい1件の追加に失敗すれば、元の1件は消えずに残る`() = runTest {
        // Given
        val first = dao.insert(entity("あ"))
        val second = dao.insert(entity("い"))

        // When
        val result = runCatching { dao.replace(first, entity("う").copy(id = second)) }

        // Then
        assertTrue(result.isFailure)
        assertEquals(listOf("あ", "い"), dao.observeAll().first().map { it.text })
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
        val emissions = dao.observeAll().produceIn(backgroundScope)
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
    ChatMessageEntity(sender = sender, text = text, sentAtEpochMilli = sentAtEpochMilli, failed = false, speechText = null)
