package com.vitantonio.nagauzzi.pippichat.ui.view.model

import com.vitantonio.nagauzzi.pippichat.data.model.ChatMessage
import com.vitantonio.nagauzzi.pippichat.data.model.Sender
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal sealed interface ChatListItem {
    val key: String

    data class DateSeparator(
        val date: LocalDate,
    ) : ChatListItem {
        val label: String get() = dateFormatter.format(date)

        // 表示の「MM/DD」は年をまたぐと重なるので、キーには年つきの日付を使う
        override val key: String get() = "date-$date"
    }

    data class Bubble(
        val id: Long,
        val sender: Sender,
        val text: String,
        val time: String,
        val failed: Boolean,
    ) : ChatListItem {
        override val key: String get() = "message-$id"
    }
}

private val dateFormatter = DateTimeFormatter.ofPattern("MM/dd")
private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun buildChatListItems(messages: List<ChatMessage>, zone: ZoneId): List<ChatListItem> = buildList {
    var previousDate: LocalDate? = null
    for (message in messages) {
        val dateTime = message.sentAt.atZone(zone)
        val date = dateTime.toLocalDate()
        if (date != previousDate) {
            add(ChatListItem.DateSeparator(date))
            previousDate = date
        }
        add(
            ChatListItem.Bubble(
                id = message.id,
                sender = message.sender,
                text = message.text,
                time = timeFormatter.format(dateTime),
                failed = message.failed
            )
        )
    }
}
