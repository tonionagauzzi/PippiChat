package com.vitantonio.nagauzzi.pippichat

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.FirebaseGeminiClient
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.GeminiPippiAi
import com.vitantonio.nagauzzi.pippichat.data.datasource.ai.PippiAi
import com.vitantonio.nagauzzi.pippichat.data.datasource.database.PippiChatDatabase
import com.vitantonio.nagauzzi.pippichat.data.datasource.speech.SpeechPlayer
import com.vitantonio.nagauzzi.pippichat.data.datasource.speech.SpeechRecognizerVoiceInput
import com.vitantonio.nagauzzi.pippichat.data.datasource.speech.TextToSpeechPlayer
import com.vitantonio.nagauzzi.pippichat.data.datasource.speech.VoiceInput
import com.vitantonio.nagauzzi.pippichat.data.repository.chat.ChatRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.chat.RoomChatRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.DataStoreSystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.data.repository.systemprompt.SystemPromptRepository
import java.time.Clock

internal class AppContainer(
    context: Context,
) {
    private val database: PippiChatDatabase =
        Room.databaseBuilder<PippiChatDatabase>(context, "pippi_chat.db").build()

    val chatRepository: ChatRepository = RoomChatRepository(database.chatMessageDao())
    val systemPromptRepository: SystemPromptRepository = DataStoreSystemPromptRepository(
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("settings") })
    )
    val pippiAi: PippiAi = GeminiPippiAi(FirebaseGeminiClient())
    val speechPlayer: SpeechPlayer = TextToSpeechPlayer(context)
    val voiceInput: VoiceInput = SpeechRecognizerVoiceInput(context)
    val clock: Clock = Clock.systemDefaultZone()
}
