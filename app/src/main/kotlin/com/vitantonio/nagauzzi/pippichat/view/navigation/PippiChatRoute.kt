package com.vitantonio.nagauzzi.pippichat.view.navigation

sealed interface PippiChatRoute {
    data object Chat : PippiChatRoute

    data object Settings : PippiChatRoute
}
