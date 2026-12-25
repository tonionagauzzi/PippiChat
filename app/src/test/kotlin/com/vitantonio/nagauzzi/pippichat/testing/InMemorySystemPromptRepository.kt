package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.SystemPromptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class InMemorySystemPromptRepository : SystemPromptRepository {
    private val state = MutableStateFlow(DEFAULT_SYSTEM_PROMPT)

    override val systemPrompt: StateFlow<String> = state

    override suspend fun save(prompt: String) {
        state.value = prompt
    }
}
