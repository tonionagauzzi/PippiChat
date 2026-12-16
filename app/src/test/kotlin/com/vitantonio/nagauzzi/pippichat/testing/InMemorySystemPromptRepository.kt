package com.vitantonio.nagauzzi.pippichat.testing

import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import com.vitantonio.nagauzzi.pippichat.repository.SystemPromptRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class InMemorySystemPromptRepository(
    initial: String = DEFAULT_SYSTEM_PROMPT,
) : SystemPromptRepository {
    private val state = MutableStateFlow(initial)

    override val systemPrompt: StateFlow<String> = state

    override suspend fun save(prompt: String) {
        state.value = prompt
    }
}
