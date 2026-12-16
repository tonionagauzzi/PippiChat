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

    private fun TestScope.createRepository(): DataStoreSystemPromptRepository {
        val file = File(temporaryFolder.root, "settings.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file })
        return DataStoreSystemPromptRepository(dataStore)
    }

    @Test
    fun defaultPromptIsUsedBeforeSaving() = runTest {
        val repository = createRepository()

        assertEquals(DEFAULT_SYSTEM_PROMPT, repository.systemPrompt.first())
    }

    @Test
    fun savedPromptCanBeReadBack() = runTest {
        val repository = createRepository()

        repository.save("あたらしい プロンプト")

        assertEquals("あたらしい プロンプト", repository.systemPrompt.first())
    }

    @Test
    fun laterSaveReplacesEarlierOne() = runTest {
        val repository = createRepository()

        repository.save("いちばんめ")
        repository.save("にばんめ")

        assertEquals("にばんめ", repository.systemPrompt.first())
    }
}
