package com.vitantonio.nagauzzi.pippichat.data.repository.speech

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSpeechRecognizer
import org.robolectric.util.ReflectionHelpers
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class SpeechRecognizerVoiceInputRepositoryTest {
    @Test
    fun `端末内の認識も通常の認識も使えないとき、使えるかを確かめれば使えないと分かる`() {
        // Given
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        val voiceInputRepository = createVoiceInputRepository()

        // When
        val isAvailable = voiceInputRepository.isAvailable.value

        // Then
        assertFalse(isAvailable)
    }

    @Test
    fun `端末内の認識だけが使えるとき、聞き取りを始めれば端末内の認識器を使う`() {
        // Given
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        val voiceInputRepository = createVoiceInputRepository()
        assertTrue(voiceInputRepository.isAvailable.value)

        // When
        startListening(voiceInputRepository)

        // Then
        assertTrue(usesOnDeviceRecognizer())
    }

    @Test
    fun `端末内の認識も通常の認識も使えるとき、聞き取りを始めれば端末内の認識器を使う`() {
        // Given
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        installRecognitionService()

        // When
        startListening()

        // Then
        assertTrue(usesOnDeviceRecognizer())
    }

    @Test
    fun `通常の認識だけが使えるとき、聞き取りを始めれば通常の認識器を使う`() {
        // Given
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(false)
        installRecognitionService()
        val voiceInputRepository = createVoiceInputRepository()
        assertTrue(voiceInputRepository.isAvailable.value)

        // When
        startListening(voiceInputRepository)

        // Then
        assertFalse(usesOnDeviceRecognizer())
    }

    @Test
    fun `端末内の認識が日本語に対応していないとき、通常の認識器で聞き取りが続き、次からは初めから通常の認識器を使う`() {
        // Given
        installRecognitionService()
        val voiceInputRepository = createVoiceInputRepository()
        val listening = startListening(voiceInputRepository)
        val onDeviceRecognizer = lastRecognizer()

        // When
        onDeviceRecognizer.triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)

        // Then
        assertTrue(onDeviceRecognizer.isDestroyed)
        assertFalse(usesOnDeviceRecognizer())
        assertTrue(listening.job.isActive)
        listening.job.cancel()
        startListening(voiceInputRepository)
        assertFalse(usesOnDeviceRecognizer())
    }

    @Test
    fun `端末内の認識だけが使えるとき、日本語に対応していないと分かれば、聞き取りを終えて使えない扱いになる`() {
        // Given
        val voiceInputRepository = createVoiceInputRepository()
        val listening = startListening(voiceInputRepository)
        assertTrue(voiceInputRepository.isAvailable.value)

        // When
        lastRecognizer().triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)

        // Then
        assertTrue(listening.job.isCompleted)
        assertTrue(lastRecognizer().isDestroyed)
        assertFalse(voiceInputRepository.isAvailable.value)
    }

    @Test
    fun `端末内に日本語のデータがないとき、ダウンロードを頼んで通常の認識器で続け、次はまた端末内の認識器を使う`() {
        // Given
        installRecognitionService()
        val voiceInputRepository = createVoiceInputRepository()
        val listening = startListening(voiceInputRepository)
        val onDeviceRecognizer = lastRecognizer()

        // When
        onDeviceRecognizer.triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)

        // Then
        val downloadIntent = onDeviceRecognizer.latestModelDownloadIntent
        assertEquals("ja-JP", downloadIntent?.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertFalse(usesOnDeviceRecognizer())
        assertTrue(listening.job.isActive)
        listening.job.cancel()
        startListening(voiceInputRepository)
        assertTrue(usesOnDeviceRecognizer())
    }

    @Test
    fun `通常の認識が使えないとき、端末内に日本語のデータがなければ、ダウンロードを頼んで聞き取りを終える`() {
        // Given
        val listening = startListening()

        // When
        lastRecognizer().triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE)

        // Then
        assertNotNull(lastRecognizer().latestModelDownloadIntent)
        assertTrue(listening.job.isCompleted)
    }

    @Test
    fun `聞き取りを始めれば、日本語で、途中経過を出しながら長く続けるように頼む`() {
        // When
        startListening()

        // Then
        val intent = lastIntent()
        assertEquals("ja-JP", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false))
        val lengthKey = intent.getStringExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION)
        assertEquals(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, lengthKey)
        assertEquals(300_000, intent.getIntExtra(lengthKey, 0))
    }

    @Test
    fun `聞き取っているとき、途中経過と区切りの結果が届けば、つながった文が渡される`() {
        // Given
        val listening = startListening()
        val recognizer = lastRecognizer()

        // When
        recognizer.triggerOnPartialResults(resultsOf("公園"))
        recognizer.triggerOnSegmentResults(resultsOf("公園に行った", "公園に言った"))
        recognizer.triggerOnPartialResults(resultsOf(" ブランコ"))
        recognizer.triggerOnSegmentResults(resultsOf(" ブランコした"))

        // Then
        assertEquals(
            listOf("公園", "公園に行った", "公園に行ったブランコ", "公園に行ったブランコした"),
            listening.texts
        )
        assertTrue(listening.job.isActive)
    }

    @Test
    fun `1回分の聞き取りが結果つきで終わったとき、同じ認識器で始め直し、次の文が後ろにつながる`() {
        // Given
        val listening = startListening()
        val recognizer = lastRecognizer()
        val firstIntent = lastIntent()
        waitFor(ROUND)

        // When
        recognizer.triggerOnResults(resultsOf("公園に行った"))
        recognizer.triggerOnResults(resultsOf("ブランコした"))

        // Then
        assertSame(recognizer, lastRecognizer())
        assertNotSame(firstIntent, lastIntent())
        assertEquals(listOf("公園に行った", "公園に行ったブランコした"), listening.texts)
        assertTrue(listening.job.isActive)
    }

    @Test
    fun `無言のまま1回分の聞き取りが終わることが続いても、始め直して聞き取りが続く`() {
        // Given
        val listening = startListening()
        val recognizer = lastRecognizer()

        // When
        repeat(20) {
            waitFor(ROUND)
            val previousIntent = lastIntent()
            recognizer.triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
            assertNotSame(previousIntent, lastIntent())
            waitFor(ROUND)
            recognizer.triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        }

        // Then
        assertSame(recognizer, lastRecognizer())
        assertTrue(listening.job.isActive)
    }

    @Test
    fun `区切りながらの聞き取りが時間切れで終わったとき、始め直して聞き取りが続く`() {
        // Given
        val listening = startListening()
        val firstIntent = lastIntent()
        waitFor(ROUND)

        // When
        lastRecognizer().triggerOnEndOfSegmentedSession()

        // Then
        assertNotSame(firstIntent, lastIntent())
        assertTrue(listening.job.isActive)
    }

    @Test
    fun `途中経過だけが届いているとき、確定しないまま終わっても、その文が残って次の文が後ろにつながる`() {
        // Given
        val listening = startListening()
        waitFor(ROUND)
        lastRecognizer().triggerOnPartialResults(resultsOf("公園"))

        // When
        lastRecognizer().triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
        lastRecognizer().triggerOnPartialResults(resultsOf("行った"))

        // Then
        assertEquals(listOf("公園", "公園行った"), listening.texts)
    }

    @Test
    fun `一時的なエラーが続けて届いたとき、少し待てば新しい認識器で始め直し、聞き取りが続く`() {
        // Given
        val listening = startListening()
        val recognizer = lastRecognizer()

        // When
        recognizer.triggerOnError(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)
        recognizer.triggerOnError(SpeechRecognizer.ERROR_CLIENT)
        assertTrue(recognizer.isDestroyed)
        waitFor(RETRY_WAIT)

        // Then
        assertNotSame(recognizer, lastRecognizer())
        lastRecognizer().triggerOnPartialResults(resultsOf("公園"))
        assertEquals(listOf("公園"), listening.texts)
        assertTrue(listening.job.isActive)
    }

    @Test
    fun `通常の認識器に替わったとき、捨てた認識器から遅れて通知が届いても、無視して聞き取りが続く`() {
        // Given
        installRecognitionService()
        val listening = startListening()
        val discardedRecognizer = lastRecognizer()
        discardedRecognizer.triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)
        val recognizer = lastRecognizer()

        // When
        discardedRecognizer.triggerOnPartialResults(resultsOf("公園"))
        discardedRecognizer.triggerOnError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED)

        // Then
        assertEquals(emptyList<String>(), listening.texts)
        assertSame(recognizer, lastRecognizer())
        assertFalse(recognizer.isDestroyed)
        assertTrue(listening.job.isActive)
    }

    @Test
    fun `始め直しを待っているとき、捨てた認識器から遅れて通知が届いても、その認識器では始め直さない`() {
        // Given
        val listening = startListening()
        val discardedRecognizer = lastRecognizer()
        val firstIntent = lastIntent()
        waitFor(ROUND)
        discardedRecognizer.triggerOnError(SpeechRecognizer.ERROR_SERVER_DISCONNECTED)

        // When
        discardedRecognizer.triggerOnResults(resultsOf("公園"))

        // Then
        assertEquals(emptyList<String>(), listening.texts)
        assertSame(firstIntent, discardedRecognizer.lastRecognizerIntent)
        waitFor(RETRY_WAIT)
        assertNotSame(discardedRecognizer, lastRecognizer())
        assertTrue(listening.job.isActive)
    }

    @Test
    fun `始めた直後に終わることが続いたとき、5回始め直しても直らなければ聞き取りを終える`() {
        // Given
        val listening = startListening()

        // When
        repeat(5) {
            lastRecognizer().triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)
            waitFor(RETRY_WAIT)
            assertTrue(listening.job.isActive)
        }
        lastRecognizer().triggerOnError(SpeechRecognizer.ERROR_NO_MATCH)

        // Then
        assertTrue(listening.job.isCompleted)
        assertTrue(lastRecognizer().isDestroyed)
    }

    @Test
    fun `聞き取っているとき、マイクの権限がないと分かれば、始め直さずに終える`() {
        // Given
        val listening = startListening()

        // When
        lastRecognizer().triggerOnError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)

        // Then
        assertTrue(listening.job.isCompleted)
        assertTrue(lastRecognizer().isDestroyed)
    }

    @Test
    fun `聞き取っているとき、キャンセルすれば認識の後始末が済み、遅れて届いた結果は無視される`() {
        // Given
        val listening = startListening()
        val recognizer = lastRecognizer()

        // When
        listening.job.cancel()
        recognizer.triggerOnPartialResults(resultsOf("公園に行った"))

        // Then
        assertEquals(emptyList<String>(), listening.texts)
        assertTrue(recognizer.isDestroyed)
    }

    @Test
    fun `始め直しを待っているとき、キャンセルすれば始め直さない`() {
        // Given
        val listening = startListening()
        val recognizer = lastRecognizer()
        recognizer.triggerOnError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)

        // When
        listening.job.cancel()
        waitFor(RETRY_WAIT)

        // Then
        assertSame(recognizer, lastRecognizer())
        assertTrue(recognizer.isDestroyed)
    }
}

