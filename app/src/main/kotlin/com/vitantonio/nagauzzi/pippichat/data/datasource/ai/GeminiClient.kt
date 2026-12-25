package com.vitantonio.nagauzzi.pippichat.data.datasource.ai

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.HarmBlockThreshold
import com.google.firebase.ai.type.HarmCategory
import com.google.firebase.ai.type.SafetySetting
import com.google.firebase.ai.type.content

internal fun interface GeminiClient {
    suspend fun generate(systemPrompt: String, contents: List<Content>): GenerateContentResponse
}

internal class FirebaseGeminiClient : GeminiClient {
    private var cachedModel: Pair<String, GenerativeModel>? = null

    override suspend fun generate(systemPrompt: String, contents: List<Content>): GenerateContentResponse =
        modelFor(systemPrompt).generateContent(contents)

    // system instruction はモデルを作るときにしか渡せないので、プロンプトが変わったときだけ作り直す
    @Synchronized
    private fun modelFor(systemPrompt: String): GenerativeModel {
        cachedModel?.let { if (it.first == systemPrompt) return it.second }
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = ReplyFormat.generationConfig,
            safetySettings = SAFETY_SETTINGS,
            systemInstruction = content { text(systemPrompt) }
        )
        cachedModel = systemPrompt to model
        return model
    }

    private companion object {
        const val MODEL_NAME = "gemini-3.5-flash-lite"

        val SAFETY_SETTINGS = listOf(
            HarmCategory.HARASSMENT,
            HarmCategory.HATE_SPEECH,
            HarmCategory.SEXUALLY_EXPLICIT,
            HarmCategory.DANGEROUS_CONTENT
        ).map { SafetySetting(it, HarmBlockThreshold.LOW_AND_ABOVE) }
    }
}
