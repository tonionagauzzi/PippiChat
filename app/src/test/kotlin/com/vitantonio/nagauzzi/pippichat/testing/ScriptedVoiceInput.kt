package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.speech.VoiceInput
import kotlinx.coroutines.CompletableDeferred

internal class ScriptedVoiceInput : VoiceInput {
    private val results = mutableListOf<CompletableDeferred<String?>>()

    override var isAvailable = true
    val listenCount get() = results.size
    var isListening = false
        private set

    override suspend fun listen(): String? {
        val result = CompletableDeferred<String?>()
        results += result
        isListening = true
        try {
            return result.await()
        } finally {
            isListening = false
        }
    }

    fun finish(text: String?) {
        results.last().complete(text)
    }
}
