package com.vitantonio.nagauzzi.pippichat.data.repository.speech

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

internal class SpeechRecognizerVoiceInputRepository(
    private val context: Context,
) : VoiceInputRepository {
    private val isDefaultAvailable = SpeechRecognizer.isRecognitionAvailable(context)

    // ここで分かるのは認識サービスの有無だけなので、日本語に対応していないと後から分かれば false にする
    private var canUseOnDevice = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

    private val availability = MutableStateFlow(canUseOnDevice || isDefaultAvailable)
    override val isAvailable: StateFlow<Boolean> = availability.asStateFlow()

    // SpeechRecognizer はメインスレッドでしか使えないので、メインスレッドで集める
    override fun listen(): Flow<String> = callbackFlow {
        val session = ListeningSession(this)
        session.start()
        awaitClose { session.destroy() }
    }.conflate()

    private inner class ListeningSession(
        private val output: ProducerScope<String>,
    ) {
        private var isOnDevice = canUseOnDevice
        private var recognizer: SpeechRecognizer? = null
        private var failureCount = 0
        private var startedAt = 0L
        private var finishedText = ""
        private var partialText = ""

        fun start() {
            destroy()
            recognizer = createRecognizer()
            startRound()
        }

        fun destroy() {
            recognizer?.destroy()
            recognizer = null
        }

        private fun createRecognizer(): SpeechRecognizer {
            val recognizer = if (isOnDevice) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
            recognizer.setRecognitionListener(RecognizerListener(recognizer))
            return recognizer
        }

        private fun startRound() {
            startedAt = SystemClock.elapsedRealtime()
            recognizer?.startListening(createRecognizerIntent())
        }

        private fun startAgain() {
            // 始めてすぐ終わることが続くときに待たずに始め直すと、空回りになる
            if (SystemClock.elapsedRealtime() - startedAt < MIN_ROUND_MILLIS) {
                retryLater()
            } else {
                failureCount = 0
                startRound()
            }
        }

        private fun retryLater() {
            failureCount++
            if (failureCount > MAX_RETRY_COUNT) {
                output.close()
                return
            }
            // 1 回の失敗でエラーが続けて届くことがあるので、待つ前に捨てて、やり直しが重ならないようにする
            destroy()
            output.launch {
                delay(RETRY_DELAY)
                // 認識サービスとの接続が切れていると、同じ SpeechRecognizer では始め直せない
                start()
            }
        }

        private fun switchToDefault(error: Int) {
            if (!isOnDevice) {
                output.close()
                return
            }
            if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) {
                canUseOnDevice = false
                availability.value = isDefaultAvailable
            } else {
                recognizer?.triggerModelDownload(createRecognizerIntent())
            }
            if (!isDefaultAvailable) {
                output.close()
                return
            }
            isOnDevice = false
            start()
        }

        // 確定した文が届かないまま終わることがあり、途中経過を捨てると、画面に出ていた文が消えてしまう
        private fun finishText(text: String = "") {
            finishedText += text.ifEmpty { partialText }
            partialText = ""
            if (text.isNotEmpty()) sendText()
        }

        private fun sendText() {
            failureCount = 0
            output.trySend(finishedText + partialText)
        }

        private inner class RecognizerListener(
            private val source: SpeechRecognizer,
        ) : RecognitionListener {
            // destroy() はメッセージを積むだけなので、先に積まれていた通知は、捨てた後にも届く
            private val isDiscarded get() = source !== recognizer

            override fun onPartialResults(partialResults: Bundle?) {
                if (isDiscarded) return
                val text = partialResults.bestText()
                if (text.isEmpty()) return
                partialText = text
                sendText()
            }

            override fun onSegmentResults(segmentResults: Bundle) {
                if (isDiscarded) return
                finishText(segmentResults.bestText())
            }

            override fun onEndOfSegmentedSession() {
                if (isDiscarded) return
                finishText()
                startAgain()
            }

            override fun onResults(results: Bundle?) {
                if (isDiscarded) return
                finishText(results.bestText())
                startAgain()
            }

            override fun onError(error: Int) {
                if (isDiscarded) return
                finishText()
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> startAgain()
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> output.close()
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
                    -> switchToDefault(error)
                    else -> retryLater()
                }
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        }
    }

    private companion object {
        const val MIN_ROUND_MILLIS = 1_000L
        const val MAX_RETRY_COUNT = 5
        val RETRY_DELAY = 500.milliseconds
    }
}

// 無言の長さの指定は 10 秒で頭打ちになる認識サービスがあるので、聞き取り全体の長さのほうを指定する。
// Long で渡すと、認識サービスに読み取られず指定がないものとして扱われる
private val SEGMENTED_SESSION_MILLIS = 5.minutes.inWholeMilliseconds.toInt()

private fun createRecognizerIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.JAPAN.toLanguageTag())
    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
    .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS)
    .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, SEGMENTED_SESSION_MILLIS)

// 2 つめ以降の文の頭に空白を付ける認識サービスがある
private fun Bundle?.bestText(): String {
    val candidates = this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
    return candidates.firstOrNull().orEmpty().trim()
}
