package com.hitarashi.multibox.data.video

import com.hitarashi.multibox.core.clients.MdblistClientIdProvider
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.MultiboxClientDefaults
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.SimklClientIdProvider
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerDeviceCodeSession
import com.hitarashi.multibox.core.clients.TrackerDevicePollResult
import com.hitarashi.multibox.core.clients.TrackerOAuthClientConfig
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.tracker.MdblistClientAdapter
import com.hitarashi.multibox.core.clients.tracker.SimklClientAdapter
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.preferences.TrackerPreferencesRepository
import com.hitarashi.multibox.di.AppScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveDeviceAuthSession(
    val provider: MediaTrackerProvider,
    val session: TrackerDeviceCodeSession,
    val isPolling: Boolean = true,
    val errorMessage: String? = null
)

data class TrackerSyncSummary(
    val pulledWatched: Int = 0,
    val pushedWatched: Int = 0,
    val pulledWatchlist: Int = 0
)

/**
 * Coordinates browser PKCE OAuth, RFC 8628 device-code polling (Simkl & MDBList), session restoration,
 * and configurable two-way watched & watchlist sync across all external tracker adapters.
 */
@Singleton
class ExternalTrackerCoordinator @Inject constructor(
    private val simklClient: SimklClientAdapter,
    private val mdblistClient: MdblistClientAdapter,
    private val traktClient: TraktClientAdapter,
    private val simklClientIdProvider: SimklClientIdProvider,
    private val mdblistClientIdProvider: MdblistClientIdProvider,
    private val traktClientIdProvider: TraktClientIdProvider,
    private val mediaCatalogDao: MediaCatalogDao,
    private val scrobbleCoordinator: MediaScrobbleCoordinator,
    private val trackerPreferencesRepository: TrackerPreferencesRepository,
    @AppScope private val scope: CoroutineScope
) {
    val simklAuthState: StateFlow<TrackerAuthState> = simklClient.authState
    val mdblistAuthState: StateFlow<TrackerAuthState> = mdblistClient.authState

    private val _authorizingProvider = MutableStateFlow<MediaTrackerProvider?>(null)
    val authorizingProvider: StateFlow<MediaTrackerProvider?> = _authorizingProvider.asStateFlow()

    private val _lastError = MutableStateFlow<Pair<MediaTrackerProvider, String>?>(null)
    val lastError: StateFlow<Pair<MediaTrackerProvider, String>?> = _lastError.asStateFlow()

    private val _deviceAuthSession = MutableStateFlow<ActiveDeviceAuthSession?>(null)
    val deviceAuthSession: StateFlow<ActiveDeviceAuthSession?> = _deviceAuthSession.asStateFlow()

    private var devicePollingJob: Job? = null

    init {
        scope.launch {
            runCatching { simklClient.restoreSession(oauthConfig(MediaTrackerProvider.SIMKL)) }
            runCatching { mdblistClient.restoreSession(oauthConfig(MediaTrackerProvider.MDBLIST)) }
        }
    }

    fun clientFor(provider: MediaTrackerProvider): MediaScrobbleClient? = when (provider) {
        MediaTrackerProvider.TRAKT -> traktClient
        MediaTrackerProvider.SIMKL -> simklClient
        MediaTrackerProvider.MDBLIST -> mdblistClient
        MediaTrackerProvider.ANILIST -> scrobbleCoordinator.clientFor(MediaTrackerProvider.ANILIST)
    }

    fun hasClientIdConfigured(provider: MediaTrackerProvider): Boolean = when (provider) {
        MediaTrackerProvider.TRAKT -> traktClientIdProvider.getClientId().isNotBlank()
        MediaTrackerProvider.SIMKL -> simklClientIdProvider.getClientId().isNotBlank()
        MediaTrackerProvider.MDBLIST -> mdblistClientIdProvider.getClientId().isNotBlank()
        MediaTrackerProvider.ANILIST -> false
    }

    private fun oauthConfig(provider: MediaTrackerProvider): TrackerOAuthClientConfig = when (provider) {
        MediaTrackerProvider.TRAKT -> TrackerOAuthClientConfig(
            clientId = traktClientIdProvider.getClientId(),
            redirectUri = MultiboxClientDefaults.TRAKT_REDIRECT_URI
        )
        MediaTrackerProvider.SIMKL -> TrackerOAuthClientConfig(
            clientId = simklClientIdProvider.getClientId(),
            redirectUri = MultiboxClientDefaults.SIMKL_REDIRECT_URI
        )
        MediaTrackerProvider.MDBLIST -> TrackerOAuthClientConfig(
            clientId = mdblistClientIdProvider.getClientId(),
            redirectUri = MultiboxClientDefaults.MDBLIST_REDIRECT_URI
        )
        MediaTrackerProvider.ANILIST -> TrackerOAuthClientConfig(
            clientId = "",
            redirectUri = ""
        )
    }

    suspend fun createAuthorizeUrl(provider: MediaTrackerProvider): String {
        _lastError.value = null
        val client = clientFor(provider) ?: error("Unsupported provider: $provider")
        return client.createAuthorizeUrl(oauthConfig(provider))
    }

    fun providerForRedirectUri(uriString: String?): MediaTrackerProvider? {
        if (uriString.isNullOrBlank()) return null
        return when {
            uriString.startsWith(MultiboxClientDefaults.SIMKL_REDIRECT_URI, ignoreCase = true) -> MediaTrackerProvider.SIMKL
            uriString.startsWith(MultiboxClientDefaults.MDBLIST_REDIRECT_URI, ignoreCase = true) -> MediaTrackerProvider.MDBLIST
            else -> null
        }
    }

    fun handleOAuthCallback(provider: MediaTrackerProvider, uriString: String) {
        if (_authorizingProvider.value == provider) return
        scope.launch {
            _authorizingProvider.value = provider
            _lastError.value = null
            try {
                val client = clientFor(provider) ?: return@launch
                client.completeAuthorization(uriString, oauthConfig(provider))
                    .onSuccess {
                        scrobbleCoordinator.flushPendingScrobbles()
                    }
                    .onFailure { err ->
                        Timber.w(err, "%s OAuth completion failed", provider.displayName)
                        _lastError.value = provider to (err.message ?: "${provider.displayName} authorization failed")
                    }
            } finally {
                if (_authorizingProvider.value == provider) _authorizingProvider.value = null
            }
        }
    }

    fun startDeviceAuthorization(provider: MediaTrackerProvider) {
        val client = clientFor(provider) ?: return
        if (!provider.capabilities.supportsDeviceCodeAuth) return
        devicePollingJob?.cancel()
        scope.launch {
            _authorizingProvider.value = provider
            _lastError.value = null
            val config = oauthConfig(provider)
            val startResult = client.startDeviceAuthorization(config)
            startResult.onSuccess { session ->
                _deviceAuthSession.value = ActiveDeviceAuthSession(
                    provider = provider,
                    session = session,
                    isPolling = true
                )
                startPollingLoop(provider, client, session, config)
            }.onFailure { err ->
                _authorizingProvider.value = null
                _lastError.value = provider to (err.message ?: "Could not start ${provider.displayName} device login")
                _deviceAuthSession.value = null
            }
        }
    }

    private fun startPollingLoop(
        provider: MediaTrackerProvider,
        client: MediaScrobbleClient,
        session: TrackerDeviceCodeSession,
        config: TrackerOAuthClientConfig
    ) {
        devicePollingJob = scope.launch {
            var intervalMs = session.intervalSeconds.coerceIn(3, 15) * 1_000L
            val deadlineMs = System.currentTimeMillis() + (session.expiresInSeconds.coerceAtLeast(60) * 1_000L)
            while (isActive && System.currentTimeMillis() < deadlineMs) {
                delay(intervalMs)
                when (val poll = client.pollDeviceAuthorization(session, config)) {
                    is TrackerDevicePollResult.Connected -> {
                        _deviceAuthSession.value = null
                        _authorizingProvider.value = null
                        scrobbleCoordinator.flushPendingScrobbles()
                        return@launch
                    }
                    TrackerDevicePollResult.Pending -> Unit
                    TrackerDevicePollResult.SlowDown -> {
                        intervalMs = (intervalMs + 5_000L).coerceAtMost(30_000L)
                    }
                    TrackerDevicePollResult.Expired -> {
                        _deviceAuthSession.value = ActiveDeviceAuthSession(
                            provider = provider,
                            session = session,
                            isPolling = false,
                            errorMessage = "Device code expired. Please try again."
                        )
                        _authorizingProvider.value = null
                        return@launch
                    }
                    is TrackerDevicePollResult.Failed -> {
                        _deviceAuthSession.value = ActiveDeviceAuthSession(
                            provider = provider,
                            session = session,
                            isPolling = false,
                            errorMessage = poll.message
                        )
                        _authorizingProvider.value = null
                        return@launch
                    }
                }
            }
            if (isActive) {
                _deviceAuthSession.value = ActiveDeviceAuthSession(
                    provider = provider,
                    session = session,
                    isPolling = false,
                    errorMessage = "Device authorization timed out."
                )
                _authorizingProvider.value = null
            }
        }
    }

    fun cancelDeviceAuthorization() {
        devicePollingJob?.cancel()
        devicePollingJob = null
        _deviceAuthSession.value = null
        _authorizingProvider.value = null
    }

    suspend fun syncProviderTwoWay(provider: MediaTrackerProvider): Result<TrackerSyncSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val client = clientFor(provider) ?: error("Unsupported tracker: $provider")
                if (client.authState.value !is TrackerAuthState.Connected) {
                    return@runCatching TrackerSyncSummary()
                }
                val prefs = trackerPreferencesRepository.getPreferences(provider)
                val caps = provider.capabilities
                val localTitles = mediaCatalogDao.getAllTitles()
                if (localTitles.isEmpty()) return@runCatching TrackerSyncSummary()

                val byTmdb = localTitles.mapNotNull { t -> t.tmdbId?.let { it to t } }.toMap()
                val byImdb = localTitles.mapNotNull { t -> t.imdbId?.lowercase()?.let { it to t } }.toMap()
                val byTvdb = localTitles.mapNotNull { t -> t.tvdbId?.let { it to t } }.toMap()
                val byAnilist = localTitles.mapNotNull { t -> t.anilistId?.let { it to t } }.toMap()
                val byMal = localTitles.mapNotNull { t -> t.malId?.let { it to t } }.toMap()

                fun matchTitle(ids: MediaExternalIds) =
                    ids.tmdb?.let { byTmdb[it] }
                        ?: ids.imdb?.lowercase()?.let { byImdb[it] }
                        ?: ids.tvdb?.let { byTvdb[it] }
                        ?: ids.anilist?.let { byAnilist[it] }
                        ?: ids.mal?.let { byMal[it] }

                var pulledWatched = 0
                val remoteWatchedKeys = HashSet<String>()
                if ((prefs.twoWayWatchedPull && caps.supportsTwoWayWatchedPull) ||
                    (prefs.pushWatchedEnabled && caps.supportsWatchedPush)
                ) {
                    val remoteEntries = client.pullWatchedHistory().getOrElse { err ->
                        if (prefs.twoWayWatchedPull) throw err else emptyList()
                    }
                    for (entry in remoteEntries) {
                        val matched = matchTitle(entry.ids) ?: continue
                        val season = entry.seasonNumber ?: 0
                        val ep = entry.episodeNumber ?: if (entry.type == VideoMediaType.MOVIE) 1 else continue
                        val epKey = "${matched.titleKey}|s${season}e${ep}"
                        remoteWatchedKeys += epKey
                        if (matched.mediaType == VideoMediaType.MOVIE.wireValue) {
                            remoteWatchedKeys += "${matched.titleKey}|movie"
                        }

                        if (prefs.twoWayWatchedPull && caps.supportsTwoWayWatchedPull) {
                            val existing = mediaCatalogDao.getProgressForEpisode(epKey)
                            if (existing?.isWatched != true) {
                                mediaCatalogDao.upsertWatchProgress(
                                    MediaWatchProgressEntity(
                                        episodeKey = epKey,
                                        titleKey = matched.titleKey,
                                        seasonNumber = season,
                                        episodeNumber = ep,
                                        positionMs = existing?.durationMs ?: 0L,
                                        durationMs = existing?.durationMs ?: 0L,
                                        isWatched = true,
                                        lastWatchedAt = maxOf(
                                            existing?.lastWatchedAt ?: 0L,
                                            entry.watchedAtEpochSec * 1_000L
                                        ),
                                        preferredVideoQuality = existing?.preferredVideoQuality,
                                        preferredAudioLang = existing?.preferredAudioLang,
                                        preferredSubLang = existing?.preferredSubLang
                                    )
                                )
                                pulledWatched++
                            }
                        }
                    }
                }

                var pushedWatched = 0
                if (prefs.pushWatchedEnabled && caps.supportsWatchedPush) {
                    val titleByKey = localTitles.associateBy { it.titleKey }
                    val localWatched = mediaCatalogDao.getAllWatchedProgress()
                    val toPush = localWatched.mapNotNull { prog ->
                        if (prog.episodeKey in remoteWatchedKeys) return@mapNotNull null
                        val title = titleByKey[prog.titleKey] ?: return@mapNotNull null
                        val type = VideoMediaType.fromWire(title.mediaType) ?: return@mapNotNull null
                        val ids = MediaExternalIds(
                            tmdb = title.tmdbId,
                            imdb = title.imdbId,
                            anilist = title.anilistId,
                            mal = title.malId,
                            tvdb = title.tvdbId
                        )
                        if (!ids.hasAnyId) return@mapNotNull null
                        RemoteWatchedEntry(
                            ids = ids,
                            type = type,
                            seasonNumber = if (type == VideoMediaType.MOVIE) null else prog.seasonNumber,
                            episodeNumber = if (type == VideoMediaType.MOVIE) null else prog.episodeNumber,
                            watchedAtEpochSec = (prog.lastWatchedAt / 1_000L).coerceAtLeast(1L)
                        )
                    }
                    if (toPush.isNotEmpty()) {
                        pushedWatched = client.pushWatchedHistory(toPush).getOrDefault(0)
                    }
                }

                var pulledWatchlist = 0
                if (prefs.watchlistSyncEnabled && caps.supportsWatchlistSync) {
                    val remoteWatchlist = client.pullWatchlist().getOrDefault(emptyList())
                    val remoteTitleKeys = HashSet<String>()
                    for (wl in remoteWatchlist) {
                        val matched = matchTitle(wl.ids) ?: continue
                        remoteTitleKeys += matched.titleKey
                        if (!matched.isWatchlist) {
                            mediaCatalogDao.setTitleWatchlist(matched.titleKey, true)
                            pulledWatchlist++
                        }
                    }
                    for (localWl in localTitles) {
                        if (!localWl.isWatchlist || localWl.titleKey in remoteTitleKeys) continue
                        val type = VideoMediaType.fromWire(localWl.mediaType) ?: continue
                        val ids = MediaExternalIds(
                            tmdb = localWl.tmdbId,
                            imdb = localWl.imdbId,
                            anilist = localWl.anilistId,
                            mal = localWl.malId,
                            tvdb = localWl.tvdbId
                        )
                        if (ids.hasAnyId) {
                            runCatching { client.syncWatchlistItem(type, ids, inWatchlist = true) }
                        }
                    }
                }

                TrackerSyncSummary(
                    pulledWatched = pulledWatched,
                    pushedWatched = pushedWatched,
                    pulledWatchlist = pulledWatchlist
                )
            }
        }

    suspend fun syncAllConnectedTwoWay(): TrackerSyncSummary = withContext(Dispatchers.IO) {
        var pulledW = 0
        var pushedW = 0
        var pulledWl = 0
        for (provider in listOf(MediaTrackerProvider.TRAKT, MediaTrackerProvider.SIMKL, MediaTrackerProvider.MDBLIST)) {
            val client = clientFor(provider) ?: continue
            if (client.authState.value !is TrackerAuthState.Connected) continue
            syncProviderTwoWay(provider).onSuccess { res ->
                pulledW += res.pulledWatched
                pushedW += res.pushedWatched
                pulledWl += res.pulledWatchlist
            }.onFailure { err ->
                Timber.w(err, "Two-way sync failed for %s", provider.id)
            }
        }
        TrackerSyncSummary(pulledW, pushedW, pulledWl)
    }

    suspend fun logout(provider: MediaTrackerProvider): Result<Unit> {
        val client = clientFor(provider) ?: return Result.success(Unit)
        return client.logout().onSuccess {
            if (_lastError.value?.first == provider) _lastError.value = null
        }
    }

    fun clearError(provider: MediaTrackerProvider? = null) {
        if (provider == null || _lastError.value?.first == provider) {
            _lastError.value = null
        }
    }
}
