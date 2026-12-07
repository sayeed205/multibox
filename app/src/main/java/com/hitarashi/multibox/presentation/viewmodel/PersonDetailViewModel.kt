package com.hitarashi.multibox.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.media.PersonCreditEntry
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.video.PersonCreditsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PersonDetailUiState(
    val personKey: String = "",
    val displayName: String = "",
    val previewHeadshotUrl: String? = null,
    val profile: PersonProfile? = null,
    val inLibraryCredits: List<PersonCreditEntry> = emptyList(),
    val otherActingCredits: List<PersonCreditEntry> = emptyList(),
    val otherCrewCredits: List<PersonCreditEntry> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class PersonDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val personCreditsRepository: PersonCreditsRepository,
    private val themeStateHolder: ThemeStateHolder
) : ViewModel() {

    private val personKey: String = Uri.decode(savedStateHandle.get<String>("personKey").orEmpty())
    private val fallbackName: String = savedStateHandle.get<String>("name")
        ?.let(Uri::decode)
        ?.takeIf { it.isNotBlank() }
        ?: "Person"
    private val fallbackHeadshotUrl: String? = savedStateHandle.get<String>("headshot")
        ?.let(Uri::decode)
        ?.takeIf { it.isNotBlank() }

    private val initialCachedProfile: PersonProfile? =
        personCreditsRepository.getCachedPersonProfileSnapshot(personKey)

    private val rawProfileFlow = MutableStateFlow(initialCachedProfile)
    private val isLoadingFlow = MutableStateFlow(initialCachedProfile == null)
    private val isRefreshingFlow = MutableStateFlow(false)
    private val errorMessageFlow = MutableStateFlow<String?>(null)
    private var activeLoadJob: Job? = null

    private val libraryTitlesFlow = personCreditsRepository.observeLibraryTitles()
        .distinctUntilChangedBy { titles -> titles.map(MediaTitleEntity::matchingSignature) }

    private val _personColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val personColorScheme: StateFlow<ColorSchemePair?> = _personColorScheme.asStateFlow()

    init {
        personCreditsRepository.observePersonProfile(personKey)
            .filterNotNull()
            .onEach { profile ->
                rawProfileFlow.value = profile
                errorMessageFlow.value = null
                isLoadingFlow.value = false
            }
            .launchIn(viewModelScope)

        libraryTitlesFlow
            .drop(1)
            .onEach {
                if (!isRefreshingFlow.value) {
                    load(forceRefresh = false, showRefreshingIndicator = false)
                }
            }
            .launchIn(viewModelScope)

        load(forceRefresh = false, showRefreshingIndicator = false)

        rawProfileFlow
            .map { profile -> profile?.fanartUrl ?: profile?.headshotUrl ?: fallbackHeadshotUrl }
            .distinctUntilChanged()
            .onEach { artUrl ->
                _personColorScheme.value = if (!artUrl.isNullOrBlank()) {
                    runCatching { themeStateHolder.getOrGenerateColorScheme(artUrl) }.getOrNull()
                } else {
                    null
                }
            }
            .launchIn(viewModelScope)
    }

    val uiState: StateFlow<PersonDetailUiState> = combine(
        rawProfileFlow,
        libraryTitlesFlow,
        isLoadingFlow,
        isRefreshingFlow,
        errorMessageFlow
    ) { profile, libraryTitles, isLoading, isRefreshing, err ->
        val matched = if (profile != null) {
            personCreditsRepository.matchPersonProfileAgainstLibrary(
                profile = profile,
                libraryTitles = libraryTitles
            )
        } else {
            null
        }
        val credits = matched?.credits.orEmpty()
        val (inLibrary, other) = credits.partition { it.isInLibrary }
        PersonDetailUiState(
            personKey = personKey,
            displayName = matched?.name ?: fallbackName,
            previewHeadshotUrl = matched?.headshotUrl ?: fallbackHeadshotUrl,
            profile = matched,
            inLibraryCredits = inLibrary,
            otherActingCredits = other.filter { !it.isCrew },
            otherCrewCredits = other.filter { it.isCrew },
            isLoading = isLoading && matched == null,
            isRefreshing = isRefreshing,
            errorMessage = err.takeIf { matched == null }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        buildInitialUiState()
    )

    fun refresh() {
        if (isRefreshingFlow.value) return
        load(forceRefresh = true, showRefreshingIndicator = true)
    }

    fun retry() {
        load(forceRefresh = true, showRefreshingIndicator = false)
    }

    private fun buildInitialUiState(): PersonDetailUiState {
        val cached = initialCachedProfile
        val credits = cached?.credits.orEmpty()
        val (inLibrary, other) = credits.partition { it.isInLibrary }
        return PersonDetailUiState(
            personKey = personKey,
            displayName = cached?.name ?: fallbackName,
            previewHeadshotUrl = cached?.headshotUrl ?: fallbackHeadshotUrl,
            profile = cached,
            inLibraryCredits = inLibrary,
            otherActingCredits = other.filter { !it.isCrew },
            otherCrewCredits = other.filter { it.isCrew },
            isLoading = cached == null
        )
    }

    private fun load(
        forceRefresh: Boolean,
        showRefreshingIndicator: Boolean
    ) {
        if (personKey.isBlank()) {
            isLoadingFlow.value = false
            isRefreshingFlow.value = false
            errorMessageFlow.value = "Invalid person identifier."
            return
        }
        if (!forceRefresh && activeLoadJob?.isActive == true) {
            return
        }
        if (forceRefresh) {
            activeLoadJob?.cancel()
        }

        activeLoadJob = viewModelScope.launch {
            if (showRefreshingIndicator) {
                isRefreshingFlow.value = true
            } else if (rawProfileFlow.value == null) {
                isLoadingFlow.value = true
            }
            errorMessageFlow.value = null
            try {
                val loaded = personCreditsRepository.ensurePersonProfileLoaded(
                    personKey = personKey,
                    forceRefresh = forceRefresh
                )
                if (loaded != null) {
                    rawProfileFlow.value = loaded
                } else if (rawProfileFlow.value == null) {
                    errorMessageFlow.value = "Could not load person details right now."
                }
            } finally {
                isLoadingFlow.value = false
                if (showRefreshingIndicator) {
                    isRefreshingFlow.value = false
                }
            }
        }
    }
}

private fun MediaTitleEntity.matchingSignature(): String =
    "$titleKey|$mediaType|${imdbId.orEmpty()}|${tmdbId.orEmpty()}|${tvdbId.orEmpty()}|${anilistId.orEmpty()}|${malId.orEmpty()}|$updatedAt"
