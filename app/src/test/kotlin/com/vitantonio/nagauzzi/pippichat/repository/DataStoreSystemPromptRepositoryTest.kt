package com.vitantonio.nagauzzi.pippichat.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class DataStoreSystemPromptRepositoryTest {
    @TempDir
    lateinit var temporaryFolder: File

    @Test
    @DisplayName("何も保存していないとき、プロンプトを読めば既定のプロンプトになる")
    fun returnsDefaultPromptWhenNothingIsSaved() = runTest {
        // Given
        val repository = createRepository(temporaryFolder)

        // When
        val prompt = repository.systemPrompt.first()

        // Then
        assertEquals(DEFAULT_SYSTEM_PROMPT, prompt)
    }

    @Test
    @DisplayName("プロンプトを保存すれば、保存した文を読み出せる")
    fun returnsSavedPrompt() = runTest {
        // Given
        val repository = createRepository(temporaryFolder)

        // When
        repository.save("あたらしい プロンプト")

        // Then
        assertEquals("あたらしい プロンプト", repository.systemPrompt.first())
    }

    @Test
    @DisplayName("保存済みのとき、別のプロンプトを保存すれば新しい文に置き換わる")
    fun replacesSavedPromptWithNewOne() = runTest {
        // Given
        val repository = createRepository(temporaryFolder)
        repository.save("いちばんめ")

        // When
        repository.save("にばんめ")

        // Then
        assertEquals("にばんめ", repository.systemPrompt.first())
    }
}

private fun TestScope.createRepository(folder: File): DataStoreSystemPromptRepository {
    val file = File(folder, "settings.preferences_pb")
    val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
    return DataStoreSystemPromptRepository(dataStore)
}
