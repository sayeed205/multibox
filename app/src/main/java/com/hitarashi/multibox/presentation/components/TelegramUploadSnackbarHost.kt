package com.hitarashi.multibox.presentation.components

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator
import com.hitarashi.multibox.presentation.navigation.Screen
import com.hitarashi.multibox.presentation.navigation.navigateSafely

@Composable
fun TelegramUploadSnackbarHost(
    coordinator: TelegramChannelNotificationCoordinator,
    currentRoute: String?,
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val latestRoute by rememberUpdatedState(currentRoute)

    LaunchedEffect(coordinator) {
        coordinator.uploadUiEvents.collect { event ->
            if (latestRoute?.startsWith(Screen.VideoPlayer.route.substringBefore("{")) == true) {
                return@collect
            }
            val message = if (event.body.isNotBlank()) {
                "${event.title} · ${event.body}"
            } else {
                event.title
            }
            val targetRoute = when {
                event.seriesKey != null -> Screen.ReadingDetail.createRoute(event.seriesKey)
                event.titleKey != null -> Screen.VideoDetail.createRoute(event.titleKey, event.episodeKey)
                event.albumId != null -> Screen.AlbumDetail.createRoute(event.albumId)
                else -> null
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = if (targetRoute != null) "View" else null,
                withDismissAction = true,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed && targetRoute != null) {
                navController.navigateSafely(targetRoute)
            }
        }
    }

    MultiboxSnackbarHost(
        hostState = snackbarHostState,
        modifier = modifier,
        applyBottomOverlayPadding = false
    )
}
