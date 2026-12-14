package com.hitarashi.multibox.data.media

import android.content.Context
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.memory.MemoryCache

class ImageCacheManager(
    private val context: Context
) {
    /** Drops every decoded and on-disk image Coil holds for library-wide artwork invalidation. */
    @OptIn(ExperimentalCoilApi::class)
    fun clearAllCoverArtCaches() {
        val imageLoader = SingletonImageLoader.get(context)
        imageLoader.memoryCache?.clear()
        imageLoader.diskCache?.clear()
    }

    @OptIn(ExperimentalCoilApi::class)
    fun invalidateCoverArtCaches(vararg uriStrings: String?) {
        val imageLoader = SingletonImageLoader.get(context)
        val memoryCache = imageLoader.memoryCache
        val diskCache = imageLoader.diskCache
        if (memoryCache == null && diskCache == null) return

        val knownSizeSuffixes = listOf(null, "128x128", "150x150", "168x168", "256x256", "300x300", "512x512", "600x600", "800x800")

        uriStrings.mapNotNull { it?.takeIf(String::isNotBlank) }.forEach { baseUri ->
            if (com.hitarashi.multibox.utils.LocalArtworkUri.isLocalArtworkUri(baseUri)) {
                com.hitarashi.multibox.utils.LocalArtworkUri.parseSongId(baseUri)?.let { songId ->
                    com.hitarashi.multibox.utils.AlbumArtUtils.clearCacheForSong(context, songId)
                }
            }

            knownSizeSuffixes.forEach { suffix ->
                val cacheKey = suffix?.let { "${baseUri}_${it}" } ?: baseUri
                memoryCache?.remove(MemoryCache.Key(cacheKey))
                diskCache?.remove(cacheKey)
            }
        }
    }
}
