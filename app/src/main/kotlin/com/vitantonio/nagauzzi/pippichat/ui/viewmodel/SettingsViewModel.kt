package com.vitantonio.nagauzzi.pippichat.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.SystemPromptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class SettingsViewModel(
    private val repository: SystemPromptRepository,
) : ViewModel() {
    private val state = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = repository.systemPrompt.first()
            state.update { it.copy(draft = saved, savedPrompt = saved) }
        }
    }

    fun onDraftChange(text: String) {
        // 読み込みの前に打った文字は、読み込んだプロンプトで上書きされて消えてしまうので受け付けない
        if (!state.value.isLoaded) return
        state.update { it.copy(draft = text, showsSaved = false) }
    }

    fun save() {
        if (!state.value.canSave) return
        val prompt = state.value.draft
        state.update { it.copy(isSaving = true, showsSaved = false) }
        viewModelScope.launch {
            repository.save(prompt)
            state.update { it.copy(savedPrompt = prompt, isSaving = false, showsSaved = it.draft == prompt) }
        }
    }
}
