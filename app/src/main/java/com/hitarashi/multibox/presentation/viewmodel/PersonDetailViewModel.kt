package com.hitarashi.multibox.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.media.PersonCreditEntry
import com.hitarashi.multibox.core.model.media.PersonProfile
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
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
    private val videoCatalogRepository: VideoCatalogRepository,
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

    private val rawProfileFlow = MutableStateFlow<PersonProfile?>(null)
    private val isLoadingFlow = MutableStateFlow(true)
    private val isRefreshingFlow = MutableStateFlow(false)
    private val errorMessageFlow = MutableStateFlow<String?>(null)

    private val _personColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val personColorScheme: StateFlow<ColorSchemePair?> = _personColorScheme.asStateFlow()

    init {
        load(forceRefresh = false)

        rawProfileFlow
            .onEach { profile ->
                val artUrl = profile?.fanartUrl ?: profile?.headshotUrl ?: fallbackHeadshotUrl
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
        videoCatalogRepository.observeCatalogTitles().distinctUntilChanged(),
        isLoadingFlow,
        isRefreshingFlow,
        errorMessageFlow
    ) { profile, libraryTitles, isLoading, isRefreshing, err ->
        val matched = if (profile != null) {
            videoCatalogRepository.matchPersonProfileAgainstLibrary(
                profile = profile,
                libraryTitles = libraryTitles.map { it.title }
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
            isLoading = isLoading,
            isRefreshing = isRefreshing,
            errorMessage = err
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PersonDetailUiState(
            personKey = personKey,
            displayName = fallbackName,
            previewHeadshotUrl = fallbackHeadshotUrl
        )
    )

    fun refresh() {
        if (isRefreshingFlow.value) return
        load(forceRefresh = true)
    }

    private fun load(forceRefresh: Boolean) {
        if (personKey.isBlank()) {
            isLoadingFlow.value = false
            errorMessageFlow.value = "Invalid person identifier."
            return
        }
        viewModelScope.launch {
            if (forceRefresh) isRefreshingFlow.value = true else isLoadingFlow.value = true
            errorMessageFlow.value = null
            try {
                val loaded = videoCatalogRepository.loadPersonProfile(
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
                isRefreshingFlow.value = false
            }
        }
    }
}
