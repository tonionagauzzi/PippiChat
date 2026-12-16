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

    private val time = 1_797_000_000_000L

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder<PippiChatDatabase>(RuntimeEnvironment.getApplication()).build()
        dao = database.chatMessageDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entity(text: String, sentAtEpochMilli: Long = time, sender: Sender = Sender.CHILD) =
        ChatMessageEntity(sender = sender, text = text, sentAtEpochMilli = sentAtEpochMilli, failed = false)

    @Test
    fun observeAllReturnsMessagesInOrderOfSentTimeThenInsertion() = runTest {
        dao.insert(entity("あと", sentAtEpochMilli = time + 1))
        dao.insert(entity("さき1"))
        dao.insert(entity("さき2"))

        assertEquals(listOf("さき1", "さき2", "あと"), dao.observeAll().first().map { it.text })
    }

    @Test
    fun insertReturnsTheGeneratedId() = runTest {
        val id = dao.insert(entity("あ", sender = Sender.PIPPI))

        val stored = dao.observeAll().first().single()
        assertEquals(id, stored.id)
        assertEquals(Sender.PIPPI, stored.sender)
        assertEquals(time, stored.sentAtEpochMilli)
    }

    @Test
    fun updateFailedChangesOnlyTheTargetMessage() = runTest {
        val first = dao.insert(entity("あ"))
        val second = dao.insert(entity("い"))

        dao.updateFailed(second, failed = true)
        assertEquals(listOf(false, true), dao.observeAll().first().map { it.failed })

        dao.updateFailed(second, failed = false)
        assertEquals(listOf(false, false), dao.observeAll().first().map { it.failed })
        assertEquals(listOf(first, second), dao.observeAll().first().map { it.id })
    }

    @Test
    fun deleteRemovesOnlyTheTargetMessage() = runTest {
        dao.insert(entity("あ"))
        val second = dao.insert(entity("い"))

        dao.delete(second)

        assertEquals(listOf("あ"), dao.observeAll().first().map { it.text })
    }

    @Test
    fun deleteAllRemovesEveryMessage() = runTest {
        dao.insert(entity("あ"))
        dao.insert(entity("い"))

        dao.deleteAll()

        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun observeAllEmitsAfterEveryChange() = runTest {
        val emissions = Channel<List<ChatMessageEntity>>(Channel.UNLIMITED)
        backgroundScope.launch { dao.observeAll().collect { emissions.send(it) } }
        assertTrue(emissions.receive().isEmpty())

        val id = dao.insert(entity("あ"))
        assertEquals(listOf("あ"), emissions.receive().map { it.text })

        dao.updateFailed(id, failed = true)
        assertTrue(emissions.receive().single().failed)

        dao.delete(id)
        assertTrue(emissions.receive().isEmpty())
    }
}
