package com.hitarashi.multibox.shared.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.hitarashi.multibox.data.model.Genre
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class GenreThemeUtilsTest {

    @Test
    fun getGenreDetailColorScheme_tintsSurfaceFromGenreColor() {
        val genre = Genre(id = "rock", name = "Rock")
        val base = lightColorScheme()
        val cardColor = GenreThemeUtils.getGenreThemeColor(
            genre = genre,
            isDark = false,
            fallbackGenreId = genre.id
        )

        val actual = GenreThemeUtils.getGenreDetailColorScheme(
            genre = genre,
            fallbackGenreId = genre.id,
            isDark = false,
            baseScheme = base
        )

        assertEquals(cardColor.container, actual.primaryContainer)
        assertEquals(cardColor.onContainer, actual.onPrimaryContainer)
        assertNotEquals(base.surface, actual.surface)
    }

    @Test
    fun getGenreDetailColorScheme_forUnknownGenre_usesMonochromePalette() {
        val base = darkColorScheme()
        val actual = GenreThemeUtils.getGenreDetailColorScheme(
            genre = null,
            fallbackGenreId = "unknown",
            isDark = true,
            baseScheme = base
        )

        assertEquals(0xFF141317.toInt(), actual.surface.value.toLong().ushr(32).toInt())
        assertEquals(0xFF2B2B32.toInt(), actual.primaryContainer.value.toLong().ushr(32).toInt())
    }
}
