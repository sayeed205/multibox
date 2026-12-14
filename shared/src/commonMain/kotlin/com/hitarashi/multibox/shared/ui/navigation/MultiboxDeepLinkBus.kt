package com.hitarashi.multibox.shared.ui.navigation

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Coordinates external platform deep-link and notification intents into [MultiboxSharedRoot].
 */
object MultiboxDeepLinkBus {
    sealed interface Command {
        data class Navigate(val key: MultiboxNavKey) : Command
        data object ExpandPlayer : Command
    }

    private val _commands = MutableSharedFlow<Command>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val commands: SharedFlow<Command> = _commands.asSharedFlow()

    fun emit(command: Command) {
        _commands.tryEmit(command)
    }
}
