package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.telegram.TelegramBotBindingStore
import com.hitarashi.multibox.data.video.ExternalTrackerCoordinator
import com.hitarashi.multibox.data.video.TraktAuthCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AccountOverviewUiState(
    val telegramUser: TelegramSessionUser? = null,
    val botTitle: String? = null,
    val botUsername: String? = null,
    val botAvatarPath: String? = null,
    val connectedTrackerLabels: List<String> = emptyList()
)

@HiltViewModel
class AccountOverviewViewModel @Inject constructor(
    private val telegramAuthGateway: TelegramAuthGateway,
    private val botBindingStore: TelegramBotBindingStore,
    private val traktAuthCoordinator: TraktAuthCoordinator,
    private val externalTrackerCoordinator: ExternalTrackerCoordinator,
    private val userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val botAvatarPath = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            combine(
                botBindingStore.observeBotBinding(),
                telegramAuthGateway.authState
            ) { binding, auth ->
                if (auth is TelegramAuthState.Ready) binding?.bot?.botUserId else null
            }
                .distinctUntilChanged()
                .collectLatest { botUserId ->
                    botAvatarPath.value = botUserId?.let { id ->
                        telegramAuthGateway.fetchUserAvatarPath(id)
                    }
                }
        }
    }

    private val trackerLabelsFlow = combine(
        traktAuthCoordinator.authState,
        externalTrackerCoordinator.allAuthStates
    ) { trakt, allStates ->
        buildList {
            (trakt as? TrackerAuthState.Connected)?.let { add("Trakt · ${it.username}") }
            allStates.forEach { (provider, state) ->
                if (provider != com.hitarashi.multibox.core.clients.MediaTrackerProvider.TRAKT &&
                    state is TrackerAuthState.Connected
                ) {
                    add("${provider.displayName} · ${state.username}")
                }
            }
        }
    }

    val uiState: StateFlow<AccountOverviewUiState> = combine(
        telegramAuthGateway.currentUser,
        botBindingStore.observeBotBinding(),
        botAvatarPath,
        trackerLabelsFlow
    ) { user, binding, botPhoto, trackers ->
        AccountOverviewUiState(
            telegramUser = user,
            botTitle = binding?.bot?.title,
            botUsername = binding?.bot?.username,
            botAvatarPath = botPhoto,
            connectedTrackerLabels = trackers
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountOverviewUiState())

    fun switchExperience(experience: AppExperience) {
        viewModelScope.launch {
            userPreferencesRepository.setActiveExperience(experience)
        }
    }
}
