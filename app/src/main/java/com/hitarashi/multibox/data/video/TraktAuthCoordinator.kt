package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.MultiboxClientDefaults
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates Trakt PKCE OAuth (`multibox://oauth/callback/trakt`), watched-history two-way sync
 * against Room [MediaCatalogDao], and flushing the offline scrobble outbox upon connection.
 */
@Singleton
class TraktAuthCoordinator @Inject constructor(
    private val traktClient: TraktClientAdapter,
    private val clientIdProvider: TraktClientIdProvider,
    private val mediaCatalogDao: MediaCatalogDao,
    private val scrobbleCoordinator: MediaScrobbleCoordinator,
    @AppScope private val scope: CoroutineScope
) {
    val authState: StateFlow<TrackerAuthState> = traktClient.authState

    private val _isAuthorizing = MutableStateFlow(false)
    val isAuthorizing: StateFlow<Boolean> = _isAuthorizing.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    init {
        scope.launch {
            runCatching { traktClient.restoreSession(oauthConfig()) }
        }
    }

    private fun oauthConfig(): TrackerOAuthClientConfig = TrackerOAuthClientConfig(
        clientId = clientIdProvider.getClientId(),
        redirectUri = MultiboxClientDefaults.TRAKT_REDIRECT_URI
    )

    suspend fun createAuthorizeUrl(): String {
        _lastError.value = null
        return traktClient.createAuthorizeUrl(oauthConfig())
    }

    fun isTraktRedirectUri(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        return uriString.startsWith(MultiboxClientDefaults.TRAKT_REDIRECT_URI, ignoreCase = true)
    }

    fun handleOAuthCallback(uriString: String) {
        if (_isAuthorizing.value) return
        scope.launch {
            _isAuthorizing.value = true
            _lastError.value = null
            try {
                val result = traktClient.completeAuthorization(uriString, oauthConfig())
                result.onSuccess {
                    scrobbleCoordinator.flushPendingScrobbles()
                }.onFailure { err ->
                    Timber.w(err, "Trakt OAuth completion failed")
                    _lastError.value = err.message ?: "Trakt authorization failed"
                }
            } finally {
                _isAuthorizing.value = false
            }
        }
    }

    suspend fun syncWatchedHistory(): Result<Int> = withContext(Dispatchers.IO) {
        val historyResult = traktClient.pullWatchedHistory()
        val entries = historyResult.getOrElse { return@withContext Result.failure(it) }
        val localTitles = mediaCatalogDao.getAllTitles()
        if (localTitles.isEmpty() || entries.isEmpty()) {
            return@withContext Result.success(0)
        }

        val byTmdb = localTitles.mapNotNull { t -> t.tmdbId?.let { it to t } }.toMap()
        val byImdb = localTitles.mapNotNull { t -> t.imdbId?.let { it to t } }.toMap()
        val byTvdb = localTitles.mapNotNull { t -> t.tvdbId?.let { it to t } }.toMap()

        var marked = 0
        for (entry in entries) {
            val matched = entry.ids.tmdb?.let { byTmdb[it] }
                ?: entry.ids.imdb?.let { byImdb[it] }
                ?: entry.ids.tvdb?.let { byTvdb[it] }
                ?: continue

            val season = entry.seasonNumber ?: 0
            val ep = entry.episodeNumber ?: if (entry.type == VideoMediaType.MOVIE) 1 else continue
            val epKey = "${matched.titleKey}|s${season}e${ep}"
            val existing = mediaCatalogDao.getProgressForEpisode(epKey)
            if (existing?.isWatched == true) continue

            mediaCatalogDao.upsertWatchProgress(
                MediaWatchProgressEntity(
                    episodeKey = epKey,
                    titleKey = matched.titleKey,
                    seasonNumber = season,
                    episodeNumber = ep,
                    positionMs = existing?.durationMs ?: 0L,
                    durationMs = existing?.durationMs ?: 0L,
                    isWatched = true,
                    lastWatchedAt = maxOf(existing?.lastWatchedAt ?: 0L, entry.watchedAtEpochSec * 1_000L),
                    preferredVideoQuality = existing?.preferredVideoQuality,
                    preferredAudioLang = existing?.preferredAudioLang,
                    preferredSubLang = existing?.preferredSubLang
                )
            )
            marked++
        }
        Result.success(marked)
    }

    suspend fun logout(): Result<Unit> = traktClient.logout().onSuccess {
        _lastError.value = null
    }

    fun clearError() {
        _lastError.value = null
    }

    fun hasClientIdConfigured(): Boolean = clientIdProvider.getClientId().isNotBlank()

    fun provider(): MediaTrackerProvider = MediaTrackerProvider.TRAKT
}
