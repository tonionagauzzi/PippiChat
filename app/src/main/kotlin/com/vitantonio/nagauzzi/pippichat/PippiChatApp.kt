package com.vitantonio.nagauzzi.pippichat

import android.app.Application

class PippiChatApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
