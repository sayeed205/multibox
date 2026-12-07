package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TrackerCapabilities
import com.hitarashi.multibox.core.clients.TrackerPasswordCredentials
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.listenbrainz.InvalidServerUrlException
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzRepository
import com.hitarashi.multibox.data.preferences.ListenBrainzPreferencesRepository
import com.hitarashi.multibox.data.preferences.TrackerPreferencesRepository
import com.hitarashi.multibox.data.preferences.TrackerProviderPreferences
import com.hitarashi.multibox.data.telegram.TelegramBotCoordinator
import com.hitarashi.multibox.data.video.ActiveDeviceAuthSession
import com.hitarashi.multibox.data.video.ExternalTrackerCoordinator
import com.hitarashi.multibox.data.video.MediaScrobbleCoordinator
import com.hitarashi.multibox.data.video.TraktAuthCoordinator
import com.hitarashi.multibox.presentation.components.TelegramBotSetupStateHolder
import com.hitarashi.multibox.presentation.components.TelegramBotSetupUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val PROFILE_STATS_POLL_MS = 20_000L

enum class ServiceCategory(val label: String) {
    MUSIC("Music Scrobbling"),
    VIDEO("Movies & TV Trackers"),
    ANIME_AND_READINGS("Anime & Readings Trackers")
}

enum class ExternalServiceAccount(
    val trackerProvider: MediaTrackerProvider?,
    val category: ServiceCategory
) {
    LISTENBRAINZ(null, ServiceCategory.MUSIC),
    TRAKT(MediaTrackerProvider.TRAKT, ServiceCategory.VIDEO),
    SIMKL(MediaTrackerProvider.SIMKL, ServiceCategory.VIDEO),
    MDBLIST(MediaTrackerProvider.MDBLIST, ServiceCategory.VIDEO),
    ANILIST(MediaTrackerProvider.ANILIST, ServiceCategory.ANIME_AND_READINGS),
    MAL(MediaTrackerProvider.MAL, ServiceCategory.ANIME_AND_READINGS),
    KITSU(MediaTrackerProvider.KITSU, ServiceCategory.ANIME_AND_READINGS),
    MANGAUPDATES(MediaTrackerProvider.MANGAUPDATES, ServiceCategory.ANIME_AND_READINGS),
    SHIKIMORI(MediaTrackerProvider.SHIKIMORI, ServiceCategory.ANIME_AND_READINGS),
    BANGUMI(MediaTrackerProvider.BANGUMI, ServiceCategory.ANIME_AND_READINGS),
    MANGADEX(MediaTrackerProvider.MANGADEX, ServiceCategory.ANIME_AND_READINGS);

    fun toTrackerProvider(): MediaTrackerProvider? = trackerProvider

    companion object {
        fun fromProvider(provider: MediaTrackerProvider): ExternalServiceAccount =
            entries.first { it.trackerProvider == provider }
    }
}

data class ExternalAccountUiModel(
    val service: ExternalServiceAccount,
    val title: String,
    val accountLabel: String,
    val syncedContentLabel: String,
    val isLoggingOut: Boolean
)

data class ListenBrainzUiModel(
    val userName: String?,
    val pendingCount: Int,
    val needsReauth: Boolean,
    val serverUrl: String?,
    val statsState: ListenBrainzStatsUiState,
    val scrobbleLocal: Boolean
)

data class VideoTrackerAccountUiModel(
    val service: ExternalServiceAccount,
    val provider: MediaTrackerProvider,
    val username: String,
    val capabilities: TrackerCapabilities,
    val preferences: TrackerProviderPreferences,
    val isSyncingHistory: Boolean,
    val statusMessage: String?
)

sealed interface ListenBrainzStatsUiState {
    /** First fetch is in flight — show skeleton placeholders. */
    data object Loading : ListenBrainzStatsUiState

    /** The connected server doesn't expose profile endpoints (Maloja) — show nothing. */
    data object Unavailable : ListenBrainzStatsUiState

