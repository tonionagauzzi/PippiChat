package com.vitantonio.nagauzzi.pippichat.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.vitantonio.nagauzzi.pippichat.ai.DEFAULT_SYSTEM_PROMPT
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class DataStoreSystemPromptRepository(
    private val dataStore: DataStore<Preferences>,
) : SystemPromptRepository {
    override val systemPrompt: Flow<String> =
        dataStore.data.map { preferences -> preferences[SYSTEM_PROMPT_KEY] ?: DEFAULT_SYSTEM_PROMPT }

    override suspend fun save(prompt: String) {
        dataStore.edit { preferences -> preferences[SYSTEM_PROMPT_KEY] = prompt }
    }

    private companion object {
        val SYSTEM_PROMPT_KEY = stringPreferencesKey("system_prompt")
    }
}
