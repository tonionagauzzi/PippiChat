package com.vitantonio.nagauzzi.pippichat.data.repository.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

internal class TextToSpeechPlayerRepository(
    context: Context,
) : SpeechPlayerRepository {
    private var isInitialized = false
    private var isInForeground = true

    // 初期化が済む前の speak は音が出ないまま失敗するので、最初の 1 通を読み飛ばさないよう取っておく
    private var pendingText: String? = null

    private val textToSpeech = TextToSpeech(context, ::onInit)

    override fun speak(text: String) {
        // 返事を待つ間に裏に回っていたら、ほかのアプリを使っている最中に突然声が出てしまう
        if (!isInForeground) return
        if (!isInitialized) {
            pendingText = text
            return
        }
        // 日本語の声がないまま渡すと、ほかの言語の声で読まれることがある
        if (textToSpeech.setLanguage(Locale.JAPANESE) >= TextToSpeech.LANG_AVAILABLE) {
            textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
        }
    }

    override fun stop() {
        pendingText = null
        textToSpeech.stop()
    }

    override fun onForeground() {
        isInForeground = true
    }

    override fun onBackground() {
        isInForeground = false
        stop()
    }

    // 失敗のときは TextToSpeech のコンストラクターの中から呼ばれることがあり、textToSpeech にはまだ触れない
    private fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        isInitialized = true
        pendingText?.let(::speak)
        pendingText = null
    }
}
