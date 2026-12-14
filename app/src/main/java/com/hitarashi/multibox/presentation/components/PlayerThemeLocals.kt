package com.hitarashi.multibox.presentation.components

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

internal val LocalMaterialTheme = staticCompositionLocalOf<ColorScheme> {
    error("No ColorScheme provided")
}

val MiniPlayerHeight = 64.dp
