package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.clients.MediaSearchHit
import com.hitarashi.multibox.core.clients.ResolvedMediaMetadata
import com.hitarashi.multibox.core.model.media.CatalogPreviewStore
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.data.database.MediaCatalogMappers
import com.hitarashi.multibox.data.database.MediaTitleEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalAtomicApi::class, ExperimentalTime::class)
class VideoPreviewStateStore {

    val titlePreviews = CatalogPreviewStore<MediaSearchHit, MediaTitleWithStreams>(
        keyOfHit = { hit -> hit.ids.canonicalTitleKey(hit.type) },
        buildModel = { titleKey, hit, existing ->
            if (hit != null) {
                buildPreviewTitleModel(titleKey = titleKey, hit = hit, resolved = null)
            } else {
                existing ?: error("Cannot build preview title without hit for $titleKey")
            }
        }
    )

    val onlinePreviewCreditsFlow = MutableStateFlow<Map<String, MediaCreditsBundle>>(emptyMap())
    val lastCatalogChangeAtMs = AtomicLong(0L)

    fun markCatalogChanged(timestampMs: Long = Clock.System.now().toEpochMilliseconds()) {
        while (true) {
            val prev = lastCatalogChangeAtMs.load()
            if (timestampMs <= prev || lastCatalogChangeAtMs.compareAndSet(prev, timestampMs)) break
        }
    }

    fun buildPreviewTitleModel(
        titleKey: String,
        hit: MediaSearchHit,
        resolved: ResolvedMediaMetadata?
    ): MediaTitleWithStreams {
        val mergedIds = MediaExternalIds(
            tmdb = resolved?.tmdbId ?: hit.ids.tmdb,
            imdb = resolved?.imdbId ?: hit.ids.imdb,
            anilist = resolved?.anilistId ?: hit.ids.anilist,
            mal = resolved?.malId ?: hit.ids.mal,
            tvdb = resolved?.tvdbId ?: hit.ids.tvdb
        ).mergeWith(hit.ids)
        val genres = resolved?.genres.orEmpty()
        val providerRatings = resolved?.providerRatings.orEmpty()
        val artworks = resolved?.artworkOptions.orEmpty()
        val seasons = resolved?.seasons.orEmpty()
        val entity = MediaTitleEntity(
            titleKey = titleKey,
            mediaType = hit.type.wireValue,
            title = resolved?.title?.takeIf { it.isNotBlank() } ?: hit.title,
            originalTitle = resolved?.originalTitle,
            overview = resolved?.overview ?: hit.overview,
            releaseYear = resolved?.releaseYear ?: hit.releaseYear,
            endYear = resolved?.endYear,
            posterUrl = resolved?.posterUrl ?: hit.posterUrl,
            backdropUrl = resolved?.backdropUrl ?: resolved?.bannerUrl ?: hit.posterUrl,
            bannerUrl = resolved?.bannerUrl ?: resolved?.backdropUrl ?: hit.posterUrl,
            logoUrl = resolved?.logoUrl,
            thumbUrl = resolved?.thumbUrl ?: resolved?.backdropUrl ?: hit.posterUrl,
            genresJson = MediaCatalogMappers.encodeGenres(genres),
            rating = resolved?.rating,
            ratingsJson = MediaCatalogMappers.encodeProviderRatings(providerRatings),
            artworkOptionsJson = MediaCatalogMappers.encodeArtworkOptions(artworks),
            seasonsJson = MediaCatalogMappers.encodeSeasons(seasons),
            status = resolved?.status,
            totalEpisodes = resolved?.totalEpisodes,
            tmdbId = mergedIds.tmdb,
            imdbId = mergedIds.imdb,
            anilistId = mergedIds.anilist,
            malId = mergedIds.mal,
            tvdbId = mergedIds.tvdb,
            kitsuId = mergedIds.kitsu,
            shikimoriId = mergedIds.shikimori,
            bangumiId = mergedIds.bangumi,
            metadataFetchedAt = if (resolved != null) Clock.System.now().toEpochMilliseconds() else 0L
        )
        return MediaTitleWithStreams(
            title = entity,
            genres = genres,
            providerRatings = providerRatings,
            artworkOptions = artworks,
            seasonsMetadata = seasons,
            episodes = emptyList(),
            extras = emptyList(),
            latestProgress = null,
            isAvailableInLibrary = false
        )
    }
}
