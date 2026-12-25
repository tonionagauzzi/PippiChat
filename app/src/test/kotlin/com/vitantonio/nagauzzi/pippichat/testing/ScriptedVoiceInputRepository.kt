package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.data.repository.speech.VoiceInputRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

internal class ScriptedVoiceInputRepository : VoiceInputRepository {
    private lateinit var session: Channel<String>

    override val isAvailable = MutableStateFlow(true)
    var isListening = false
        private set

    override fun listen(): Flow<String> = flow {
        session = Channel(Channel.UNLIMITED)
        isListening = true
        try {
            emitAll(session)
        } finally {
            isListening = false
        }
    }

    fun hear(text: String) {
        session.trySend(text)
    }

    fun finish() {
        session.close()
    }
}
