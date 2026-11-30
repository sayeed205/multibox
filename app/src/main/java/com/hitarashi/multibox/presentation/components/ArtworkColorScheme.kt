package com.hitarashi.multibox.presentation.components

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.ui.theme.extractSeedColor
import com.hitarashi.multibox.ui.theme.generateColorSchemeFromSeed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object ArtworkColorSchemeCache {
    val lru = LruCache<String, ColorSchemePair>(180)
}

/**
 * Extracts and caches an expressive Material 3 [ColorScheme] derived from [artworkUrl],
 * falling back to [fallback] while loading or when [artworkUrl] is unavailable.
 */
@Composable
fun rememberArtworkColorScheme(
    artworkUrl: String?,
    fallback: ColorScheme = MaterialTheme.colorScheme
): ColorScheme {
    val context = LocalContext.current
    val cleanUrl = artworkUrl?.trim()?.takeIf { it.isNotEmpty() }
    val isDark = fallback.background.luminance() < 0.5f

    val cachedPair = cleanUrl?.let { ArtworkColorSchemeCache.lru.get(it) }
    val resolvedPair by produceState(
        initialValue = cachedPair,
        key1 = cleanUrl
    ) {
        if (cleanUrl == null) {
            value = null
            return@produceState
        }
        ArtworkColorSchemeCache.lru.get(cleanUrl)?.let {
            value = it
            return@produceState
        }
        val computed = try {
            val bitmap = withContext(Dispatchers.IO) {
                val request = ImageRequest.Builder(context)
                    .data(cleanUrl)
                    .allowHardware(false)
                    .size(Size(96, 96))
                    .bitmapConfig(Bitmap.Config.ARGB_8888)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult ?: return@withContext null
                result.drawable.toBitmap(
                    width = result.drawable.intrinsicWidth.coerceIn(1, 96),
                    height = result.drawable.intrinsicHeight.coerceIn(1, 96),
                    config = Bitmap.Config.ARGB_8888
                )
            } ?: return@produceState

            try {
                withContext(Dispatchers.Default) {
                    val seed = extractSeedColor(bitmap)
                    generateColorSchemeFromSeed(
                        seedColor = seed,
                        paletteStyle = AlbumArtPaletteStyle.VIBRANT
                    )
                }
            } finally {
                bitmap.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (computed != null) {
            ArtworkColorSchemeCache.lru.put(cleanUrl, computed)
            value = computed
        }
    }

    return resolvedPair?.let { if (isDark) it.dark else it.light } ?: fallback
}
