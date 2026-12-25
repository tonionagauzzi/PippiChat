package com.vitantonio.nagauzzi.pippichat.data.repository.chat

internal sealed interface ReplyResult {
    data class Success(
        val speechText: String,
    ) : ReplyResult

    // 発言は履歴から消えるので、入力欄に戻せるように文を渡す
    data class Blocked(
        val text: String,
    ) : ReplyResult

    data object Failed : ReplyResult
}
