package com.vitantonio.nagauzzi.pippichat.data.repository.speech

internal interface SpeechPlayerRepository {
    // 前の読み上げが残っていれば、止めてから読み上げる。アプリが裏に回っている間は読み上げず、前面に戻っても読み直さない
    fun speak(text: String)

    fun stop()

    fun onForeground()

    fun onBackground()
}
