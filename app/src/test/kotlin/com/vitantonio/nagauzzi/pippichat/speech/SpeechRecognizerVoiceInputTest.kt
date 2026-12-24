package com.vitantonio.nagauzzi.pippichat.speech

import android.content.ComponentName
import android.content.IntentFilter
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSpeechRecognizer

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SpeechRecognizerVoiceInputTest {
    @Test
    fun `音声認識のサービスがないとき、使えるかを確かめれば使えないと分かる`() {
        // Given
        val voiceInput = createVoiceInput()

        // When
        val isAvailable = voiceInput.isAvailable

        // Then
        assertFalse(isAvailable)
    }

    @Test
    fun `音声認識のサービスがあるとき、使えるかを確かめれば使えると分かる`() {
        // Given
        installRecognitionService()
        val voiceInput = createVoiceInput()

        // When
        val isAvailable = voiceInput.isAvailable

        // Then
        assertTrue(isAvailable)
    }

    @Test
    fun `日本語で聞き取っているとき、結果が届けば最初の候補が返り、認識の後始末が済む`() {
        // Given
        val heard = startListening()
        val recognizer = lastRecognizer()
        assertEquals("ja-JP", recognizer.lastRecognizerIntent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))

        // When
        recognizer.triggerOnResults(resultsOf("公園に行った", "公園に言った"))

        // Then
        assertEquals("公園に行った", heard.getCompleted())
        assertTrue(recognizer.isDestroyed)
    }

    @Test
    fun `聞き取っているとき、候補のない結果が届けば文なしで終わる`() {
        // Given
        val heard = startListening()

        // When
        lastRecognizer().triggerOnResults(Bundle())

        // Then
        assertNull(heard.getCompleted())
    }

    @Test
    fun `聞き取っているとき、エラーが続けて届いても例外にならず文なしで終わる`() {
        // Given
        val heard = startListening()
        val recognizer = lastRecognizer()

        // When
        recognizer.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        recognizer.triggerOnError(SpeechRecognizer.ERROR_CLIENT)

        // Then
        assertNull(heard.getCompleted())
        assertTrue(recognizer.isDestroyed)
    }

    @Test
    fun `聞き取っているとき、キャンセルすれば認識の後始末が済み、遅れて届いた結果は無視される`() {
        // Given
        val heard = startListening()
        val recognizer = lastRecognizer()

        // When
        heard.cancel()
        recognizer.triggerOnResults(resultsOf("公園に行った"))

        // Then
        assertTrue(heard.isCancelled)
        assertTrue(recognizer.isDestroyed)
    }
}

private fun createVoiceInput() = SpeechRecognizerVoiceInput(RuntimeEnvironment.getApplication())

private fun installRecognitionService() {
    val packageManager = shadowOf(RuntimeEnvironment.getApplication().packageManager)
    val service = ComponentName("com.example.recognition", "com.example.recognition.Service")
    packageManager.addServiceIfNotPresent(service)
    packageManager.addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
}

private fun startListening(): Deferred<String?> {
    val heard = CoroutineScope(Dispatchers.Unconfined).async { createVoiceInput().listen() }
    shadowOf(Looper.getMainLooper()).idle()
    return heard
}

private fun lastRecognizer(): ShadowSpeechRecognizer = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())

private fun resultsOf(vararg texts: String) = Bundle().apply {
    putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(*texts))
}
