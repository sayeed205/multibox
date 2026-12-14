package com.hitarashi.multibox.shared.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

fun generateColorSchemeFromSeed(
    seedColor: Color,
    paletteStyle: AlbumArtPaletteStyle = AlbumArtPaletteStyle.default
): ColorSchemePair {
    val (hue, sat, _) = rgbToHsl(seedColor.red, seedColor.green, seedColor.blue)
    val baseSat = sat.coerceIn(0.32f, 0.85f)

    val (pHue, sHue, tHue, satMult) = when (paletteStyle) {
        AlbumArtPaletteStyle.TONAL_SPOT -> Quad(hue, hue, (hue + 60f) % 360f, 0.78f)
        AlbumArtPaletteStyle.VIBRANT -> Quad(hue, (hue + 24f) % 360f, (hue + 80f) % 360f, 1.12f)
        AlbumArtPaletteStyle.EXPRESSIVE -> Quad((hue + 210f) % 360f, (hue + 30f) % 360f, (hue + 110f) % 360f, 1.0f)
        AlbumArtPaletteStyle.FRUIT_SALAD -> Quad((hue + 310f) % 360f, hue, (hue + 55f) % 360f, 1.05f)
    }
    val effectiveSat = (baseSat * satMult).coerceIn(0.25f, 0.92f)

    return ColorSchemePair(
        light = buildLightScheme(pHue, sHue, tHue, effectiveSat),
        dark = buildDarkScheme(pHue, sHue, tHue, effectiveSat)
    )
}

private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

private fun buildLightScheme(pHue: Float, sHue: Float, tHue: Float, sat: Float): ColorScheme {
    val neutralSat = (sat * 0.16f).coerceIn(0.04f, 0.14f)
    return lightColorScheme(
        primary = hslColor(pHue, sat, 0.40f),
        onPrimary = Color.White,
        primaryContainer = hslColor(pHue, (sat * 0.85f).coerceIn(0.2f, 0.9f), 0.88f),
        onPrimaryContainer = hslColor(pHue, sat, 0.16f),
        secondary = hslColor(sHue, (sat * 0.55f).coerceIn(0.18f, 0.65f), 0.44f),
        onSecondary = Color.White,
        secondaryContainer = hslColor(sHue, (sat * 0.48f).coerceIn(0.15f, 0.55f), 0.89f),
        onSecondaryContainer = hslColor(sHue, (sat * 0.55f).coerceIn(0.18f, 0.65f), 0.16f),
        tertiary = hslColor(tHue, (sat * 0.72f).coerceIn(0.22f, 0.78f), 0.43f),
        onTertiary = Color.White,
        tertiaryContainer = hslColor(tHue, (sat * 0.68f).coerceIn(0.2f, 0.75f), 0.88f),
        onTertiaryContainer = hslColor(tHue, (sat * 0.72f).coerceIn(0.22f, 0.78f), 0.17f),
        background = hslColor(pHue, neutralSat, 0.97f),
        onBackground = Color(0xFF1A1B1F),
        surface = hslColor(pHue, neutralSat, 0.97f),
        onSurface = Color(0xFF1A1B1F),
        surfaceVariant = hslColor(pHue, neutralSat * 1.4f, 0.90f),
        onSurfaceVariant = hslColor(pHue, neutralSat * 1.2f, 0.30f),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = hslColor(pHue, neutralSat, 0.95f),
        surfaceContainer = hslColor(pHue, neutralSat, 0.92f),
        surfaceContainerHigh = hslColor(pHue, neutralSat * 1.15f, 0.90f),
        surfaceContainerHighest = hslColor(pHue, neutralSat * 1.25f, 0.87f),
        outline = hslColor(pHue, neutralSat * 1.2f, 0.48f),
        outlineVariant = hslColor(pHue, neutralSat * 1.1f, 0.78f)
    )
}

private fun buildDarkScheme(pHue: Float, sHue: Float, tHue: Float, sat: Float): ColorScheme {
    val neutralSat = (sat * 0.18f).coerceIn(0.05f, 0.16f)
    return darkColorScheme(
        primary = hslColor(pHue, (sat * 0.82f).coerceIn(0.28f, 0.88f), 0.76f),
        onPrimary = hslColor(pHue, sat, 0.16f),
        primaryContainer = hslColor(pHue, (sat * 0.68f).coerceIn(0.22f, 0.72f), 0.28f),
        onPrimaryContainer = hslColor(pHue, (sat * 0.88f).coerceIn(0.3f, 0.92f), 0.90f),
        secondary = hslColor(sHue, (sat * 0.55f).coerceIn(0.18f, 0.65f), 0.74f),
        onSecondary = hslColor(sHue, sat, 0.16f),
        secondaryContainer = hslColor(sHue, (sat * 0.45f).coerceIn(0.15f, 0.55f), 0.27f),
        onSecondaryContainer = hslColor(sHue, (sat * 0.58f).coerceIn(0.2f, 0.68f), 0.89f),
        tertiary = hslColor(tHue, (sat * 0.68f).coerceIn(0.22f, 0.78f), 0.75f),
        onTertiary = hslColor(tHue, sat, 0.17f),
        tertiaryContainer = hslColor(tHue, (sat * 0.58f).coerceIn(0.2f, 0.68f), 0.29f),
        onTertiaryContainer = hslColor(tHue, (sat * 0.72f).coerceIn(0.25f, 0.82f), 0.90f),
        background = hslColor(pHue, neutralSat, 0.08f),
        onBackground = Color(0xFFE5E4EA),
        surface = hslColor(pHue, neutralSat, 0.08f),
        onSurface = Color(0xFFE5E4EA),
        surfaceVariant = hslColor(pHue, neutralSat * 1.3f, 0.24f),
        onSurfaceVariant = hslColor(pHue, neutralSat * 1.1f, 0.76f),
        surfaceContainerLowest = hslColor(pHue, neutralSat, 0.05f),
        surfaceContainerLow = hslColor(pHue, neutralSat, 0.11f),
        surfaceContainer = hslColor(pHue, neutralSat, 0.14f),
        surfaceContainerHigh = hslColor(pHue, neutralSat * 1.1f, 0.17f),
        surfaceContainerHighest = hslColor(pHue, neutralSat * 1.2f, 0.21f),
        outline = hslColor(pHue, neutralSat * 1.1f, 0.56f),
        outlineVariant = hslColor(pHue, neutralSat * 1.1f, 0.26f)
    )
}

private fun rgbToHsl(r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
    val maxVal = max(r, max(g, b))
    val minVal = min(r, min(g, b))
    val l = (maxVal + minVal) / 2f
    if (maxVal == minVal) return Triple(0f, 0f, l)
    val d = maxVal - minVal
    val s = if (l > 0.5f) d / (2f - maxVal - minVal) else d / (maxVal + minVal)
    val h = when (maxVal) {
        r -> ((g - b) / d + (if (g < b) 6f else 0f)) * 60f
        g -> ((b - r) / d + 2f) * 60f
        else -> ((r - g) / d + 4f) * 60f
    }
    return Triple(h, s, l)
}

private fun hslColor(hDeg: Float, s: Float, l: Float): Color {
    val h = ((hDeg % 360f) + 360f) % 360f
    val c = (1f - abs(2f * l - 1f)) * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = l - c / 2f
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f)
    )
}
