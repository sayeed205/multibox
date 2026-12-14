package com.hitarashi.multibox.shared.ui.components

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.luminance
import com.hitarashi.multibox.presentation.viewmodel.ArtworkColorSchemeProvider
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import kotlinx.coroutines.CancellationException
import org.koin.compose.koinInject

private object ArtworkColorSchemeCache {
    private const val MAX_ENTRIES = 180
    private val map = LinkedHashMap<String, ColorSchemePair>()

    fun get(key: String): ColorSchemePair? = map[key]

    fun put(key: String, value: ColorSchemePair) {
        map.remove(key)
        map[key] = value
        if (map.size > MAX_ENTRIES) {
            val eldest = map.keys.firstOrNull()
            if (eldest != null) map.remove(eldest)
        }
    }
}

/**
 * Resolves and caches an expressive Material 3 [ColorScheme] derived from [artworkUrl],
 * falling back to [fallback] while loading or when [artworkUrl] is unavailable.
 */
@Composable
fun rememberArtworkColorScheme(
    artworkUrl: String?,
    fallback: ColorScheme = MaterialTheme.colorScheme
): ColorScheme {
    val provider: ArtworkColorSchemeProvider = koinInject()
    val cleanUrl = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
    val isDark = fallback.background.luminance() < 0.5f

    val cachedPair = cleanUrl?.let { ArtworkColorSchemeCache.get(it) }
    val resolvedPair by produceState(
        initialValue = cachedPair,
        key1 = cleanUrl,
        key2 = provider
    ) {
        if (cleanUrl == null) {
            value = null
            return@produceState
        }
        ArtworkColorSchemeCache.get(cleanUrl)?.let {
            value = it
            return@produceState
        }
        val computed = try {
            provider.getOrGenerateColorScheme(cleanUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (computed != null) {
            ArtworkColorSchemeCache.put(cleanUrl, computed)
            value = computed
        }
    }

    return resolvedPair?.let { if (isDark) it.dark else it.light } ?: fallback
}