    data class Loaded(val stats: com.hitarashi.multibox.core.clients.ListenBrainzProfileStats) : ListenBrainzStatsUiState
}

sealed interface ListenBrainzConnectState {
    data object Idle : ListenBrainzConnectState
    data object Connecting : ListenBrainzConnectState
    data object Success : ListenBrainzConnectState
    data class Failed(val invalidUrl: Boolean = false) : ListenBrainzConnectState
}

sealed interface TrackerSignInState {
    data object Idle : TrackerSignInState
    data object Submitting : TrackerSignInState
    data object Success : TrackerSignInState
    data class Failed(val message: String) : TrackerSignInState
}

data class AccountsUiState(
    val connectedAccounts: List<ExternalAccountUiModel> = emptyList(),
    val disconnectedServices: ImmutableList<ExternalServiceAccount> = persistentListOf(),
    val listenBrainz: ListenBrainzUiModel? = null,
    val videoTrackers: Map<ExternalServiceAccount, VideoTrackerAccountUiModel> = emptyMap(),
    val authorizingTracker: ExternalServiceAccount? = null,
    val deviceAuthSession: ActiveDeviceAuthSession? = null,
    val trackerError: String? = null,
    val isTelegramConnected: Boolean = false,
    val telegramAccountLabel: String? = null,
    val telegramUser: TelegramSessionUser? = null,
    val telegramLiveProfileMusicEnabled: Boolean = false,
    val cachedAppleTracksCount: Int = 0,
    val cachedTelegramVariantsCount: Int = 0
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val listenBrainzRepository: ListenBrainzRepository,
    private val listenBrainzPreferences: ListenBrainzPreferencesRepository,
    private val trackerPreferencesRepository: TrackerPreferencesRepository,
    private val userPreferencesRepository: com.hitarashi.multibox.data.preferences.UserPreferencesRepository,
    private val telegramAuthGateway: TelegramAuthGateway,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val telegramBotCoordinator: TelegramBotCoordinator,
    private val traktAuthCoordinator: TraktAuthCoordinator,
    private val externalTrackerCoordinator: ExternalTrackerCoordinator,
    private val scrobbleCoordinator: MediaScrobbleCoordinator
) : ViewModel() {

    private val botSetupStateHolder = TelegramBotSetupStateHolder(
        botCoordinator = telegramBotCoordinator,
        scope = viewModelScope
    )
    val botSetupState: StateFlow<TelegramBotSetupUiState> = botSetupStateHolder.state

    private val loggingOutServices = MutableStateFlow<Set<ExternalServiceAccount>>(emptySet())
    private val syncingTrackers = MutableStateFlow<Set<MediaTrackerProvider>>(emptySet())
    private val trackerStatusMessages = MutableStateFlow<Map<MediaTrackerProvider, String>>(emptyMap())

    private val _trackerSignInState = MutableStateFlow<TrackerSignInState>(TrackerSignInState.Idle)
    val trackerSignInState: StateFlow<TrackerSignInState> = _trackerSignInState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val listenBrainzStatsFlow = listenBrainzRepository.accountState
        .map { it.isConnected to it.userName }
        .distinctUntilChanged()
        .flatMapLatest { (connected, userName) ->
            if (!connected || userName.isNullOrBlank()) {
                flowOf(ListenBrainzStatsUiState.Unavailable)
            } else {
                flow<ListenBrainzStatsUiState> {
                    emit(ListenBrainzStatsUiState.Loading)
                    var lastLoaded: com.hitarashi.multibox.core.clients.ListenBrainzProfileStats? = null
                    while (true) {
                        val stats = listenBrainzRepository.fetchProfileStats() ?: lastLoaded
                        if (stats != null) {
                            lastLoaded = stats
                            emit(ListenBrainzStatsUiState.Loaded(stats))
                        } else {
                            emit(ListenBrainzStatsUiState.Unavailable)
                        }
                        delay(PROFILE_STATS_POLL_MS)
                    }
                }
            }
        }

    private val listenBrainzStateFlow = combine(
        listenBrainzRepository.accountState,
        listenBrainzRepository.pendingListenCount,
        listenBrainzStatsFlow,
        listenBrainzPreferences.scrobbleLocalFlow
    ) { account, pendingCount, statsState, local ->
        if (account.isConnected) {
            ListenBrainzUiModel(
                userName = account.userName,
                pendingCount = pendingCount,
                needsReauth = account.needsReauth,
                serverUrl = account.serverUrl,
                statsState = statsState,
                scrobbleLocal = local
            )
        } else {
            null
        }
    }

    private val trackerAuthSliceFlow = combine(
        traktAuthCoordinator.authState,
        externalTrackerCoordinator.allAuthStates,
        combine(
            traktAuthCoordinator.isAuthorizing,
            externalTrackerCoordinator.authorizingProvider,
            traktAuthCoordinator.lastError,
            externalTrackerCoordinator.lastError,
            externalTrackerCoordinator.deviceAuthSession
        ) { traktAuth, extAuth, traktErr, extErr, deviceSession ->
            AuthMetaSlice(traktAuth, extAuth, traktErr, extErr, deviceSession)
        },
        combine(
            trackerPreferencesRepository.allPreferencesFlow,
            syncingTrackers,
            trackerStatusMessages
        ) { prefs, syncing, status ->
            SyncMetaSlice(prefs, syncing, status)
        }
    ) { traktAuth, allStates, authMeta, syncMeta ->
        TrackersSlice(
            authStates = allStates + (MediaTrackerProvider.TRAKT to traktAuth),
            authMeta = authMeta,
            syncMeta = syncMeta
        )
    }

    private val _listenBrainzConnectState =
        MutableStateFlow<ListenBrainzConnectState>(ListenBrainzConnectState.Idle)
    val listenBrainzConnectState: StateFlow<ListenBrainzConnectState> =
        _listenBrainzConnectState.asStateFlow()

    val uiState: StateFlow<AccountsUiState> = combine(
        listenBrainzStateFlow,
        loggingOutServices,
        telegramAuthGateway.authState,
        combine(
            telegramAuthGateway.currentUser,
            appleCatalogRepository.observeCachedTrackCount(),
            appleCatalogRepository.observeVariantCount(),
            userPreferencesRepository.telegramLiveProfileMusicEnabledFlow
        ) { user, tracks, variants, liveProfile -> TelegramCountsSlice(user, tracks, variants, liveProfile) },
        trackerAuthSliceFlow
    ) { listenBrainz, activeLogouts, tgAuthState, tgCounts, trackers ->
        val trackerServices = ExternalServiceAccount.entries.filter { it.trackerProvider != null }

        val videoTrackerModels = buildMap {
            for (service in trackerServices) {
                val provider = service.toTrackerProvider() ?: continue
                val connected = trackers.authStates[provider] as? TrackerAuthState.Connected ?: continue
                put(
                    service,
                    VideoTrackerAccountUiModel(
                        service = service,
                        provider = provider,
                        username = connected.username,
                        capabilities = provider.capabilities,
                        preferences = trackers.syncMeta.prefs[provider] ?: TrackerProviderPreferences(),
                        isSyncingHistory = provider in trackers.syncMeta.syncing,
                        statusMessage = trackers.syncMeta.status[provider]
                    )
                )
            }
        }

        val connectedAccounts = buildList {
            if (listenBrainz != null) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.LISTENBRAINZ,
                        title = "ListenBrainz",
                        accountLabel = listenBrainz.userName
                            ?.takeIf { it.isNotBlank() }
                            ?: "ListenBrainz account connected",
                        syncedContentLabel = if (listenBrainz.pendingCount > 0) {
                            formatCount(
                                count = listenBrainz.pendingCount,
                                singular = "queued listen",
                                plural = "queued listens"
                            )
                        } else {
                            "Scrobbling listens as you play"
                        },
                        isLoggingOut = ExternalServiceAccount.LISTENBRAINZ in activeLogouts
                    )
                )
            }
            for (service in trackerServices) {
                val model = videoTrackerModels[service] ?: continue
                val prefs = model.preferences
                val activeFeatures = buildList {
                    if (prefs.scrobbleEnabled) add("scrobble")
                    if (prefs.pushWatchedEnabled || prefs.twoWayWatchedPull) {
                        add(if (model.capabilities.supportsReadings && !model.capabilities.supportsVideo) "chapters" else "history")
                    }
                    if (prefs.watchlistSyncEnabled) {
                        add(if (model.capabilities.supportsReadings && !model.capabilities.supportsVideo) "reading list" else "watchlist")
                    }
                    if (prefs.ratingSyncEnabled) add("ratings")
                }
                val summary = if (activeFeatures.isEmpty()) {
                    "Connected (sync paused)"
                } else {
                    "Syncing ${activeFeatures.joinToString(" · ")}"
                }
                add(
                    ExternalAccountUiModel(
                        service = service,
                        title = model.provider.displayName,
                        accountLabel = model.username,
                        syncedContentLabel = summary,
                        isLoggingOut = service in activeLogouts
                    )
                )
            }
        }

        val disconnectedServices = buildList {
            if (listenBrainz == null) add(ExternalServiceAccount.LISTENBRAINZ)
            for (service in trackerServices) {
                val provider = service.toTrackerProvider() ?: continue
                if (service !in videoTrackerModels) {
                    val allowDisplay = externalTrackerCoordinator.hasClientIdConfigured(provider) ||
                        service.category == ServiceCategory.ANIME_AND_READINGS
                    if (allowDisplay) add(service)
                }
            }
        }

        val authProvider = when {
            trackers.authMeta.traktAuthorizing -> ExternalServiceAccount.TRAKT
            trackers.authMeta.extAuthorizing != null ->
                ExternalServiceAccount.fromProvider(trackers.authMeta.extAuthorizing)
            else -> null
        }

        AccountsUiState(
            connectedAccounts = connectedAccounts,
            disconnectedServices = disconnectedServices.toImmutableList(),
            listenBrainz = listenBrainz,
            videoTrackers = videoTrackerModels,
            authorizingTracker = authProvider,
            deviceAuthSession = trackers.authMeta.deviceSession,
            trackerError = trackers.authMeta.traktError ?: trackers.authMeta.extError?.second,
            isTelegramConnected = tgAuthState is TelegramAuthState.Ready,
            telegramAccountLabel = tgCounts.user?.displayName,
            telegramUser = tgCounts.user,
            telegramLiveProfileMusicEnabled = tgCounts.liveProfileMusic,
            cachedAppleTracksCount = tgCounts.tracks,
            cachedTelegramVariantsCount = tgCounts.variants
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun hasBuildTimeBrowserOAuth(service: ExternalServiceAccount): Boolean {
        val provider = service.toTrackerProvider() ?: return false
        return externalTrackerCoordinator.hasBuildTimeBrowserOAuth(provider)
    }

    fun requestTrackerAuthorizeUrl(
        service: ExternalServiceAccount,
        overrideClientId: String = "",
        overrideClientSecret: String = "",
        onReady: (String) -> Unit
    ) {
        viewModelScope.launch {
            val provider = service.toTrackerProvider() ?: return@launch
            runCatching {
                if (provider == MediaTrackerProvider.TRAKT) {
                    traktAuthCoordinator.createAuthorizeUrl()
                } else {
                    externalTrackerCoordinator.createAuthorizeUrl(provider, overrideClientId, overrideClientSecret)
                }
            }.onSuccess(onReady)
        }
    }

    fun signInTrackerWithPassword(
        service: ExternalServiceAccount,
        username: String,
        password: String,
        clientId: String = "",
        clientSecret: String = ""
    ) {
        val provider = service.toTrackerProvider() ?: return
        if (_trackerSignInState.value == TrackerSignInState.Submitting) return
        viewModelScope.launch {
            _trackerSignInState.value = TrackerSignInState.Submitting
            val result = externalTrackerCoordinator.signInWithPassword(
                provider = provider,
                credentials = TrackerPasswordCredentials(
                    username = username,
                    password = password,
                    clientId = clientId,
                    clientSecret = clientSecret
                )
            )
            _trackerSignInState.value = result.fold(
                onSuccess = { TrackerSignInState.Success },
                onFailure = { TrackerSignInState.Failed(it.message ?: "${provider.displayName} sign-in failed") }
            )
        }
    }

    fun completeManualTrackerToken(
        service: ExternalServiceAccount,
        tokenOrCallbackUri: String,
        clientId: String = "",
        clientSecret: String = ""
    ) {
        val provider = service.toTrackerProvider() ?: return
        if (_trackerSignInState.value == TrackerSignInState.Submitting) return
        viewModelScope.launch {
            _trackerSignInState.value = TrackerSignInState.Submitting
            val result = externalTrackerCoordinator.completeManualTokenOrCode(
                provider = provider,
                tokenOrCallbackUri = tokenOrCallbackUri,
                overrideClientId = clientId,
                overrideClientSecret = clientSecret
            )
            _trackerSignInState.value = result.fold(
                onSuccess = { TrackerSignInState.Success },
                onFailure = { TrackerSignInState.Failed(it.message ?: "${provider.displayName} token rejected") }
            )
        }
    }

    fun resetTrackerSignInState() {
        _trackerSignInState.value = TrackerSignInState.Idle
    }

    fun startDeviceCodeAuth(service: ExternalServiceAccount) {
        val provider = service.toTrackerProvider() ?: return
        externalTrackerCoordinator.startDeviceAuthorization(provider)
    }

    fun cancelDeviceCodeAuth() {
        externalTrackerCoordinator.cancelDeviceAuthorization()
    }

    fun syncTrackerHistory(service: ExternalServiceAccount) {
        val provider = service.toTrackerProvider() ?: return
        if (provider in syncingTrackers.value) return
        viewModelScope.launch {
            syncingTrackers.update { it + provider }
            trackerStatusMessages.update { it - provider }
            try {
                scrobbleCoordinator.flushPendingScrobbles()
                val res = externalTrackerCoordinator.syncProviderTwoWay(provider)
                val message = res.fold(
                    onSuccess = { summary ->
                        val parts = buildList {
                            if (summary.pulledWatched > 0) add("pulled ${summary.pulledWatched} watched")
                            if (summary.pushedWatched > 0) add("pushed ${summary.pushedWatched} watched")
                            if (summary.pulledWatchlist > 0) add("+${summary.pulledWatchlist} watchlist")
                            if (summary.pulledReadings > 0) add("synced ${summary.pulledReadings} readings")
                        }
                        if (parts.isEmpty()) "Everything is up to date" else parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
                    },
                    onFailure = { err -> err.message ?: "${provider.displayName} sync failed" }
                )
                trackerStatusMessages.update { it + (provider to message) }
            } finally {
                syncingTrackers.update { it - provider }
            }
        }
    }

    fun setTrackerScrobbleEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        viewModelScope.launch { trackerPreferencesRepository.setScrobbleEnabled(provider, enabled) }
    }

    fun setTrackerPushWatchedEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        viewModelScope.launch { trackerPreferencesRepository.setPushWatchedEnabled(provider, enabled) }
    }

    fun setTrackerTwoWayWatchedPull(provider: MediaTrackerProvider, enabled: Boolean) {
        viewModelScope.launch { trackerPreferencesRepository.setTwoWayWatchedPull(provider, enabled) }
    }

    fun setTrackerWatchlistSyncEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        viewModelScope.launch { trackerPreferencesRepository.setWatchlistSyncEnabled(provider, enabled) }
    }

    fun setTrackerRatingSyncEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        viewModelScope.launch { trackerPreferencesRepository.setRatingSyncEnabled(provider, enabled) }
    }

    fun clearTrackerError() {
        traktAuthCoordinator.clearError()
        externalTrackerCoordinator.clearError()
    }

    fun setTelegramLiveProfileMusicEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesRepository.setTelegramLiveProfileMusicEnabled(enabled)
        }
    }

    fun loadKnownBots() = botSetupStateHolder.loadKnownBots()

    fun onBotSearchQueryChanged(query: String) = botSetupStateHolder.onSearchQueryChanged(query)

    fun searchAndConnectBot() = botSetupStateHolder.searchAndConnectBot()

    fun connectBot(bot: TelegramBotSummary) = botSetupStateHolder.connectBot(bot)

    fun retryLastBot() = botSetupStateHolder.retryLastBot()

    fun startSwitchBot() = botSetupStateHolder.startSwitchBot()

    fun cancelSwitchBot() = botSetupStateHolder.cancelSwitchBot()

    fun disconnectBot() = botSetupStateHolder.disconnectBot()

    fun logout(service: ExternalServiceAccount) {
        if (service in loggingOutServices.value) return

        viewModelScope.launch {
            loggingOutServices.update { it + service }
            try {
                runCatching {
                    when (service) {
                        ExternalServiceAccount.LISTENBRAINZ -> listenBrainzRepository.disconnect()
                        ExternalServiceAccount.TRAKT -> traktAuthCoordinator.logout()
                        else -> service.trackerProvider?.let { externalTrackerCoordinator.logout(it) }
                    }
                }
            } finally {
                loggingOutServices.update { it - service }
            }
        }
    }

    fun connectListenBrainz(token: String, serverUrl: String) {
        if (_listenBrainzConnectState.value == ListenBrainzConnectState.Connecting) return
        viewModelScope.launch {
            _listenBrainzConnectState.value = ListenBrainzConnectState.Connecting
            val result = listenBrainzRepository.connect(token, serverUrl)
            _listenBrainzConnectState.value = if (result.isSuccess) {
                ListenBrainzConnectState.Success
            } else {
                ListenBrainzConnectState.Failed(
                    invalidUrl = result.exceptionOrNull() is InvalidServerUrlException
                )
            }
        }
    }

    fun resetListenBrainzConnectState() {
        _listenBrainzConnectState.value = ListenBrainzConnectState.Idle
    }

    fun setListenBrainzScrobbleLocal(enabled: Boolean) {
        viewModelScope.launch { listenBrainzPreferences.setScrobbleLocal(enabled) }
    }

    private fun formatCount(count: Int, singular: String, plural: String): String {
        return if (count == 1) {
            "1 $singular"
        } else {
            "$count $plural"
        }
    }

    private data class TelegramCountsSlice(
        val user: TelegramSessionUser?,
        val tracks: Int,
        val variants: Int,
        val liveProfileMusic: Boolean
    )

    private data class AuthMetaSlice(
        val traktAuthorizing: Boolean,
        val extAuthorizing: MediaTrackerProvider?,
        val traktError: String?,
        val extError: Pair<MediaTrackerProvider, String>?,
        val deviceSession: ActiveDeviceAuthSession?
    )

    private data class SyncMetaSlice(
        val prefs: Map<MediaTrackerProvider, TrackerProviderPreferences>,
        val syncing: Set<MediaTrackerProvider>,
        val status: Map<MediaTrackerProvider, String>
    )

    private data class TrackersSlice(
        val authStates: Map<MediaTrackerProvider, TrackerAuthState>,
        val authMeta: AuthMetaSlice,
        val syncMeta: SyncMetaSlice
    )
}
