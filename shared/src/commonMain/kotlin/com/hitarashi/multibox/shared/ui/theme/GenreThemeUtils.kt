package com.hitarashi.multibox.shared.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.hitarashi.multibox.data.model.Genre
import kotlin.math.abs

data class GenreThemeColor(
    val container: Color,
    val onContainer: Color
)

object GenreThemeUtils {
    private val unknownLightThemeColor = GenreThemeColor(
        container = Color(0xFFE5E5EA),
        onContainer = Color(0xFF1B1B20)
    )
    private val unknownDarkThemeColor = GenreThemeColor(
        container = Color(0xFF3A3B42),
        onContainer = Color(0xFFF2F1F6)
    )

    private val darkColors = listOf(
        GenreThemeColor(Color(0xFF004A77), Color(0xFFC2E7FF)),
        GenreThemeColor(Color(0xFF7D5260), Color(0xFFFFD8E4)),
        GenreThemeColor(Color(0xFF633B48), Color(0xFFFFD8EC)),
        GenreThemeColor(Color(0xFF004F58), Color(0xFF88FAFF)),
        GenreThemeColor(Color(0xFF324F34), Color(0xFFCBEFD0)),
        GenreThemeColor(Color(0xFF6E4E13), Color(0xFFFFDEAC)),
        GenreThemeColor(Color(0xFF3F474D), Color(0xFFDEE3EB)),
        GenreThemeColor(Color(0xFF4A4458), Color(0xFFE8DEF8)),
        GenreThemeColor(Color(0xFF7D2B2B), Color(0xFFFFB4AB)),
        GenreThemeColor(Color(0xFF5B6300), Color(0xFFDDF669)),
        GenreThemeColor(Color(0xFF005047), Color(0xFF8CF4E6)),
        GenreThemeColor(Color(0xFF4F378B), Color(0xFFEADDFF)),
        GenreThemeColor(Color(0xFF8B4A62), Color(0xFFFFD9E2)),
        GenreThemeColor(Color(0xFF725C00), Color(0xFFFFE084)),
        GenreThemeColor(Color(0xFF00213B), Color(0xFF99CBFF)),
        GenreThemeColor(Color(0xFF23507D), Color(0xFFD1E4FF)),
        GenreThemeColor(Color(0xFF93000A), Color(0xFFFFDAD6)),
        GenreThemeColor(Color(0xFF45464F), Color(0xFFC4C6D0)),
        GenreThemeColor(Color(0xFF5D3F75), Color(0xFFE8B6FF)),
        GenreThemeColor(Color(0xFF7A5900), Color(0xFFFFDEA5))
    )

    private val lightColors = listOf(
        GenreThemeColor(Color(0xFFD7E3FF), Color(0xFF005AC1)),
        GenreThemeColor(Color(0xFFFFD8E4), Color(0xFF631835)),
        GenreThemeColor(Color(0xFFFFD8EC), Color(0xFF631B4B)),
        GenreThemeColor(Color(0xFFCCE8EA), Color(0xFF004F58)),
        GenreThemeColor(Color(0xFFCBEFD0), Color(0xFF042106)),
        GenreThemeColor(Color(0xFFFFDEAC), Color(0xFF281900)),
        GenreThemeColor(Color(0xFFEFF1F7), Color(0xFF44474F)),
        GenreThemeColor(Color(0xFFE8DEF8), Color(0xFF1D192B)),
        GenreThemeColor(Color(0xFFFFB4AB), Color(0xFF690005)),
        GenreThemeColor(Color(0xFFDDF669), Color(0xFF2F3300)),
        GenreThemeColor(Color(0xFF8CF4E6), Color(0xFF00201C)),
        GenreThemeColor(Color(0xFFEADDFF), Color(0xFF21005D)),
        GenreThemeColor(Color(0xFFFFD9E2), Color(0xFF3B071D)),
        GenreThemeColor(Color(0xFFFFE084), Color(0xFF231B00)),
        GenreThemeColor(Color(0xFF99CBFF), Color(0xFF003258)),
        GenreThemeColor(Color(0xFFD1E4FF), Color(0xFF051C36)),
        GenreThemeColor(Color(0xFFFFDAD6), Color(0xFF410002)),
        GenreThemeColor(Color(0xFFE2E2E9), Color(0xFF191C20)),
        GenreThemeColor(Color(0xFFF2DAFF), Color(0xFF2C004F)),
        GenreThemeColor(Color(0xFFFFDEA5), Color(0xFF261900))
    )

    private fun isUnknownGenreId(genreId: String): Boolean {
        val normalized = genreId.trim().lowercase()
        return normalized == "unknown" ||
            normalized == "unknown genre" ||
            normalized == "unknown_genre"
    }

