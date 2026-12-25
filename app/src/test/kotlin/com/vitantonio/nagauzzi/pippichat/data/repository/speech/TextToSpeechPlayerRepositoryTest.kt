package com.vitantonio.nagauzzi.pippichat.data.repository.speech

import android.speech.tts.TextToSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class TextToSpeechPlayerRepositoryTest {
    @Before
    fun setUp() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.JAPANESE)
    }

    @Test
    fun `読み上げているとき、アプリが裏に回れば読み上げが止まる`() {
        // Given
        val speechPlayerRepository = createSpeechPlayerRepository()
        val engine = lastEngine()
        completeInitialization(engine)
        speechPlayerRepository.speak("公園だね")
        assertFalse(engine.isStopped)

        // When
        speechPlayerRepository.onBackground()

        // Then
        assertTrue(engine.isStopped)
    }

    @Test
    fun `アプリが裏に回っているとき、読み上げを求めても読み上げず、前面に戻れば次に求めた文だけを読み上げる`() {
        // Given
        val speechPlayerRepository = createSpeechPlayerRepository()
        val engine = lastEngine()
        completeInitialization(engine)
        speechPlayerRepository.onBackground()

        // When
        speechPlayerRepository.speak("一だね")

        // Then
        assertEquals(emptyList<String>(), engine.spokenTextList)

        // When
        speechPlayerRepository.onForeground()
        speechPlayerRepository.speak("二だね")

        // Then
        assertEquals(listOf("二だね"), engine.spokenTextList)
    }

    @Test
    fun `初期化を待つ間に読み上げを求めたとき、アプリが裏に回れば前面に戻って初期化が済んでも読み上げない`() {
        // Given
        val speechPlayerRepository = createSpeechPlayerRepository()
        val engine = lastEngine()
        speechPlayerRepository.speak("一だね")

        // When
        speechPlayerRepository.onBackground()
        speechPlayerRepository.speak("二だね")
        speechPlayerRepository.onForeground()
        completeInitialization(engine)

        // Then
        assertEquals(emptyList<String>(), engine.spokenTextList)
    }
}

private fun createSpeechPlayerRepository() = TextToSpeechPlayerRepository(RuntimeEnvironment.getApplication())

private fun lastEngine(): ShadowTextToSpeech = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())

private fun completeInitialization(engine: ShadowTextToSpeech) {
    engine.onInitListener.onInit(TextToSpeech.SUCCESS)
}
