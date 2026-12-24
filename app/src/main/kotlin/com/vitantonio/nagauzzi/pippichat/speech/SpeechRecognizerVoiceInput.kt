package com.vitantonio.nagauzzi.pippichat.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Locale
import kotlin.coroutines.resume

internal class SpeechRecognizerVoiceInput(
    private val context: Context,
) : VoiceInput {
    override val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    // SpeechRecognizer はメインスレッドでしか使えないので、メインスレッドから呼ぶ
    override suspend fun listen(): String? {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        try {
            return suspendCancellableCoroutine { continuation ->
                recognizer.setRecognitionListener(ResultListener(continuation))
                recognizer.startListening(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.JAPAN.toLanguageTag())
                )
            }
        } finally {
            recognizer.destroy()
        }
    }
}

private class ResultListener(
    private val continuation: CancellableContinuation<String?>,
) : RecognitionListener {
    override fun onResults(results: Bundle) {
        finish(results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
    }

    override fun onError(error: Int) {
        finish(null)
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit

    override fun onBeginningOfSpeech() = Unit

    override fun onRmsChanged(rmsdB: Float) = Unit

    override fun onBufferReceived(buffer: ByteArray?) = Unit

    override fun onEndOfSpeech() = Unit

    override fun onPartialResults(partialResults: Bundle?) = Unit

    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    private fun finish(text: String?) {
        // エラーは続けて届くことがあり、2 回目の resume は例外になる
        if (continuation.isActive) continuation.resume(text)
    }
}
