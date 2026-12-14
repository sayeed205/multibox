package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaMetadataClient
import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedEpisodeMetadata
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.clients.tracker.MdblistClientAdapter
import com.hitarashi.multibox.core.clients.tracker.SimklClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExpectedEpisode
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaSeasonMerger
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

class CompositeMediaMetadataClient(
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
    ): Result<ResolvedMediaMetadata?> = withContext(platformIoDispatcher) {
        runCatching {
            val primary = when (type) {
                VideoMediaType.ANIME -> resolveAnime(ids, seasonsNeeded)
                VideoMediaType.MOVIE -> resolveMovie(ids)
                VideoMediaType.SHOW -> resolveShow(ids, seasonsNeeded)
            } ?: return@runCatching null

            val effectiveIds = ids.mergeWith(
                MediaExternalIds(
                    tmdb = primary.tmdbId,
                    imdb = primary.imdbId,
                    anilist = primary.anilistId,
                    mal = primary.malId,
                    tvdb = primary.tvdbId
                )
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

            val enrichedIds = effectiveIds
                .mergeWith(
                    traktSupplement?.let {
                        MediaExternalIds(tmdb = it.tmdbId, imdb = it.imdbId, tvdb = it.tvdbId)
                    }
                )
                .mergeWith(webSupplement?.resolvedIds)
            val bridgedTvdb = enrichedIds.tvdb?.takeIf { it.isNotBlank() }
            val discoveredSkyhook = if (
                type == VideoMediaType.ANIME &&
                ids.tvdb.isNullOrBlank() &&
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

            val baselineSeasons = MediaSeasonMerger.merge(
                listOfNotNull(primary.seasons, discoveredSkyhook?.seasons)
            )
            val baselineEpisodes = MultiSourceEnrichmentAdapter.mergeEpisodeMetadata(
                listOfNotNull(primary.episodes, discoveredSkyhook?.episodes)
            )
            val sanitizedWeb = webSupplement?.let { web ->
                sanitizeSupplementAgainstCanonical(
                    type = type,
                    canonicalSeasons = baselineSeasons,
                    canonicalEpisodes = baselineEpisodes,
                    supplementSeasons = web.seasons,
                    supplementEpisodes = web.episodes
                )
            }
            val traktCanonicalSeasons = if (sanitizedWeb != null) {
                MediaSeasonMerger.merge(
                    listOf(baselineSeasons, sanitizedWeb.seasons)
                )
            } else {
                baselineSeasons
            }
            val traktCanonicalEpisodes = if (sanitizedWeb != null) {
                MultiSourceEnrichmentAdapter.mergeEpisodeMetadata(
                    listOf(baselineEpisodes, sanitizedWeb.episodes)
                )
            } else {
                baselineEpisodes
            }
            val sanitizedTrakt = traktSupplement?.let { trakt ->
                sanitizeSupplementAgainstCanonical(
                    type = type,
                    canonicalSeasons = traktCanonicalSeasons,
                    canonicalEpisodes = traktCanonicalEpisodes,
                    supplementSeasons = trakt.seasons,
                    supplementEpisodes = trakt.episodes
                )
            }

            val mergedEpisodes = MultiSourceEnrichmentAdapter.mergeEpisodeMetadata(
                listOfNotNull(
                    baselineEpisodes,
                    sanitizedTrakt?.episodes,
                    sanitizedWeb?.episodes
                )
            )
            val mergedSeasons = enrichSeasonsWithEpisodes(
                seasons = MediaSeasonMerger.merge(
                    listOfNotNull(
                        baselineSeasons,
                        sanitizedTrakt?.seasons,
                        sanitizedWeb?.seasons
                    )
                ),
                episodes = mergedEpisodes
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

    @OptIn(ExperimentalTime::class)
    private fun enrichSeasonsWithEpisodes(
        seasons: List<MediaSeasonMetadata>,
        episodes: List<ResolvedEpisodeMetadata>
    ): List<MediaSeasonMetadata> {
        val todayIso = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
        val airedEpisodesBySeason = episodes
            .filter { ep ->
                ep.seasonNumber > 0 && ep.episodeNumber > 0 &&
                    (ep.airDate.isNullOrBlank() || ep.airDate <= todayIso)
            }
            .groupBy { it.seasonNumber }
            .mapValues { (_, list) ->
                list.sortedBy { it.episodeNumber }.map { ep ->
                    MediaExpectedEpisode(
                        seasonNumber = ep.seasonNumber,
                        episodeNumber = ep.episodeNumber,
                        episodeTitle = ep.episodeTitle,
                        overview = ep.overview,
                        stillUrl = ep.stillUrl,
                        airDate = ep.airDate,
                        runtimeMinutes = ep.runtimeMinutes,
                        rating = ep.rating
                    )
                }
            }

        val seasonMap = LinkedHashMap<Int, MediaSeasonMetadata>()
        for (season in seasons) {
            val seasonEps = airedEpisodesBySeason[season.seasonNumber].orEmpty()
            val maxEpNum = seasonEps.maxOfOrNull { it.episodeNumber }
            seasonMap[season.seasonNumber] = season.copy(
                episodeCount = season.episodeCount ?: maxEpNum,
                episodes = if (season.episodes.isNotEmpty()) season.episodes else seasonEps
            )
        }
        for ((seasonNum, seasonEps) in airedEpisodesBySeason) {
            if (seasonNum !in seasonMap && seasonEps.isNotEmpty()) {
                seasonMap[seasonNum] = MediaSeasonMetadata(
                    seasonNumber = seasonNum,
                    airDate = seasonEps.firstNotNullOfOrNull { it.airDate },
                    episodeCount = seasonEps.maxOfOrNull { it.episodeNumber },
                    episodes = seasonEps
                )
            }
        }
        return seasonMap.values.sortedBy { it.seasonNumber }
    }

    private suspend fun resolveMovie(ids: MediaExternalIds): ResolvedMediaMetadata? {
        radarrAdapter.resolve(ids)?.let { return it }
        return traktAdapter.resolve(VideoMediaType.MOVIE, ids, emptySet())
    }

    private suspend fun resolveShow(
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

    private suspend fun resolveAnime(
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
            val expectedIds = MediaExternalIds(
                anilist = aniMeta.anilistId ?: ids.anilist,
                mal = aniMeta.malId ?: ids.mal
            )
            if (effectiveTvdb != null) {
                val skyhook = sonarrAdapter.resolve(effectiveTvdb, ids)
                    ?.takeIf { isConsistentAnimeCandidate(expectedIds, it) }
                if (skyhook != null) {
                    val sanitizedAni = sanitizeSupplementAgainstCanonical(
                        type = VideoMediaType.ANIME,
                        canonicalSeasons = skyhook.seasons,
                        canonicalEpisodes = skyhook.episodes,
                        supplementSeasons = aniMeta.seasons,
                        supplementEpisodes = aniMeta.episodes
                    )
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
                                listOf(skyhook.episodes, sanitizedAni.episodes)
                            )
                        } else {
                            aniMeta.episodes
                        },
                        seasons = MediaSeasonMerger.merge(
                            listOf(skyhook.seasons, sanitizedAni.seasons)
                        ),
                        providerRatings = (aniMeta.providerRatings + skyhook.providerRatings)
                            .distinctBy { it.provider },
                        artworkOptions = (aniMeta.artworkOptions + skyhook.artworkOptions)
                            .distinctBy { "${it.kind.wireValue}|${it.url}" }
                    )
                }
            }
            return aniMeta
        }
        val fallback = resolveShow(ids, seasonsNeeded) ?: return null
        return fallback.takeIf { isConsistentAnimeCandidate(ids, it) }
    }

    private fun isConsistentAnimeCandidate(
        requestedIds: MediaExternalIds,
        candidate: ResolvedMediaMetadata
    ): Boolean {
        val reqAni = requestedIds.anilist?.trim()?.takeIf { it.isNotEmpty() }
        val candAni = candidate.anilistId?.trim()?.takeIf { it.isNotEmpty() }
        if (reqAni != null && candAni != null && reqAni != candAni) {
            return false
        }
        val reqMal = requestedIds.mal?.trim()?.takeIf { it.isNotEmpty() }
        val candMal = candidate.malId?.trim()?.takeIf { it.isNotEmpty() }
        if (reqMal != null && candMal != null && reqMal != candMal) {
            return false
        }
        return true
    }

    internal data class SeasonSanitizedLayer(
        val seasons: List<MediaSeasonMetadata>,
        val episodes: List<ResolvedEpisodeMetadata>
    )

    internal companion object {
        /**
         * Prevents supplemental providers that collapse multi-season anime (e.g. TMDB/Trakt
         * grouping S1+S2+S3 into Season 1 with 59 episodes) from leaking out-of-season episodes or
         * inflated `episodeCount` values into a canonical multi-season baseline.
         */
        @OptIn(ExperimentalTime::class)
        internal fun sanitizeSupplementAgainstCanonical(
            type: VideoMediaType,
            canonicalSeasons: List<MediaSeasonMetadata>,
            canonicalEpisodes: List<ResolvedEpisodeMetadata>,
            supplementSeasons: List<MediaSeasonMetadata>,
            supplementEpisodes: List<ResolvedEpisodeMetadata>,
            todayIso: String = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
        ): SeasonSanitizedLayer {
            val canonicalMaxBySeason = LinkedHashMap<Int, Int>()
            for (ep in canonicalEpisodes) {
                if (ep.seasonNumber > 0 && ep.episodeNumber > 0 &&
                    (ep.airDate.isNullOrBlank() || ep.airDate <= todayIso)
                ) {
                    val prev = canonicalMaxBySeason[ep.seasonNumber] ?: 0
                    if (ep.episodeNumber > prev) canonicalMaxBySeason[ep.seasonNumber] = ep.episodeNumber
                }
            }
            for (season in canonicalSeasons) {
                val count = season.episodeCount ?: 0
                if (season.seasonNumber > 0 && count > 0) {
                    val prev = canonicalMaxBySeason[season.seasonNumber] ?: 0
                    if (count > prev) canonicalMaxBySeason[season.seasonNumber] = count
                }
            }
            if (canonicalMaxBySeason.isEmpty()) {
                return SeasonSanitizedLayer(supplementSeasons, supplementEpisodes)
            }

            val suppMaxBySeason = LinkedHashMap<Int, Int>()
            for (ep in supplementEpisodes) {
                if (ep.seasonNumber > 0 && ep.episodeNumber > 0) {
                    val prev = suppMaxBySeason[ep.seasonNumber] ?: 0
                    if (ep.episodeNumber > prev) suppMaxBySeason[ep.seasonNumber] = ep.episodeNumber
                }
            }
            for (season in supplementSeasons) {
                val count = season.episodeCount ?: 0
                if (season.seasonNumber > 0 && count > 0) {
                    val prev = suppMaxBySeason[season.seasonNumber] ?: 0
                    if (count > prev) suppMaxBySeason[season.seasonNumber] = count
                }
            }

            val canonSeasonNums = canonicalMaxBySeason.keys
            val suppPositiveSeasonCount = suppMaxBySeason.keys.size
            val collapsedSeasonCap = LinkedHashMap<Int, Int>()
            for ((seasonNum, canonMax) in canonicalMaxBySeason) {
                if (canonMax <= 0) continue
                val suppMax = suppMaxBySeason[seasonNum] ?: 0
                val isCollapsed = suppMax > canonMax && (
                    canonSeasonNums.any { it > seasonNum } ||
                        (type == VideoMediaType.ANIME && suppPositiveSeasonCount <= 1 && suppMax >= canonMax + 6)
                    )
                if (isCollapsed) {
                    collapsedSeasonCap[seasonNum] = canonMax
                }
            }
            if (collapsedSeasonCap.isEmpty()) {
                return SeasonSanitizedLayer(supplementSeasons, supplementEpisodes)
            }

            val filteredEpisodes = supplementEpisodes.filter { ep ->
                val cap = collapsedSeasonCap[ep.seasonNumber]
                cap == null || ep.episodeNumber <= cap
            }
            val filteredSeasons = supplementSeasons.map { season ->
                val cap = collapsedSeasonCap[season.seasonNumber]
                if (cap == null) {
                    season
                } else {
                    season.copy(
                        episodeCount = season.episodeCount?.coerceAtMost(cap),
                        episodes = season.episodes.filter { it.episodeNumber <= cap }
                    )
                }
            }
            return SeasonSanitizedLayer(filteredSeasons, filteredEpisodes)
        }
    }

    override suspend fun searchTitles(
        query: String,
        type: VideoMediaType?
    ): Result<List<MediaSearchHit>> = withContext(platformIoDispatcher) {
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
