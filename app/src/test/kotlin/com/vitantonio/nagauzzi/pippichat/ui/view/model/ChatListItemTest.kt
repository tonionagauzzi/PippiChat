package com.vitantonio.nagauzzi.pippichat.ui.view.model

import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ChatListItemTest {
    @Test
    @DisplayName("東京の日付が途中で変わるとき、一覧を作れば変わり目に日付の区切りが入る")
    fun insertsDateSeparatorWhereTokyoDateChanges() {
        // Given
        val messages = listOf(
            ChatMessage(1, Sender.AI_ASSISTANT, "やっほー", Instant.parse("2026-12-15T14:58:00Z")),
            ChatMessage(2, Sender.USER, "おはよう", Instant.parse("2026-12-15T14:59:00Z")),
            ChatMessage(3, Sender.AI_ASSISTANT, "おはよう", Instant.parse("2026-12-15T15:01:00Z"))
        )

        // When
        val items = buildChatListItems(messages, TOKYO)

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
    @DisplayName("時と分が1桁のとき、一覧を作れば0で埋めた2桁の時刻になる")
    fun padsHourAndMinuteWithZero() {
        // Given
        val messages = listOf(
            ChatMessage(1, Sender.USER, "あ", Instant.parse("2027-01-02T00:05:00Z"), failed = true)
        )

        // When
        val items = buildChatListItems(messages, TOKYO)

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
    @DisplayName("月と日が1桁のとき、日付の区切りを表示すれば0で埋めた2桁になる")
    fun padsMonthAndDayWithZero() {
        // When
        val january = ChatListItem.DateSeparator(LocalDate.of(2027, 1, 2)).label
        val december = ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16)).label

        // Then
        assertEquals("01/02", january)
        assertEquals("12/16", december)
    }

    @Test
    @DisplayName("年だけが違うとき、日付の区切りを比べれば表示は同じでもキーは異なる")
    fun hasDifferentKeysForSameDateInDifferentYears() {
        // Given
        val thisYear = ChatListItem.DateSeparator(LocalDate.of(2026, 12, 16))
        val nextYear = ChatListItem.DateSeparator(LocalDate.of(2027, 12, 16))

        // When/Then
        assertEquals(thisYear.label, nextYear.label)
        assertNotEquals(thisYear.key, nextYear.key)
    }

    @Test
    @DisplayName("履歴が空のとき、一覧を作れば何も入らない")
    fun buildsNothingFromEmptyHistory() {
        // When
        val items = buildChatListItems(emptyList(), TOKYO)

        // Then
        assertEquals(emptyList<ChatListItem>(), items)
    }
}

private val TOKYO = ZoneId.of("Asia/Tokyo")
