package com.hitarashi.multibox.shared.ui.navigation

/**
 * Coordinates overlapping back handlers between the player sheet and list-selection bars
 * synchronously without waiting on Flow collection.
 */
class PlayerSheetBackCoordinator {
    private var isPlayerSheetHandlingBack = false
    private val callbacks = mutableMapOf<Any, Pair<Boolean, (Boolean) -> Unit>>()

    fun updatePlayerSheetHandlingBack(handling: Boolean) {
        if (isPlayerSheetHandlingBack == handling) return
        isPlayerSheetHandlingBack = handling
        callbacks.values.forEach { (enabled, applyEnabled) ->
            applyEnabled(enabled && !handling)
        }
    }

    fun register(key: Any, enabled: Boolean, applyEnabled: (Boolean) -> Unit) {
        callbacks[key] = enabled to applyEnabled
        applyEnabled(enabled && !isPlayerSheetHandlingBack)
    }

    fun unregister(key: Any) {
        callbacks.remove(key)
    }
}
