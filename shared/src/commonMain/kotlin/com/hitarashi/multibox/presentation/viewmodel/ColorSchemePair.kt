package com.hitarashi.multibox.presentation.viewmodel

import androidx.compose.material3.ColorScheme

data class ColorSchemePair(
    val light: ColorScheme,
    val dark: ColorScheme
)

/**
 * Multiplatform seam for deriving adaptive [ColorSchemePair]s from artwork URLs without coupling
 * shared ViewModels to Android Bitmap/Palette APIs.
 */
fun interface ArtworkColorSchemeProvider {
    suspend fun getOrGenerateColorScheme(artUrl: String): ColorSchemePair?
    suspend fun forceRegenerateColorScheme(artUrl: String) {}
}
