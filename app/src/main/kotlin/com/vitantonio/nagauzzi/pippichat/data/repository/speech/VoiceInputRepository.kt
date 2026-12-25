package com.vitantonio.nagauzzi.pippichat.data.repository.speech

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

internal interface VoiceInputRepository {
    val isAvailable: StateFlow<Boolean>

    // 聞き取りが進むたびに、始めてからの文の全体を渡す。無言が続いても終わらないので、止めるには集めているコルーチンをキャンセルする。
    // 聞き取りを続けられなくなったときは、例外を投げずに Flow を終える
    fun listen(): Flow<String>
}
