package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deep implementation behind [MediaMetadataClient] orchestrating:
 * - **Anime:** AniList GraphQL (+ Sonarr SkyHook episode/still enrichment when TVDB is known), Trakt fallback.
 * - **Movies:** Radarr (`api.radarr.video`) -> Trakt (`extended=full`).
 * - **Shows:** Sonarr SkyHook (`skyhook.sonarr.tv`, bridging missing `tvdbId` via Trakt) -> Trakt (`extended=full`).
 *
 * Requires zero user-supplied TMDB or TVDB API keys.
 */
@Singleton
class CompositeMediaMetadataClient @Inject constructor(
    private val radarrAdapter: RadarrMetadataAdapter,
    private val sonarrAdapter: SonarrSkyHookMetadataAdapter,
    private val traktAdapter: TraktMetadataAdapter,
    private val aniListAdapter: AniListMetadataAdapter
) : MediaMetadataClient {

    override suspend fun resolveMedia(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): Result<ResolvedMediaMetadata?> = withContext(Dispatchers.IO) {
        runCatching {
            when (type) {
                VideoMediaType.ANIME -> resolveAnime(ids, seasonsNeeded)
                VideoMediaType.MOVIE -> resolveMovie(ids)
                VideoMediaType.SHOW -> resolveShow(ids, seasonsNeeded)
            }
        }
    }

    private fun resolveMovie(ids: MediaExternalIds): ResolvedMediaMetadata? {
        radarrAdapter.resolve(ids)?.let { return it }
        return traktAdapter.resolve(VideoMediaType.MOVIE, ids, emptySet())
    }

    private fun resolveShow(
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): ResolvedMediaMetadata? {
        ids.tvdb?.takeIf { it.isNotBlank() }?.let { tvdb ->
            sonarrAdapter.resolve(tvdb, ids)?.let { return it }
        }
        val traktMeta = traktAdapter.resolve(VideoMediaType.SHOW, ids, seasonsNeeded)
        val discoveredTvdb = traktMeta?.tvdbId?.takeIf { it.isNotBlank() }
        if (discoveredTvdb != null) {
            sonarrAdapter.resolve(discoveredTvdb, ids)?.let { return it }
        }
        return traktMeta
    }

    private fun resolveAnime(
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): ResolvedMediaMetadata? {
        val aniMeta = if (!ids.anilist.isNullOrBlank() || !ids.mal.isNullOrBlank()) {
            aniListAdapter.resolve(ids)
        } else {
            null
        }
        val effectiveTvdb = ids.tvdb?.takeIf { it.isNotBlank() }
        if (aniMeta != null) {
            if (effectiveTvdb != null) {
                val skyhook = sonarrAdapter.resolve(effectiveTvdb, ids)
                if (skyhook != null && skyhook.episodes.isNotEmpty()) {
                    return aniMeta.copy(
                        tmdbId = aniMeta.tmdbId ?: skyhook.tmdbId,
                        imdbId = aniMeta.imdbId ?: skyhook.imdbId,
                        tvdbId = aniMeta.tvdbId ?: skyhook.tvdbId,
                        episodes = skyhook.episodes
                    )
                }
            }
            return aniMeta
        }
        return resolveShow(ids, seasonsNeeded)
    }

    override suspend fun searchTitles(
        query: String,
        type: VideoMediaType?
    ): Result<List<MediaSearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching emptyList()
            when (type) {
                VideoMediaType.ANIME -> {
                    (aniListAdapter.search(clean) +
                        sonarrAdapter.search(clean) +
                        traktAdapter.search(clean, VideoMediaType.ANIME))
                        .distinctBy { it.ids.anilist ?: it.ids.tvdb ?: it.ids.tmdb ?: it.title }
                }
                VideoMediaType.MOVIE -> {
                    (radarrAdapter.search(clean) + traktAdapter.search(clean, VideoMediaType.MOVIE))
                        .distinctBy { it.ids.tmdb ?: it.ids.imdb ?: it.title }
                }
                VideoMediaType.SHOW -> {
                    (sonarrAdapter.search(clean) + traktAdapter.search(clean, VideoMediaType.SHOW))
                        .distinctBy { it.ids.tvdb ?: it.ids.imdb ?: it.ids.tmdb ?: it.title }
                }
                null -> {
                    (radarrAdapter.search(clean) +
                        sonarrAdapter.search(clean) +
                        aniListAdapter.search(clean) +
                        traktAdapter.search(clean, null))
                        .distinctBy { it.ids.tmdb ?: it.ids.tvdb ?: it.ids.imdb ?: it.ids.anilist ?: it.title }
                }
            }
        }
    }
}