private val ROUND = Duration.ofSeconds(5)
private val RETRY_WAIT = Duration.ofMillis(500)

private class Listening(
    val texts: List<String>,
    val job: Job,
)

private fun createVoiceInputRepository() = SpeechRecognizerVoiceInputRepository(RuntimeEnvironment.getApplication())

private fun installRecognitionService() {
    val packageManager = shadowOf(RuntimeEnvironment.getApplication().packageManager)
    val service = ComponentName("com.example.recognition", "com.example.recognition.Service")
    packageManager.addServiceIfNotPresent(service)
    packageManager.addIntentFilterForService(service, IntentFilter(RecognitionService.SERVICE_INTERFACE))
}

private fun startListening(voiceInputRepository: VoiceInputRepository = createVoiceInputRepository()): Listening {
    val texts = mutableListOf<String>()
    val job = CoroutineScope(Dispatchers.Main.immediate).launch { voiceInputRepository.listen().toList(texts) }
    shadowOf(Looper.getMainLooper()).idle()
    return Listening(texts, job)
}

private fun waitFor(duration: Duration) = shadowOf(Looper.getMainLooper()).idleFor(duration)

private fun lastRecognizer(): ShadowSpeechRecognizer = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())

// 端末内の認識器かどうかを調べる公開の方法がない
private fun usesOnDeviceRecognizer(): Boolean =
    ReflectionHelpers.getField(ShadowSpeechRecognizer.getLatestSpeechRecognizer(), "mOnDevice")

private fun lastIntent(): Intent = lastRecognizer().lastRecognizerIntent

private fun resultsOf(vararg texts: String) = Bundle().apply {
    putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, arrayListOf(*texts))
}
