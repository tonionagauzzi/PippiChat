package com.vitantonio.nagauzzi.pippichat.ui.viewmodel

internal data class SettingsUiState(
    val draft: String = "",
    val savedPrompt: String? = null,
    val isSaving: Boolean = false,
    val showsSaved: Boolean = false,
) {
    val isLoaded: Boolean get() = savedPrompt != null
    val canSave: Boolean get() = isLoaded && !isSaving && draft.isNotBlank() && draft != savedPrompt
}
