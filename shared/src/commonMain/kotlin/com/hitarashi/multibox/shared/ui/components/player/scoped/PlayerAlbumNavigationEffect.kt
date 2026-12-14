package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun PlayerAlbumNavigationEffect(
    onNavigateToAlbum: (Long, String?) -> Unit,
    sheetCollapsedTargetY: Float,
    sheetMotionController: SheetMotionController,
    playerViewModel: SharedPlayerViewModel
) {
    val latestSheetCollapsedTargetY by rememberUpdatedState(sheetCollapsedTargetY)
    val latestNavigate by rememberUpdatedState(onNavigateToAlbum)
    LaunchedEffect(playerViewModel) {
        playerViewModel.albumNavigationRequests.collectLatest { (albumId, songId) ->
            sheetMotionController.snapCollapsed(latestSheetCollapsedTargetY)
            playerViewModel.collapsePlayerSheet()
            latestNavigate(albumId, songId)
        }
    }
}
