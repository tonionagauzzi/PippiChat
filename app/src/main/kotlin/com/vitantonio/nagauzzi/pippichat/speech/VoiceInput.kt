package com.vitantonio.nagauzzi.pippichat.speech

internal interface VoiceInput {
    val isAvailable: Boolean

    // 話し終わるまで待って、聞き取った文を返す。聞き取れなかったときは null を返す。途中でやめるには、呼び出したコルーチンをキャンセルする
    suspend fun listen(): String?
}
