package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.data.datasource.speech.SpeechPlayer

internal class RecordingSpeechPlayer : SpeechPlayer {
    val spokenTexts = mutableListOf<String>()
    var stopCount = 0
        private set

    override fun speak(text: String) {
        spokenTexts += text
    }

    override fun stop() {
        stopCount++
    }

    override fun onForeground() = Unit

    override fun onBackground() = Unit
}
