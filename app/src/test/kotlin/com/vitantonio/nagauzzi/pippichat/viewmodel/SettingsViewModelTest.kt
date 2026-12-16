package com.vitantonio.nagauzzi.pippichat.viewmodel

import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.repository.SystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.InMemorySystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = InMemorySystemPromptRepository()

    @Test
    fun draftStartsWithTheSavedPrompt() = runTest {
        repository.save("ほぞんずみ")

        val viewModel = SettingsViewModel(repository)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals("ほぞんずみ", state.draft)
        assertTrue(state.isLoaded)
        assertFalse(state.canSave)
        assertFalse(state.showsSaved)
    }

    @Test
    fun draftStartsWithTheDefaultPromptWhenNothingIsSaved() = runTest {
        val viewModel = SettingsViewModel(repository)
        runCurrent()

        assertEquals(DEFAULT_SYSTEM_PROMPT, viewModel.uiState.value.draft)
    }

    @Test
    fun editingDoesNotSaveUntilAsked() = runTest {
        val viewModel = SettingsViewModel(repository)
        runCurrent()

        viewModel.onDraftChange("かきかえた")
        runCurrent()

        assertEquals("かきかえた", viewModel.uiState.value.draft)
        assertTrue(viewModel.uiState.value.canSave)
        assertEquals(DEFAULT_SYSTEM_PROMPT, repository.systemPrompt.first())
    }

    @Test
    fun savingStoresTheDraftAndShowsItWasSaved() = runTest {
        val viewModel = SettingsViewModel(repository)
        runCurrent()
        viewModel.onDraftChange("かきかえた")

        viewModel.save()
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals("かきかえた", repository.systemPrompt.first())
        assertTrue(state.showsSaved)
        assertFalse(state.isSaving)
        assertFalse(state.canSave)
    }

    @Test
    fun editingAfterSavingHidesTheSavedMark() = runTest {
        val viewModel = SettingsViewModel(repository)
        runCurrent()
        viewModel.onDraftChange("かきかえた")
        viewModel.save()
        runCurrent()

        viewModel.onDraftChange("もういちど かきかえた")

        assertFalse(viewModel.uiState.value.showsSaved)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun unchangedDraftCannotBeSaved() = runTest {
        val viewModel = SettingsViewModel(repository)
        runCurrent()
        viewModel.onDraftChange("かきかえた")
        viewModel.onDraftChange(DEFAULT_SYSTEM_PROMPT)

        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun blankDraftCannotBeSaved() = runTest {
        val viewModel = SettingsViewModel(repository)
        runCurrent()

        viewModel.onDraftChange("  \n")
        viewModel.save()
        runCurrent()

        assertFalse(viewModel.uiState.value.canSave)
        assertEquals(DEFAULT_SYSTEM_PROMPT, repository.systemPrompt.first())
    }

    @Test
    fun cannotSaveAgainWhileSaving() = runTest {
        val slow = SlowSystemPromptRepository()
        val viewModel = SettingsViewModel(slow)
        runCurrent()
        viewModel.onDraftChange("かきかえた")

        viewModel.save()
        runCurrent()

        assertTrue(viewModel.uiState.value.isSaving)
        assertFalse(viewModel.uiState.value.canSave)
        viewModel.save()
        runCurrent()
        assertEquals(1, slow.saveCount)

        slow.finishSaving()
        runCurrent()
        assertFalse(viewModel.uiState.value.isSaving)
        assertTrue(viewModel.uiState.value.showsSaved)
    }

    @Test
    fun editsBeforeLoadingAreIgnored() = runTest {
        repository.save("ほぞんずみ")
        val viewModel = SettingsViewModel(repository)

        viewModel.onDraftChange("はやすぎる へんしゅう")
        runCurrent()

        assertEquals("ほぞんずみ", viewModel.uiState.value.draft)
    }

    private class SlowSystemPromptRepository : SystemPromptRepository {
        private val delegate = InMemorySystemPromptRepository()
        private val gate = CompletableDeferred<Unit>()
        var saveCount = 0
            private set

        override val systemPrompt: Flow<String> = delegate.systemPrompt

        override suspend fun save(prompt: String) {
            saveCount++
            gate.await()
            delegate.save(prompt)
        }

        fun finishSaving() {
            gate.complete(Unit)
        }
    }
}
