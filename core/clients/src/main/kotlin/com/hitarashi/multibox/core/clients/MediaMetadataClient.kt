package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import com.hitarashi.multibox.core.model.media.VideoMediaType

data class ResolvedEpisodeMetadata(
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null,
    val airDate: String? = null,
    val runtimeMinutes: Int? = null,
    val rating: Float? = null
)

data class ResolvedMediaMetadata(
    val title: String,
    val originalTitle: String? = null,
    val overview: String? = null,
    val releaseYear: Int? = null,
    val endYear: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val bannerUrl: String? = null,
    val logoUrl: String? = null,
    val thumbUrl: String? = null,
    val genres: List<String> = emptyList(),
    val rating: Float? = null,
    val status: String? = null,
    val totalEpisodes: Int? = null,
    val tmdbId: String? = null,
    val imdbId: String? = null,
    val anilistId: String? = null,
    val malId: String? = null,
    val tvdbId: String? = null,
    val episodes: List<ResolvedEpisodeMetadata> = emptyList(),
    val seasons: List<MediaSeasonMetadata> = emptyList(),
    val providerRatings: List<MediaProviderRating> = emptyList(),
    val artworkOptions: List<MediaArtworkOption> = emptyList()
)

data class MediaSearchHit(
    val type: VideoMediaType,
    val title: String,
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val overview: String? = null,
    val ids: MediaExternalIds
)

/**
 * Deep seam for movie/show/anime metadata lookup across Radarr, Sonarr SkyHook, Trakt, and AniList.
 */
interface MediaMetadataClient {
    suspend fun resolveMedia(
        type: VideoMediaType,
        ids: MediaExternalIds,
        seasonsNeeded: Set<Int> = emptySet()
    ): Result<ResolvedMediaMetadata?>

    suspend fun searchTitles(
        query: String,
        type: VideoMediaType? = null
    ): Result<List<MediaSearchHit>>
}
