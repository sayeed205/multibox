package com.hitarashi.multibox.presentation.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Total bottom clearance occupied by floating app chrome (navigation bar and/or mini-player)
 * plus breathing room so snackbars never render behind the floating navigation bar.
 */
val LocalMultiboxBottomOverlayPadding = compositionLocalOf { 0.dp }

@Composable
fun MultiboxSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val bottomClearance = LocalMultiboxBottomOverlayPadding.current
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(
            start = 12.dp,
            end = 12.dp,
            bottom = bottomClearance
        )
    ) { data ->
        Snackbar(
            snackbarData = data,
            shape = RoundedCornerShape(18.dp)
        )
    }
}
