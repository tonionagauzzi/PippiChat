package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.speech.VoiceInput
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal class ScriptedVoiceInput : VoiceInput {
    private val sessions = mutableListOf<Channel<String>>()

    override var isAvailable = true
    val listenCount get() = sessions.size
    var isListening = false
        private set

    override fun listen(): Flow<String> = flow {
        val session = Channel<String>(Channel.UNLIMITED)
        sessions += session
        isListening = true
        try {
            emitAll(session)
        } finally {
            isListening = false
        }
    }

    fun hear(text: String) {
        sessions.last().trySend(text)
    }

    fun finish() {
        sessions.last().close()
    }
}
