package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class SheetActionHandlers(
    val openQueueSheet: () -> Unit,
    val animateQueueSheet: (Boolean) -> Unit,
    val beginQueueDrag: () -> Unit,
    val dragQueueBy: (Float) -> Unit,
    val endQueueDrag: (Float, Float) -> Unit,
    val onSelectedSongForInfoChange: (Song?) -> Unit,
    val onLaunchSaveQueueOverlay: (List<Song>, String, (String, Set<String>) -> Unit) -> Unit,
    val onNavigateToAlbum: (Song) -> Unit,
    val onNavigateToArtist: (Song) -> Unit,
    val onNavigateToGenre: (Song) -> Unit
)

@Composable
internal fun rememberSheetActionHandlers(
    scope: CoroutineScope,
    onNavigateToAlbumId: (Long, String?) -> Unit,
    onNavigateToArtistId: (Long) -> Unit,
    onNavigateToGenreId: (String) -> Unit,
    playerViewModel: SharedPlayerViewModel,
    sheetMotionController: SheetMotionController,
    queueSheetController: QueueSheetController,
    sheetModalOverlayController: SheetModalOverlayController,
    sheetCollapsedTargetY: Float
): SheetActionHandlers {
    val queueSheetControllerState = rememberUpdatedState(queueSheetController)
    val sheetModalOverlayControllerState = rememberUpdatedState(sheetModalOverlayController)
    val sheetMotionControllerState = rememberUpdatedState(sheetMotionController)
    val sheetCollapsedTargetYState = rememberUpdatedState(sheetCollapsedTargetY)
    val playerViewModelState = rememberUpdatedState(playerViewModel)
    val navigateToAlbumState = rememberUpdatedState(onNavigateToAlbumId)
    val navigateToArtistState = rememberUpdatedState(onNavigateToArtistId)
    val navigateToGenreState = rememberUpdatedState(onNavigateToGenreId)

    val openQueueSheet = remember {
        { queueSheetControllerState.value.animate(true) }
    }
    val animateQueueSheet = remember {
        { expanded: Boolean -> queueSheetControllerState.value.animate(expanded) }
    }
    val beginQueueDrag = remember {
        { queueSheetControllerState.value.beginDrag() }
    }
    val dragQueueBy = remember {
        { dragAmount: Float -> queueSheetControllerState.value.dragBy(dragAmount) }
    }
    val endQueueDrag = remember {
        { totalDrag: Float, velocity: Float ->
            queueSheetControllerState.value.endDrag(totalDrag, velocity)
        }
    }
    val onSelectedSongForInfoChange = remember {
        { song: Song? -> sheetModalOverlayControllerState.value.updateSelectedSongForInfo(song) }
    }
    val onLaunchSaveQueueOverlay = remember {
        { songs: List<Song>, defaultName: String, onConfirm: (String, Set<String>) -> Unit ->
            sheetModalOverlayControllerState.value.launchSaveQueueOverlay(
                songs = songs,
                defaultName = defaultName,
                onConfirm = onConfirm
            )
        }
    }
    val onNavigateToAlbum: (Song) -> Unit = remember(scope) {
        { song: Song ->
            scope.launch {
                sheetMotionControllerState.value.snapCollapsed(sheetCollapsedTargetYState.value)
            }
            playerViewModelState.value.collapsePlayerSheet()
            queueSheetControllerState.value.animate(false)
            sheetModalOverlayControllerState.value.updateSelectedSongForInfo(null)
            scope.launch {
                val albumId = playerViewModelState.value.resolveIndexedAlbumId(song.albumId, song.id)
                if (albumId != -1L) {
                    navigateToAlbumState.value(albumId, song.id)
                }
            }
        }
    }
    val onNavigateToArtist: (Song) -> Unit = remember(scope) {
        { song: Song ->
            scope.launch {
                sheetMotionControllerState.value.snapCollapsed(sheetCollapsedTargetYState.value)
            }
            playerViewModelState.value.collapsePlayerSheet()
            queueSheetControllerState.value.animate(false)
            sheetModalOverlayControllerState.value.updateSelectedSongForInfo(null)
            if (song.artistId != -1L) {
                navigateToArtistState.value(song.artistId)
            }
        }
    }
    val onNavigateToGenre: (Song) -> Unit = remember(scope) {
        { song: Song ->
            scope.launch {
                sheetMotionControllerState.value.snapCollapsed(sheetCollapsedTargetYState.value)
            }
            playerViewModelState.value.collapsePlayerSheet()
            queueSheetControllerState.value.animate(false)
            sheetModalOverlayControllerState.value.updateSelectedSongForInfo(null)
            val genre = song.genre
            if (!genre.isNullOrEmpty()) {
                navigateToGenreState.value(genre)
            }
        }
    }

    return SheetActionHandlers(
        openQueueSheet = openQueueSheet,
        animateQueueSheet = animateQueueSheet,
        beginQueueDrag = beginQueueDrag,
        dragQueueBy = dragQueueBy,
        endQueueDrag = endQueueDrag,
        onSelectedSongForInfoChange = onSelectedSongForInfoChange,
        onLaunchSaveQueueOverlay = onLaunchSaveQueueOverlay,
        onNavigateToAlbum = onNavigateToAlbum,
        onNavigateToArtist = onNavigateToArtist,
        onNavigateToGenre = onNavigateToGenre
    )
}
