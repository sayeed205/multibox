package com.hitarashi.multibox.shared.ui.components.player.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

@Composable
internal fun rememberPrewarmFullPlayer(
    hasCurrentSong: Boolean
): Boolean {
    var prewarmFullPlayer by remember { mutableStateOf(false) }

    LaunchedEffect(hasCurrentSong) {
        if (hasCurrentSong) {
            delay(32)
            prewarmFullPlayer = true
        }
    }

    return prewarmFullPlayer
}
