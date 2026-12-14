package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hitarashi.multibox.presentation.viewmodel.PlayerSheetState

@Stable
internal class SheetBackAndDragState(
    val isDragging: Boolean,
    val onDraggingChange: (Boolean) -> Unit,
    val isDraggingPlayerArea: Boolean,
    val onDraggingPlayerAreaChange: (Boolean) -> Unit,
    val predictiveBackEnabled: Boolean
)

@Composable
internal fun rememberSheetBackAndDragState(
    showPlayerContentArea: Boolean,
    currentSheetContentState: PlayerSheetState
): SheetBackAndDragState {
    var isDragging by remember { mutableStateOf(false) }
    var isDraggingPlayerArea by remember { mutableStateOf(false) }

    val predictiveBackEnabled by remember(showPlayerContentArea, currentSheetContentState) {
        derivedStateOf {
            showPlayerContentArea && currentSheetContentState == PlayerSheetState.EXPANDED
        }
    }

    return SheetBackAndDragState(
        isDragging = isDragging,
        onDraggingChange = { isDragging = it },
        isDraggingPlayerArea = isDraggingPlayerArea,
        onDraggingPlayerAreaChange = { isDraggingPlayerArea = it },
        predictiveBackEnabled = predictiveBackEnabled
    )
}
