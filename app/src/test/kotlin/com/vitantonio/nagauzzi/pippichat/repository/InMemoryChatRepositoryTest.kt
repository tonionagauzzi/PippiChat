package com.vitantonio.nagauzzi.pippichat.repository

import com.vitantonio.nagauzzi.pippichat.model.Sender
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class InMemoryChatRepositoryTest {
    private val time = Instant.parse("2026-12-16T01:00:00Z")

    @Test
    fun addAppendsMessagesInOrderWithDistinctIds() = runTest {
        val repository = InMemoryChatRepository()

        val first = repository.add(Sender.CHILD, "こんにちは", time)
        val second = repository.add(Sender.PIPPI, "やっほー", time)

        assertEquals(listOf(first, second), repository.messages.first())
        assertNotEquals(first.id, second.id)
    }

    @Test
    fun markFailedChangesOnlyTheTargetMessage() = runTest {
        val repository = InMemoryChatRepository()
        val first = repository.add(Sender.CHILD, "あ", time)
        val second = repository.add(Sender.CHILD, "い", time)

        repository.markFailed(second.id, failed = true)

        val messages = repository.messages.first()
        assertEquals(false, messages[0].failed)
        assertEquals(true, messages[1].failed)
        assertEquals(first, messages[0])
    }

    @Test
    fun deleteRemovesTheMessage() = runTest {
        val repository = InMemoryChatRepository()
        val message = repository.add(Sender.CHILD, "あ", time)

        repository.delete(message.id)

        assertTrue(repository.messages.first().isEmpty())
    }

    @Test
    fun deleteAllRemovesEveryMessage() = runTest {
        val repository = InMemoryChatRepository()
        repository.add(Sender.PIPPI, "やっほー", time)
        repository.add(Sender.CHILD, "あ", time)

        repository.deleteAll()

        assertTrue(repository.messages.first().isEmpty())
    }
}
