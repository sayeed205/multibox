package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType

/**
 * Deep seam for resolving series/movie, season-scoped, episode-scoped cast & crew credits,
 * plus full person biographies and filmographies across Trakt and AniList.
 */
interface MediaCreditsClient {
    suspend fun getTitleCredits(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): Result<MediaCreditsBundle?>

    suspend fun getSeasonCredits(
        ids: MediaExternalIds,
        seasonNumber: Int
    ): Result<MediaCreditsBundle?>

    suspend fun getEpisodeCredits(
        ids: MediaExternalIds,
        seasonNumber: Int,
        episodeNumber: Int
    ): Result<MediaCreditsBundle?>

    suspend fun getPersonProfile(
        personKey: String,
        ids: MediaPersonIds? = null
    ): Result<PersonProfile?>
}

object NoOpMediaCreditsClient : MediaCreditsClient {
    override suspend fun getTitleCredits(type: VideoMediaType, ids: MediaExternalIds): Result<MediaCreditsBundle?> =
        Result.success(null)

    override suspend fun getSeasonCredits(ids: MediaExternalIds, seasonNumber: Int): Result<MediaCreditsBundle?> =
        Result.success(null)

    override suspend fun getEpisodeCredits(
        ids: MediaExternalIds,
        seasonNumber: Int,
        episodeNumber: Int
    ): Result<MediaCreditsBundle?> = Result.success(null)

    override suspend fun getPersonProfile(personKey: String, ids: MediaPersonIds?): Result<PersonProfile?> =
        Result.success(null)
}
