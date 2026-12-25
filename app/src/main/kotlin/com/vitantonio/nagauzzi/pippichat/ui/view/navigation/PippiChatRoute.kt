package com.vitantonio.nagauzzi.pippichat.ui.view.navigation

internal sealed interface PippiChatRoute {
    data object Chat : PippiChatRoute

    data object Settings : PippiChatRoute
}
