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
 * Deep implementation behind [MediaMetadataClient] orchestrating AniList GraphQL,
 * official TMDB v3 (when configured), Cinemeta IMDb, and Jikan MAL without leaking provider specifics.
 */
@Singleton
class CompositeMediaMetadataClient @Inject constructor(
    private val tmdbAdapter: TmdbMetadataAdapter,
    private val aniListAdapter: AniListMetadataAdapter,
    private val cinemetaAdapter: CinemetaMetadataAdapter,
    private val jikanAdapter: JikanMetadataAdapter
) : MediaMetadataClient {

    override suspend fun resolveMedia(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): Result<ResolvedMediaMetadata?> = withContext(Dispatchers.IO) {
        runCatching {
            if (type == VideoMediaType.ANIME && (!ids.anilist.isNullOrBlank() || !ids.mal.isNullOrBlank())) {
                aniListAdapter.resolve(ids)?.let { anilistMeta ->
                    val episodes = if (anilistMeta.episodes.isEmpty() && !ids.mal.isNullOrBlank()) {
                        jikanAdapter.fetchEpisodes(ids.mal!!)
                    } else {
                        anilistMeta.episodes
                    }
                    return@runCatching anilistMeta.copy(episodes = episodes)
                }
            }

            tmdbAdapter.resolve(type, ids, seasonsNeeded)?.let { return@runCatching it }

            ids.imdb?.takeIf { it.isNotBlank() }?.let { imdb ->
                cinemetaAdapter.resolve(type, imdb, ids)?.let { return@runCatching it }
            }

            if (!ids.anilist.isNullOrBlank() || !ids.mal.isNullOrBlank()) {
                aniListAdapter.resolve(ids)?.let { return@runCatching it }
            }

            ids.mal?.takeIf { it.isNotBlank() }?.let { mal ->
                jikanAdapter.resolve(mal, ids)?.let { return@runCatching it }
            }

            null
        }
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
                    (aniListAdapter.search(clean) + tmdbAdapter.search(clean, VideoMediaType.ANIME))
                        .distinctBy { it.ids.anilist ?: it.ids.tmdb ?: it.title }
                }
                VideoMediaType.MOVIE, VideoMediaType.SHOW -> {
                    tmdbAdapter.search(clean, type)
                }
                null -> {
                    (tmdbAdapter.search(clean, null) + aniListAdapter.search(clean))
                        .distinctBy { it.ids.tmdb ?: it.ids.anilist ?: it.title }
                }
            }
        }
    }
}
