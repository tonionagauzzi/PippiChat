@file:OptIn(ExperimentalCoroutinesApi::class)

package com.vitantonio.nagauzzi.pippichat.ui.viewmodel

import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.SystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.InMemorySystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.testing.MainDispatcherExtension
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@ExtendWith(MainDispatcherExtension::class)
class SettingsViewModelTest {
    private val repository = InMemorySystemPromptRepository()

    @Test
    @DisplayName("保存済みのプロンプトがあるとき、設定を開けばその文が下書きになる")
    fun showsSavedPromptAsDraft() = runTest {
        // Given
        repository.save("ほぞんずみ")

        // When
        val viewModel = createViewModel(repository)

        // Then
        val state = viewModel.uiState.value
        assertEquals("ほぞんずみ", state.draft)
        assertTrue(state.isLoaded)
        assertFalse(state.canSave)
        assertFalse(state.showsSaved)
    }

    @Test
    @DisplayName("保存済みのプロンプトがないとき、設定を開けば既定のプロンプトが下書きになる")
    fun showsDefaultPromptAsDraftWhenNothingIsSaved() = runTest {
        // When
        val viewModel = createViewModel(repository)

        // Then
        assertEquals(DEFAULT_SYSTEM_PROMPT, viewModel.uiState.value.draft)
    }

    @Test
    @DisplayName("設定を開いているとき、下書きを書き換えても保存するまでプロンプトは変わらない")
    fun keepsPromptUnchangedUntilDraftIsSaved() = runTest {
        // Given
        val viewModel = createViewModel(repository)

        // When
        viewModel.onDraftChange("かきかえた")
        runCurrent()

        // Then
        assertEquals("かきかえた", viewModel.uiState.value.draft)
        assertTrue(viewModel.uiState.value.canSave)
        assertEquals(DEFAULT_SYSTEM_PROMPT, repository.systemPrompt.first())
    }

    @Test
    @DisplayName("下書きを書き換えたとき、保存すればプロンプトが変わり保存済みの表示が出る")
    fun savesDraftAndShowsSavedMessage() = runTest {
        // Given
        val viewModel = createViewModel(repository)
        viewModel.onDraftChange("かきかえた")

        // When
        viewModel.save()
        runCurrent()

        // Then
        val state = viewModel.uiState.value
        assertEquals("かきかえた", repository.systemPrompt.first())
        assertTrue(state.showsSaved)
        assertFalse(state.isSaving)
        assertFalse(state.canSave)
    }

    @Test
    @DisplayName("保存済みの表示が出ているとき、下書きを書き換えれば表示が消えて再び保存できる")
    fun hidesSavedMessageWhenDraftIsEditedAgain() = runTest {
        // Given
        val viewModel = createViewModel(repository)
        viewModel.onDraftChange("かきかえた")
        viewModel.save()
        runCurrent()

        // When
        viewModel.onDraftChange("もういちど かきかえた")

        // Then
        assertFalse(viewModel.uiState.value.showsSaved)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    @DisplayName("下書きを書き換えたとき、元の文に戻せば保存できなくなる")
    fun disablesSaveWhenDraftReturnsToOriginal() = runTest {
        // Given
        val viewModel = createViewModel(repository)
        viewModel.onDraftChange("かきかえた")

        // When
        viewModel.onDraftChange(DEFAULT_SYSTEM_PROMPT)

        // Then
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    @DisplayName("下書きが空白だけのとき、保存してもプロンプトは変わらない")
    fun doesNotSaveBlankDraft() = runTest {
        // Given
        val viewModel = createViewModel(repository)
        viewModel.onDraftChange("  \n")

        // When
        viewModel.save()
        runCurrent()

        // Then
        assertFalse(viewModel.uiState.value.canSave)
        assertEquals(DEFAULT_SYSTEM_PROMPT, repository.systemPrompt.first())
    }

    @Test
    @DisplayName("保存中のとき、もう一度保存しても保存は1回だけになる")
    fun savesOnlyOnceWhileSaving() = runTest {
        // Given
        val slow = SlowSystemPromptRepository()
        val viewModel = createViewModel(slow)
        viewModel.onDraftChange("かきかえた")

        // When
        viewModel.save()
        runCurrent()

        // Then
        assertTrue(viewModel.uiState.value.isSaving)
        assertFalse(viewModel.uiState.value.canSave)

        // When
        viewModel.save()
        runCurrent()

        // Then
        assertEquals(1, slow.saveCount)

        // When
        slow.finishSaving()
        runCurrent()

        // Then
        assertFalse(viewModel.uiState.value.isSaving)
        assertTrue(viewModel.uiState.value.showsSaved)
    }

    @Test
    @DisplayName("設定の読み込みが終わっていないとき、下書きを書き換えても無視される")
    fun ignoresDraftChangeBeforePromptIsLoaded() = runTest {
        // Given
        repository.save("ほぞんずみ")
        val viewModel = SettingsViewModel(repository)

        // When
        viewModel.onDraftChange("はやすぎる へんしゅう")
        runCurrent()

        // Then
        assertEquals("ほぞんずみ", viewModel.uiState.value.draft)
    }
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

private fun TestScope.createViewModel(repository: SystemPromptRepository): SettingsViewModel {
    val viewModel = SettingsViewModel(repository)
    runCurrent()
    return viewModel
}
