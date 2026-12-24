package com.vitantonio.nagauzzi.pippichat.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreSystemPromptRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `何も保存していないとき、プロンプトを読めば既定のプロンプトになる`() = runTest {
        // Given
        val repository = createRepository(temporaryFolder.root)

        // When
        val prompt = repository.systemPrompt.first()

        // Then
        assertEquals(DEFAULT_SYSTEM_PROMPT, prompt)
    }

    @Test
    fun `プロンプトを保存すれば、保存した文を読み出せる`() = runTest {
        // Given
        val repository = createRepository(temporaryFolder.root)

        // When
        repository.save("あたらしい プロンプト")

        // Then
        assertEquals("あたらしい プロンプト", repository.systemPrompt.first())
    }

    @Test
    fun `保存済みのとき、別のプロンプトを保存すれば新しい文に置き換わる`() = runTest {
        // Given
        val repository = createRepository(temporaryFolder.root)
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
