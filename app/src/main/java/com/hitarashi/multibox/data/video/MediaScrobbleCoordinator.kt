package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.ReadingScrobbleEvent
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.PendingMediaScrobbleEntity
import com.hitarashi.multibox.data.preferences.TrackerPreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-safe scrobble outbox & sync coordinator across all connected
 * [MediaScrobbleClient] adapters (`Trakt`, `Simkl`, `MDBList`, `AniList`, `MyAnimeList`,
 * `Kitsu`, `MangaUpdates`, `Shikimori`, `Bangumi`, `MangaDex`), honoring per-provider
 * capabilities and [TrackerPreferencesRepository] toggles.
 */
@Singleton
class MediaScrobbleCoordinator @Inject constructor(
    private val clients: Set<@JvmSuppressWildcards MediaScrobbleClient>,
    private val mediaCatalogDao: MediaCatalogDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val trackerPreferencesRepository: TrackerPreferencesRepository
) {
    private val flushMutex = Mutex()
    private val clientByProvider = clients.associateBy { it.provider }

    fun clientFor(provider: MediaTrackerProvider): MediaScrobbleClient? = clientByProvider[provider]

    fun allClients(): Collection<MediaScrobbleClient> = clients

    suspend fun enqueueScrobble(event: MediaScrobbleEvent): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        var queued = 0
        for (client in clients) {
            if (client.authState.value !is TrackerAuthState.Connected) continue
            val caps = client.provider.capabilities
            if (!caps.supportsScrobble || !caps.supportsVideo) continue
            val prefs = trackerPreferencesRepository.getPreferences(client.provider)
            if (!prefs.scrobbleEnabled) continue
            mediaCatalogDao.enqueuePendingScrobble(
                PendingMediaScrobbleEntity(
                    provider = client.provider.id,
                    mediaType = event.type.wireValue,
                    tmdbId = event.ids.tmdb,
                    imdbId = event.ids.imdb,
                    anilistId = event.ids.anilist,
                    malId = event.ids.mal,
                    tvdbId = event.ids.tvdb,
                    seasonNumber = event.seasonNumber,
                    episodeNumber = event.episodeNumber,
                    progressPercent = event.progressPercent,
                    watchedAtEpochSec = event.watchedAtEpochSec,
                    isCompleted = event.isCompleted,
                    createdAtMs = now
                )
            )
            queued++
        }
        if (queued > 0 && !userPreferencesRepository.offlineModeEnabledFlow.first()) {
            flushPendingScrobbles()
        }
        queued
    }

    suspend fun scrobbleReading(event: ReadingScrobbleEvent): Int = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext 0
        var synced = 0
        for (client in clients) {
            if (client.authState.value !is TrackerAuthState.Connected) continue
            val caps = client.provider.capabilities
            if (!caps.supportsScrobble || !caps.supportsReadings) continue
            val prefs = trackerPreferencesRepository.getPreferences(client.provider)
            if (!prefs.scrobbleEnabled) continue
            client.scrobbleReading(event)
                .onSuccess { synced++ }
                .onFailure { Timber.w(it, "Reading scrobble failed for %s", client.provider.id) }
        }
        synced
    }

    suspend fun syncWatchlistAcrossConnected(
        type: VideoMediaType,
        ids: MediaExternalIds,
        inWatchlist: Boolean
    ) = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext
        for (client in clients) {
            if (client.authState.value !is TrackerAuthState.Connected) continue
            val caps = client.provider.capabilities
            if (!caps.supportsWatchlistSync || !caps.supportsVideo) continue
            val prefs = trackerPreferencesRepository.getPreferences(client.provider)
            if (!prefs.watchlistSyncEnabled) continue
            runCatching { client.syncWatchlistItem(type, ids, inWatchlist).getOrThrow() }
                .onFailure { Timber.w(it, "Watchlist sync failed for %s", client.provider.id) }
        }
    }

    suspend fun syncReadingPlanAcrossConnected(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ) = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext
        for (client in clients) {
            if (client.authState.value !is TrackerAuthState.Connected) continue
            val caps = client.provider.capabilities
            if (!caps.supportsWatchlistSync || !caps.supportsReadings) continue
            val prefs = trackerPreferencesRepository.getPreferences(client.provider)
            if (!prefs.watchlistSyncEnabled) continue
            runCatching { client.syncReadingPlan(type, ids, planned).getOrThrow() }
                .onFailure { Timber.w(it, "Reading plan sync failed for %s", client.provider.id) }
        }
    }

    suspend fun pushRatingAcrossConnected(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ) = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext
        for (client in clients) {
            if (client.authState.value !is TrackerAuthState.Connected) continue
            val caps = client.provider.capabilities
            if (!caps.supportsRatingSync || !caps.supportsVideo) continue
            val prefs = trackerPreferencesRepository.getPreferences(client.provider)
            if (!prefs.ratingSyncEnabled) continue
            runCatching { client.pushRating(type, ids, ratingOutOfTen).getOrThrow() }
                .onFailure { Timber.w(it, "Rating sync failed for %s", client.provider.id) }
        }
    }

    suspend fun pushReadingRatingAcrossConnected(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ) = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext
        for (client in clients) {
            if (client.authState.value !is TrackerAuthState.Connected) continue
            val caps = client.provider.capabilities
            if (!caps.supportsRatingSync || !caps.supportsReadings) continue
            val prefs = trackerPreferencesRepository.getPreferences(client.provider)
            if (!prefs.ratingSyncEnabled) continue
            runCatching { client.pushReadingRating(type, ids, ratingOutOfTen).getOrThrow() }
                .onFailure { Timber.w(it, "Reading rating sync failed for %s", client.provider.id) }
        }
    }

    suspend fun flushPendingScrobbles(): Int = withContext(Dispatchers.IO) {
        if (userPreferencesRepository.offlineModeEnabledFlow.first()) return@withContext 0
        flushMutex.withLock {
            val pending = mediaCatalogDao.getPendingScrobbles(limit = 50)
            var flushed = 0
            for (item in pending) {
                val provider = MediaTrackerProvider.entries.firstOrNull { it.id == item.provider }
                val client = provider?.let(clientByProvider::get)
                if (client == null || client.authState.value !is TrackerAuthState.Connected) {
                    continue
                }
                val type = VideoMediaType.fromWire(item.mediaType) ?: run {
                    mediaCatalogDao.deletePendingScrobble(item.id)
                    continue
                }
                val event = MediaScrobbleEvent(
                    type = type,
                    ids = MediaExternalIds(
                        tmdb = item.tmdbId,
                        imdb = item.imdbId,
                        anilist = item.anilistId,
                        mal = item.malId,
                        tvdb = item.tvdbId
                    ),
                    seasonNumber = item.seasonNumber,
                    episodeNumber = item.episodeNumber,
                    progressPercent = item.progressPercent,
                    watchedAtEpochSec = item.watchedAtEpochSec,
                    isCompleted = item.isCompleted
                )
                client.scrobble(event)
                    .onSuccess {
                        mediaCatalogDao.deletePendingScrobble(item.id)
                        flushed++
                    }
                    .onFailure { err ->
                        Timber.w(err, "Pending scrobble failed (provider=%s, attempt=%d)", item.provider, item.attempts)
                        if (item.attempts >= MAX_RETRY_ATTEMPTS) {
                            mediaCatalogDao.deletePendingScrobble(item.id)
                        } else {
                            mediaCatalogDao.incrementPendingScrobbleAttempts(item.id)
                        }
                    }
            }
            flushed
        }
    }

    private companion object {
        const val MAX_RETRY_ATTEMPTS = 5
    }
}
