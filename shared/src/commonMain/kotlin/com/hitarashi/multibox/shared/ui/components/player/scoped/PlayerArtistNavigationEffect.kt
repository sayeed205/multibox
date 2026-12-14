package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import kotlinx.coroutines.flow.collectLatest

@Composable
internal fun PlayerArtistNavigationEffect(
    onNavigateToArtist: (Long) -> Unit,
    sheetCollapsedTargetY: Float,
    sheetMotionController: SheetMotionController,
    playerViewModel: SharedPlayerViewModel
) {
    val latestSheetCollapsedTargetY by rememberUpdatedState(sheetCollapsedTargetY)
    val latestNavigate by rememberUpdatedState(onNavigateToArtist)
    LaunchedEffect(playerViewModel) {
        playerViewModel.artistNavigationRequests.collectLatest { artistId ->
            sheetMotionController.snapCollapsed(latestSheetCollapsedTargetY)
            playerViewModel.collapsePlayerSheet()
            latestNavigate(artistId)
        }
    }
}
