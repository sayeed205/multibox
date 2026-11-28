package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.presentation.components.TelegramBotSetupStateHolder
import com.hitarashi.multibox.presentation.components.TelegramBotSetupUiState
import com.hitarashi.multibox.data.listenbrainz.InvalidServerUrlException
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzProfileStats
import com.hitarashi.multibox.data.listenbrainz.ListenBrainzRepository
import com.hitarashi.multibox.data.preferences.ListenBrainzPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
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
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

private const val PROFILE_STATS_POLL_MS = 20_000L

enum class ExternalServiceAccount {
    LISTENBRAINZ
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

sealed interface ListenBrainzStatsUiState {
    /** First fetch is in flight — show skeleton placeholders. */
    data object Loading : ListenBrainzStatsUiState

    /** The connected server doesn't expose profile endpoints (Maloja) — show nothing. */
    data object Unavailable : ListenBrainzStatsUiState

    data class Loaded(val stats: ListenBrainzProfileStats) : ListenBrainzStatsUiState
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
    private val appleCatalogRepository: AppleCatalogRepository
) : ViewModel() {

    private val botSetupStateHolder = TelegramBotSetupStateHolder(
        appleCatalogRepository = appleCatalogRepository,
        scope = viewModelScope
    )
    val botSetupState: StateFlow<TelegramBotSetupUiState> = botSetupStateHolder.state

    private val loggingOutServices = MutableStateFlow<Set<ExternalServiceAccount>>(emptySet())

    /**
     * Re-fetched on a fixed cadence, but only while something downstream collects [uiState],
     * so the polling stops as soon as the Accounts screen goes away.
     */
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
                    var lastLoaded: ListenBrainzProfileStats? = null
                    while (true) {
                        // A transient poll failure keeps showing the last good numbers
                        // instead of collapsing the section.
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

    private val _listenBrainzConnectState =
        MutableStateFlow<ListenBrainzConnectState>(ListenBrainzConnectState.Idle)
    val listenBrainzConnectState: StateFlow<ListenBrainzConnectState> =
        _listenBrainzConnectState.asStateFlow()

    val uiState: StateFlow<AccountsUiState> = combine(
        listenBrainzStateFlow,
        loggingOutServices,
        telegramAuthGateway.authState,
        telegramAuthGateway.currentUser,
        combine(
            appleCatalogRepository.observeCachedTrackCount(),
            appleCatalogRepository.observeVariantCount(),
            userPreferencesRepository.telegramLiveProfileMusicEnabledFlow
        ) { tracks, variants, liveProfileMusic -> Triple(tracks, variants, liveProfileMusic) }
    ) { listenBrainz, activeLogouts, tgAuthState, tgUser, counts ->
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
        }

        val disconnectedServices = buildList {
            if (listenBrainz == null) add(ExternalServiceAccount.LISTENBRAINZ)
        }

        AccountsUiState(
            connectedAccounts = connectedAccounts,
            disconnectedServices = disconnectedServices.toImmutableList(),
            listenBrainz = listenBrainz,
            isTelegramConnected = tgAuthState is TelegramAuthState.Ready,
            telegramAccountLabel = tgUser?.displayName,
            telegramUser = tgUser,
            telegramLiveProfileMusicEnabled = counts.third,
            cachedAppleTracksCount = counts.first,
            cachedTelegramVariantsCount = counts.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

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
}
