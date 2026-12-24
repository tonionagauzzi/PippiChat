package com.vitantonio.nagauzzi.pippichat.view.navigation

internal sealed interface PippiChatRoute {
    data object Chat : PippiChatRoute

    data object Settings : PippiChatRoute
}
