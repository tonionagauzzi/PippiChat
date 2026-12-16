package com.vitantonio.nagauzzi.pippichat

import com.vitantonio.nagauzzi.pippichat.ai.FakePippiAi
import com.vitantonio.nagauzzi.pippichat.ai.PippiAi
import com.vitantonio.nagauzzi.pippichat.repository.ChatRepository
import com.vitantonio.nagauzzi.pippichat.repository.InMemoryChatRepository
import java.time.Clock

class AppContainer {
    val chatRepository: ChatRepository = InMemoryChatRepository()
    val pippiAi: PippiAi = FakePippiAi()
    val clock: Clock = Clock.systemDefaultZone()
}
