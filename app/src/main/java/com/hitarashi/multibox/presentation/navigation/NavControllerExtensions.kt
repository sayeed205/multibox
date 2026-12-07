package com.hitarashi.multibox.presentation.navigation

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph
import androidx.navigation.NavOptionsBuilder

private fun NavController.isReadyForNavigation(): Boolean {
    return runCatching {
        currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true
    }.getOrDefault(false)
}

fun NavController.navigateSafely(route: String): Boolean {
    if (!isReadyForNavigation()) return false
    navigate(route) {
        launchSingleTop = true
    }
    return true
}

fun NavController.navigateSafely(
    route: String,
    builder: NavOptionsBuilder.() -> Unit
): Boolean {
    if (!isReadyForNavigation()) return false
    navigate(route) {
        launchSingleTop = true
        builder()
    }
    return true
}

fun NavController.navigateSafelyReplacing(
    route: String,
    patternToPop: String,
    builder: NavOptionsBuilder.() -> Unit = {}
): Boolean {
    if (!isReadyForNavigation()) return false
    navigate(route) {
        launchSingleTop = false
        popUpTo(patternToPop) {
            inclusive = true
        }
        builder()
    }
    return true
}

/**
 * Replaces the active root stack cleanly so top-level tabs and experience homes stay
 * peer roots (avoiding in-app predictive-back pops between bottom-bar tabs) while
 * optionally preserving per-tab state.
 */
fun NavController.navigateToRootSafely(
    route: String,
    saveAndRestoreState: Boolean = true
): Boolean {
    if (currentDestination?.route?.substringBefore('?') == route.substringBefore('?') &&
        !route.contains('?') &&
        currentBackStack.value.count { entry -> entry.destination !is NavGraph } <= 1
    ) {
        return true
    }
    val rootDestinationId = runCatching {
        currentBackStack.value
            .firstOrNull { entry -> entry.destination !is NavGraph }
            ?.destination
            ?.id
            ?: graph.startDestinationId
    }.getOrNull() ?: return false

    navigate(route) {
        popUpTo(rootDestinationId) {
            inclusive = true
            saveState = saveAndRestoreState
        }
        launchSingleTop = true
        restoreState = saveAndRestoreState
    }
    return true
}

fun NavController.navigateToTopLevelSafely(route: String): Boolean =
    navigateToRootSafely(route, saveAndRestoreState = true)
