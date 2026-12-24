package com.vitantonio.nagauzzi.pippichat.repository

import kotlinx.coroutines.flow.Flow

internal interface SystemPromptRepository {
    val systemPrompt: Flow<String>

    suspend fun save(prompt: String)
}
