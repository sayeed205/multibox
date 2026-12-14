package com.hitarashi.multibox.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.hitarashi.multibox.shared.MultiboxSharedRoot
import com.hitarashi.multibox.shared.di.sharedFoundationModules
import org.koin.core.context.startKoin

fun main() {
    startKoin {
        modules(sharedFoundationModules())
    }
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Multibox"
        ) {
            MultiboxSharedRoot()
        }
    }
}
