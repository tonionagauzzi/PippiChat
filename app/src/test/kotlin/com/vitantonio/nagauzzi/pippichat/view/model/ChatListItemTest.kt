package com.vitantonio.nagauzzi.pippichat.view.model

import com.vitantonio.nagauzzi.pippichat.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.model.Sender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ChatListItemTest {
    private val tokyo = ZoneId.of("Asia/Tokyo")

    @Test
    fun `東京の日付が途中で変わるとき、一覧を作れば変わり目に日付の区切りが入る`() {
        // Given
        val messages = listOf(
            ChatMessage(1, Sender.AI_ASSISTANT, "やっほー", Instant.parse("2026-12-15T14:58:00Z")),
            ChatMessage(2, Sender.USER, "おはよう", Instant.parse("2026-12-15T14:59:00Z")),
            ChatMessage(3, Sender.AI_ASSISTANT, "おはよう", Instant.parse("2026-12-15T15:01:00Z"))
        )

        // When
        val items = buildChatListItems(messages, tokyo)

        // Then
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
    fun `時と分が1桁のとき、一覧を作れば0で埋めた2桁の時刻になる`() {
        // Given
        val messages = listOf(
            ChatMessage(1, Sender.USER, "あ", Instant.parse("2027-01-02T00:05:00Z"), failed = true)
        )

        // When
        val items = buildChatListItems(messages, tokyo)

        // Then
        assertEquals(
            listOf(
                ChatListItem.DateSeparator(LocalDate.of(2027, 1, 2)),
                ChatListItem.Bubble(1, Sender.USER, "あ", "09:05", failed = true)
            ),
            items
        )
    }

    @Test
    fun `月と日が1桁のとき、日付の区切りを表示すれば0で埋めた2桁になる`() {
        // When
        val january = ChatListItem.DateSeparator(LocalDate.of(2027, 1, 2)).label
        val december = ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16)).label

        // Then
        assertEquals("01/02", january)
        assertEquals("12/16", december)
    }

    @Test
    fun `年だけが違うとき、日付の区切りを比べれば表示は同じでもキーは異なる`() {
        // Given
        val thisYear = ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16))
        val nextYear = ChatListItem.DateSeparator(LocalDate.of(2027, 12, 16))

        // When/Then
        assertEquals(thisYear.label, nextYear.label)
        assertNotEquals(thisYear.key, nextYear.key)
    }

    @Test
    fun `履歴が空のとき、一覧を作れば何も入らない`() {
        // When
        val items = buildChatListItems(emptyList(), tokyo)

        // Then
        assertEquals(emptyList<ChatListItem>(), items)
    }
}
