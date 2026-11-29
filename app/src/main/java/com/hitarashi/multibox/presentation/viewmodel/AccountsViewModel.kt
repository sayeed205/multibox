package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.listenbrainz.InvalidServerUrlException
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzRepository
import com.hitarashi.multibox.data.preferences.ListenBrainzPreferencesRepository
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

enum class ExternalServiceAccount {
    LISTENBRAINZ,
    TRAKT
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

data class TraktAccountUiModel(
    val username: String,
    val pendingScrobbles: Int,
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

data class AccountsUiState(
    val connectedAccounts: List<ExternalAccountUiModel> = emptyList(),
    val disconnectedServices: ImmutableList<ExternalServiceAccount> = persistentListOf(),
    val listenBrainz: ListenBrainzUiModel? = null,
    val trakt: TraktAccountUiModel? = null,
    val isTraktAuthorizing: Boolean = false,
    val traktError: String? = null,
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
    private val userPreferencesRepository: com.hitarashi.multibox.data.preferences.UserPreferencesRepository,
    private val telegramAuthGateway: TelegramAuthGateway,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val traktAuthCoordinator: TraktAuthCoordinator,
    private val scrobbleCoordinator: MediaScrobbleCoordinator
) : ViewModel() {

    private val botSetupStateHolder = TelegramBotSetupStateHolder(
        appleCatalogRepository = appleCatalogRepository,
        scope = viewModelScope
    )
    val botSetupState: StateFlow<TelegramBotSetupUiState> = botSetupStateHolder.state

    private val loggingOutServices = MutableStateFlow<Set<ExternalServiceAccount>>(emptySet())
    private val isSyncingTraktHistory = MutableStateFlow(false)
    private val traktStatusMessage = MutableStateFlow<String?>(null)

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

    private val traktSliceFlow = combine(
        traktAuthCoordinator.authState,
        traktAuthCoordinator.isAuthorizing,
        traktAuthCoordinator.lastError,
        isSyncingTraktHistory,
        traktStatusMessage
    ) { authState, isAuth, error, syncing, status ->
        TraktSlice(authState, isAuth, error, syncing, status)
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
        traktSliceFlow
    ) { listenBrainz, activeLogouts, tgAuthState, tgCounts, trakt ->
        val traktConnected = trakt.authState as? TrackerAuthState.Connected
        val traktUiModel = traktConnected?.let {
            TraktAccountUiModel(
                username = it.username,
                pendingScrobbles = 0,
                isSyncingHistory = trakt.isSyncing,
                statusMessage = trakt.statusMessage
            )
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
            if (traktConnected != null) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.TRAKT,
                        title = "Trakt",
                        accountLabel = traktConnected.username,
                        syncedContentLabel = "Auto-scrobbling shows & movies",
                        isLoggingOut = ExternalServiceAccount.TRAKT in activeLogouts
                    )
                )
            }
        }

        val disconnectedServices = buildList {
            if (listenBrainz == null) add(ExternalServiceAccount.LISTENBRAINZ)
            if (traktConnected == null && traktAuthCoordinator.hasClientIdConfigured()) {
                add(ExternalServiceAccount.TRAKT)
            }
        }

        AccountsUiState(
            connectedAccounts = connectedAccounts,
            disconnectedServices = disconnectedServices.toImmutableList(),
            listenBrainz = listenBrainz,
            trakt = traktUiModel,
            isTraktAuthorizing = trakt.isAuthorizing,
            traktError = trakt.error,
            isTelegramConnected = tgAuthState is TelegramAuthState.Ready,
            telegramAccountLabel = tgCounts.user?.displayName,
            telegramUser = tgCounts.user,
            telegramLiveProfileMusicEnabled = tgCounts.liveProfileMusic,
            cachedAppleTracksCount = tgCounts.tracks,
            cachedTelegramVariantsCount = tgCounts.variants
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun requestTraktAuthorizeUrl(onReady: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { traktAuthCoordinator.createAuthorizeUrl() }
                .onSuccess(onReady)
        }
    }

    fun syncTraktHistory() {
        if (isSyncingTraktHistory.value) return
        viewModelScope.launch {
            isSyncingTraktHistory.value = true
            traktStatusMessage.value = null
            try {
                scrobbleCoordinator.flushPendingScrobbles()
                val res = traktAuthCoordinator.syncWatchedHistory()
                traktStatusMessage.value = res.fold(
                    onSuccess = { count ->
                        if (count > 0) "Synced $count newly watched items" else "History is up to date"
                    },
                    onFailure = { err -> err.message ?: "Trakt sync failed" }
                )
            } finally {
                isSyncingTraktHistory.value = false
            }
        }
    }

    fun clearTraktMessages() {
        traktAuthCoordinator.clearError()
        traktStatusMessage.value = null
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

    private data class TraktSlice(
        val authState: TrackerAuthState,
        val isAuthorizing: Boolean,
        val error: String?,
        val isSyncing: Boolean,
        val statusMessage: String?
    )
}
