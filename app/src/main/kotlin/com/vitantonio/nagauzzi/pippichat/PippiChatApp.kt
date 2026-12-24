package com.vitantonio.nagauzzi.pippichat

import android.app.Application
import com.google.firebase.Firebase
import com.google.firebase.appcheck.appCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.initialize

internal class PippiChatApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Firebase.initialize(context = this)
        // Play ストアで配らず Play Integrity が使えないので、リリースビルドでもデバッグ用のプロバイダーを使う
        Firebase.appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        container = AppContainer(this)
    }
}
