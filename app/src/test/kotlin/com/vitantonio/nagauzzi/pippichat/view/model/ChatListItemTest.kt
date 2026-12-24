package com.vitantonio.nagauzzi.pippichat.view.model

import com.vitantonio.nagauzzi.pippichat.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.model.Sender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ChatListItemTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")

    @Test
    fun insertsDateSeparatorWhereTheLocalDateChanges() {
        val messages = listOf(
            ChatMessage(1, Sender.AI_ASSISTANT, "やっほー", Instant.parse("2026-12-15T14:58:00Z")),
            ChatMessage(2, Sender.USER, "おはよう", Instant.parse("2026-12-15T14:59:00Z")),
            ChatMessage(3, Sender.AI_ASSISTANT, "おはよう", Instant.parse("2026-12-15T15:01:00Z"))
        )

        val items = buildChatListItems(messages, tokyo)

        assertEquals(
            listOf(
                ChatListItem.DateSeparator(LocalDate.of(2026, 12, 15)),
                ChatListItem.Bubble(1, Sender.AI_ASSISTANT, "やっほー", "23:58", failed = false),
                ChatListItem.Bubble(2, Sender.USER, "おはよう", "23:59", failed = false),
                ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16)),
                ChatListItem.Bubble(3, Sender.AI_ASSISTANT, "おはよう", "00:01", failed = false)
            ),
            items
        )
    }

    @Test
    fun padsMonthDayHourAndMinuteWithZeros() {
        val messages = listOf(
            ChatMessage(1, Sender.USER, "あ", Instant.parse("2027-01-02T00:05:00Z"), failed = true)
        )

        val items = buildChatListItems(messages, tokyo)

        assertEquals(
            listOf(
                ChatListItem.DateSeparator(LocalDate.of(2027, 1, 2)),
                ChatListItem.Bubble(1, Sender.USER, "あ", "09:05", failed = true)
            ),
            items
        )
    }

    @Test
    fun dateSeparatorLabelIsMonthAndDayWithZeros() {
        assertEquals("01/02", ChatListItem.DateSeparator(LocalDate.of(2027, 1, 2)).label)
        assertEquals("12/16", ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16)).label)
    }

    @Test
    fun dateSeparatorKeysDifferAcrossYears() {
        val thisYear = ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16))
        val nextYear = ChatListItem.DateSeparator(LocalDate.of(2027, 12, 16))

        assertEquals(thisYear.label, nextYear.label)
        assertNotEquals(thisYear.key, nextYear.key)
    }

    @Test
    fun returnsNothingForEmptyHistory() {
        assertEquals(emptyList<ChatListItem>(), buildChatListItems(emptyList(), tokyo))
    }
}