    fun getGenreThemeColor(genreId: String, isDark: Boolean): GenreThemeColor {
        if (isUnknownGenreId(genreId)) {
            return if (isDark) unknownDarkThemeColor else unknownLightThemeColor
        }
        val hash = abs(genreId.hashCode())
        val index = hash % darkColors.size
        return if (isDark) darkColors[index] else lightColors[index]
    }

    fun getGenreThemeColor(
        genre: Genre?,
        isDark: Boolean,
        fallbackGenreId: String = "unknown"
    ): GenreThemeColor {
        val effectiveGenreId = genre?.id?.takeIf { it.isNotBlank() } ?: fallbackGenreId
        if (isUnknownGenreId(effectiveGenreId)) {
            return if (isDark) unknownDarkThemeColor else unknownLightThemeColor
        }
        val seed = resolveSeedColor(genre = genre, isDark = isDark, fallbackGenreId = fallbackGenreId)
        val explicitOnColor = parseHexColor(
            if (isDark) genre?.onDarkColorHex else genre?.onLightColorHex
        )
        return GenreThemeColor(
            container = seed,
            onContainer = explicitOnColor ?: seed.contrastContentColor()
        )
    }

    fun getGenreDetailColorScheme(
        genre: Genre?,
        fallbackGenreId: String,
        isDark: Boolean,
        baseScheme: ColorScheme
    ): ColorScheme {
        val effectiveId = genre?.id?.takeIf { it.isNotBlank() } ?: fallbackGenreId
        if (isUnknownGenreId(effectiveId)) {
            val monoSurface = if (isDark) Color(0xFF141317) else Color(0xFFF6F6FA)
            val monoContainer = if (isDark) Color(0xFF2B2B32) else Color(0xFFE5E5EC)
            val monoPrimary = if (isDark) Color(0xFFD6D6E0) else Color(0xFF3E3E48)
            val monoOnPrimary = if (isDark) Color(0xFF1A1A20) else Color(0xFFFFFFFF)
            return baseScheme.copy(
                primary = monoPrimary,
                onPrimary = monoOnPrimary,
                primaryContainer = monoContainer,
                onPrimaryContainer = if (isDark) Color(0xFFF2F1F6) else Color(0xFF1B1B20),
                secondaryContainer = monoContainer,
                onSecondaryContainer = if (isDark) Color(0xFFF2F1F6) else Color(0xFF1B1B20),
                tertiaryContainer = monoContainer,
                onTertiaryContainer = if (isDark) Color(0xFFF2F1F6) else Color(0xFF1B1B20),
                background = monoSurface,
                surface = monoSurface
            )
        }
        val theme = getGenreThemeColor(genre = genre, isDark = isDark, fallbackGenreId = fallbackGenreId)
        val tintWeight = if (isDark) 0.14f else 0.08f
        return baseScheme.copy(
            primary = lerp(theme.onContainer, theme.container, 0.25f),
            onPrimary = if (isDark) theme.container else Color.White,
            primaryContainer = theme.container,
            onPrimaryContainer = theme.onContainer,
            secondaryContainer = lerp(theme.container, baseScheme.secondaryContainer, 0.35f),
            onSecondaryContainer = theme.onContainer,
            surface = lerp(baseScheme.surface, theme.container, tintWeight),
            background = lerp(baseScheme.background, theme.container, tintWeight),
            surfaceContainerLowest = lerp(baseScheme.surfaceContainerLowest, theme.container, tintWeight * 0.5f),
            surfaceContainerLow = lerp(baseScheme.surfaceContainerLow, theme.container, tintWeight * 0.8f),
            surfaceContainer = lerp(baseScheme.surfaceContainer, theme.container, tintWeight * 1.1f),
            surfaceContainerHigh = lerp(baseScheme.surfaceContainerHigh, theme.container, tintWeight * 1.3f),
            surfaceContainerHighest = lerp(baseScheme.surfaceContainerHighest, theme.container, tintWeight * 1.5f)
        )
    }

    private fun Color.contrastContentColor(): Color {
        val luminance = (0.299 * red + 0.587 * green + 0.114 * blue)
        return if (luminance <= 0.5) lerp(this, Color.White, 0.9f) else lerp(this, Color.Black, 0.9f)
    }

    private fun resolveSeedColor(
        genre: Genre?,
        isDark: Boolean,
        fallbackGenreId: String
    ): Color {
        val explicitSeed = parseHexColor(
            if (isDark) genre?.darkColorHex else genre?.lightColorHex
        )
        if (explicitSeed != null) return explicitSeed
        val fallbackId = genre?.id?.takeIf { it.isNotBlank() } ?: fallbackGenreId
        return getGenreThemeColor(fallbackId, isDark).container
    }

    private fun parseHexColor(hex: String?): Color? {
        if (hex.isNullOrBlank()) return null
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLongOrNull(16) ?: return null
        return when (cleaned.length) {
            6 -> Color((0xFF000000L or value).toInt())
            8 -> Color(value.toInt())
            else -> null
        }
    }
}
