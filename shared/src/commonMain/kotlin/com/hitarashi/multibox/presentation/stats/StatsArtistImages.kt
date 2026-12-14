package com.hitarashi.multibox.presentation.stats

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.data.repository.ArtistImageGateway
import com.hitarashi.multibox.data.repository.MusicRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Matches no artists row, so lookups fall through to the by-name queries. */
private const val UNKNOWN_ARTIST_ID = -1L

/**
 * The artist pictures the rest of the app shows for stats artist names: the user's custom image
 * or a local folder portrait/cached image. Names with no picture are absent. Callers choose the dispatcher.
 */
suspend fun resolveStatsArtistImages(
    names: Collection<String>,
    musicRepository: MusicRepository,
    artistImageRepository: ArtistImageGateway
): Map<String, String> = coroutineScope {
    names.distinct().map { name ->
        async {
            val artistId = musicRepository.getArtistIdByName(name) ?: UNKNOWN_ARTIST_ID
            val url = runCatching {
                artistImageRepository.getEffectiveArtistImageUrl(artistId, name)
            }.onFailure { Logger.w(it) { "Failed to resolve artist image for $name" } }
                .getOrNull()
            url?.takeIf { it.isNotBlank() }?.let { name to it }
        }
    }.awaitAll().filterNotNull().toMap()
}
