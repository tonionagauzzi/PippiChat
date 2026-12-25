package com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt

import kotlinx.coroutines.flow.Flow

internal interface SystemPromptRepository {
    val systemPrompt: Flow<String>

    suspend fun save(prompt: String)
}
