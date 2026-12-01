package com.hitarashi.multibox.core.clients.metadata

import com.hitarashi.multibox.core.clients.MediaCreditsClient
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaPersonIds
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CompositeMediaCreditsClient @Inject constructor(
    private val traktCreditsAdapter: TraktCreditsAdapter,
    private val aniListCreditsAdapter: AniListCreditsAdapter
) : MediaCreditsClient {

    override suspend fun getTitleCredits(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): Result<MediaCreditsBundle?> = withContext(Dispatchers.IO) {
        runCatching {
            val trakt = if (!ids.imdb.isNullOrBlank() || !ids.tmdb.isNullOrBlank() || !ids.tvdb.isNullOrBlank()) {
                traktCreditsAdapter.getTitleCredits(type, ids)
            } else {
                null
            }
            if (trakt != null && !trakt.isEmpty) {
                return@runCatching trakt
            }
            if (type == VideoMediaType.ANIME) {
                return@runCatching aniListCreditsAdapter.getAnimeCredits(ids)
            }
            null
        }
    }

    override suspend fun getSeasonCredits(
        ids: MediaExternalIds,
        seasonNumber: Int
    ): Result<MediaCreditsBundle?> = withContext(Dispatchers.IO) {
        runCatching {
            if (seasonNumber < 0) return@runCatching null
            traktCreditsAdapter.getSeasonCredits(ids, seasonNumber)
        }
    }

    override suspend fun getEpisodeCredits(
        ids: MediaExternalIds,
        seasonNumber: Int,
        episodeNumber: Int
    ): Result<MediaCreditsBundle?> = withContext(Dispatchers.IO) {
        runCatching {
            if (seasonNumber < 0 || episodeNumber <= 0) return@runCatching null
            traktCreditsAdapter.getEpisodeCredits(ids, seasonNumber, episodeNumber)
        }
    }

    override suspend fun getPersonProfile(
        personKey: String,
        ids: MediaPersonIds?
    ): Result<PersonProfile?> = withContext(Dispatchers.IO) {
        runCatching {
            if (personKey.startsWith("anilist:") || (ids != null && !ids.anilist.isNullOrBlank() && ids.trakt.isNullOrBlank() && ids.tmdb.isNullOrBlank() && ids.imdb.isNullOrBlank())) {
                return@runCatching aniListCreditsAdapter.getStaffProfile(personKey, ids)
            }
            traktCreditsAdapter.getPersonProfile(personKey, ids)
                ?: aniListCreditsAdapter.getStaffProfile(personKey, ids)
        }
    }
}
