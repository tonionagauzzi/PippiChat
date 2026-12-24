package com.vitantonio.nagauzzi.pippichat.speech

internal interface SpeechPlayer {
    // 前の読み上げが残っていれば、止めてから読み上げる
    fun speak(text: String)

    fun stop()
}
