package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.tracker.MdblistClientAdapter
import com.hitarashi.multibox.core.clients.tracker.SimklClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deep implementation behind [MediaMetadataClient] orchestrating:
 * - **Anime:** AniList GraphQL (+ Sonarr SkyHook episode/still enrichment when TVDB is known), Trakt fallback.
 * - **Movies:** Radarr (`api.radarr.video`) -> Trakt (`extended=full`).
 * - **Shows:** Sonarr SkyHook (`skyhook.sonarr.tv`, bridging missing `tvdbId` via Trakt) -> Trakt (`extended=full`).
 * - **Enrichment:** Cinemeta (IMDb), TVmaze, Jikan (MAL), Kitsu, Bangumi, Shikimori, ARM/Yuna IDs,
 *   plus Simkl & MDBList public ratings when authenticated.
 */
@Singleton
class CompositeMediaMetadataClient @Inject constructor(
    private val radarrAdapter: RadarrMetadataAdapter,
    private val sonarrAdapter: SonarrSkyHookMetadataAdapter,
    private val traktAdapter: TraktMetadataAdapter,
    private val aniListAdapter: AniListMetadataAdapter,
    private val enrichmentAdapter: MultiSourceEnrichmentAdapter,
    private val simklClient: SimklClientAdapter,
    private val mdblistClient: MdblistClientAdapter
) : MediaMetadataClient {

    override suspend fun resolveMedia(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int>
    ): Result<ResolvedMediaMetadata?> = withContext(Dispatchers.IO) {
        runCatching {
            val primary = when (type) {
                VideoMediaType.ANIME -> resolveAnime(ids, seasonsNeeded)
                VideoMediaType.MOVIE -> resolveMovie(ids)
                VideoMediaType.SHOW -> resolveShow(ids, seasonsNeeded)
            } ?: return@runCatching null

            val effectiveIds = MediaExternalIds(
                tmdb = primary.tmdbId ?: ids.tmdb,
                imdb = primary.imdbId ?: ids.imdb,
                anilist = primary.anilistId ?: ids.anilist,
                mal = primary.malId ?: ids.mal,
                tvdb = primary.tvdbId ?: ids.tvdb
            )

            val (traktSupplement, webSupplement) = coroutineScope {
                val traktDef = async {
                    runCatching {
                        traktAdapter.resolve(type, effectiveIds, seasonsNeeded.ifEmpty { setOf(1) })
                    }.getOrNull()
                }
                val webDef = async {
                    runCatching {
                        enrichmentAdapter.enrich(
                            type = type,
                            title = primary.title,
                            ids = effectiveIds,
                            seasonsNeeded = seasonsNeeded,
                            originalTitle = primary.originalTitle,
                            releaseYear = primary.releaseYear
                        )
                    }.getOrNull()
                }
                traktDef.await() to webDef.await()
            }

            val enrichedIds = MediaExternalIds(
                tmdb = effectiveIds.tmdb ?: traktSupplement?.tmdbId ?: webSupplement?.resolvedIds?.tmdb,
                imdb = effectiveIds.imdb ?: traktSupplement?.imdbId ?: webSupplement?.resolvedIds?.imdb,
                anilist = effectiveIds.anilist ?: webSupplement?.resolvedIds?.anilist,
                mal = effectiveIds.mal ?: webSupplement?.resolvedIds?.mal,
                tvdb = effectiveIds.tvdb ?: traktSupplement?.tvdbId ?: webSupplement?.resolvedIds?.tvdb
            )
            val bridgedTvdb = enrichedIds.tvdb?.takeIf { it.isNotBlank() }
            val discoveredSkyhook = if (
                type == VideoMediaType.ANIME &&
                primary.seasons.isEmpty() &&
                bridgedTvdb != null
            ) {
                runCatching { sonarrAdapter.resolve(bridgedTvdb, enrichedIds) }.getOrNull()
            } else {
                null
            }

            val (simklRatings, mdblistRatings) = coroutineScope {
                val simklDef = async {
                    withTimeoutOrNull(4_000L) {
                        runCatching { simklClient.fetchPublicRatings(type, enrichedIds) }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                val mdbDef = async {
                    withTimeoutOrNull(4_000L) {
                        runCatching { mdblistClient.fetchPublicRatings(type, enrichedIds) }.getOrDefault(emptyList())
                    }.orEmpty()
                }
                simklDef.await() to mdbDef.await()
            }

            val combinedRatings = buildList {
                addAll(primary.providerRatings)
                discoveredSkyhook?.providerRatings?.let(::addAll)
                traktSupplement?.providerRatings?.let(::addAll)
                webSupplement?.ratings?.let(::addAll)
                addAll(simklRatings)
                addAll(mdblistRatings)
            }.distinctBy { it.provider }

            val combinedArtworks = buildList {
                addAll(primary.artworkOptions)
                discoveredSkyhook?.artworkOptions?.let(::addAll)
                traktSupplement?.artworkOptions?.let(::addAll)
                webSupplement?.artworks?.let(::addAll)
            }.distinctBy { "${it.kind.wireValue}|${it.url}" }

            val mergedEpisodes = MultiSourceEnrichmentAdapter.mergeEpisodeMetadata(
                listOfNotNull(
                    primary.episodes,
                    discoveredSkyhook?.episodes,
                    traktSupplement?.episodes,
                    webSupplement?.episodes
                )
            )
            val mergedSeasons = MultiSourceEnrichmentAdapter.mergeSeasonMetadata(
                listOfNotNull(
                    primary.seasons,
                    discoveredSkyhook?.seasons,
                    traktSupplement?.seasons,
                    webSupplement?.seasons
                )
            )
            val resolvedEndYear = when {
                webSupplement?.isOngoing == true -> null
                webSupplement?.endYear != null -> maxOf(webSupplement.endYear, primary.endYear ?: 0)
                    .takeIf { it > 0 }
                else -> primary.endYear
            }

            primary.copy(
                tmdbId = enrichedIds.tmdb,
                imdbId = enrichedIds.imdb,
                anilistId = enrichedIds.anilist,
                malId = enrichedIds.mal,
                tvdbId = enrichedIds.tvdb,
                endYear = resolvedEndYear,
                bannerUrl = primary.bannerUrl
                    ?: discoveredSkyhook?.bannerUrl
                    ?: traktSupplement?.bannerUrl
                    ?: webSupplement?.bannerUrl,
                logoUrl = primary.logoUrl
                    ?: discoveredSkyhook?.logoUrl
                    ?: traktSupplement?.logoUrl
                    ?: webSupplement?.logoUrl,
                thumbUrl = primary.thumbUrl
                    ?: traktSupplement?.thumbUrl
                    ?: webSupplement?.thumbUrl,
                episodes = mergedEpisodes,
                seasons = mergedSeasons,
                providerRatings = combinedRatings,
                artworkOptions = combinedArtworks
            )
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
                if (skyhook != null) {
                    return aniMeta.copy(
                        tmdbId = aniMeta.tmdbId ?: skyhook.tmdbId,
                        imdbId = aniMeta.imdbId ?: skyhook.imdbId,
                        tvdbId = aniMeta.tvdbId ?: skyhook.tvdbId,
                        endYear = skyhook.endYear ?: aniMeta.endYear,
                        status = skyhook.status ?: aniMeta.status,
                        bannerUrl = skyhook.bannerUrl ?: aniMeta.bannerUrl,
                        logoUrl = skyhook.logoUrl ?: aniMeta.logoUrl,
                        episodes = if (skyhook.episodes.isNotEmpty()) {
                            MultiSourceEnrichmentAdapter.mergeEpisodeMetadata(
                                listOf(skyhook.episodes, aniMeta.episodes)
                            )
                        } else {
                            aniMeta.episodes
                        },
                        seasons = skyhook.seasons,
                        providerRatings = (aniMeta.providerRatings + skyhook.providerRatings)
                            .distinctBy { it.provider },
                        artworkOptions = (skyhook.artworkOptions + aniMeta.artworkOptions)
                            .distinctBy { "${it.kind.wireValue}|${it.url}" }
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
