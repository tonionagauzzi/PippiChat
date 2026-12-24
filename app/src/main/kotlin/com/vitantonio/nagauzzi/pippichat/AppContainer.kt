package com.vitantonio.nagauzzi.pippichat

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room3.Room
import com.vitantonio.nagauzzi.pippichat.ai.FirebaseGeminiClient
import com.vitantonio.nagauzzi.pippichat.ai.GeminiPippiAi
import com.vitantonio.nagauzzi.pippichat.ai.PippiAi
import com.vitantonio.nagauzzi.pippichat.database.PippiChatDatabase
import com.vitantonio.nagauzzi.pippichat.repository.ChatRepository
import com.vitantonio.nagauzzi.pippichat.repository.DataStoreSystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.repository.RoomChatRepository
import com.vitantonio.nagauzzi.pippichat.repository.SystemPromptRepository
import com.vitantonio.nagauzzi.pippichat.speech.SpeechPlayer
import com.vitantonio.nagauzzi.pippichat.speech.SpeechRecognizerVoiceInput
import com.vitantonio.nagauzzi.pippichat.speech.TextToSpeechPlayer
import com.vitantonio.nagauzzi.pippichat.speech.VoiceInput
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
