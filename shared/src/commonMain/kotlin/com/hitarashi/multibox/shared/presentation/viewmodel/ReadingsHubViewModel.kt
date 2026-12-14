package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.readings.ReadingChapterItem
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.telegram.TelegramBotBindingStore
import com.hitarashi.multibox.data.telegram.TelegramBotCoordinator
import com.hitarashi.multibox.data.telegram.TelegramCatalogBackfillCoordinator
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ContinueReadingEntry(
    val series: ReadingSeriesUiModel,
    val chapter: ReadingChapterItem,
    val progressFraction: Float,
    val pageLabel: String
)

data class ReadingTypeSection(
    val title: String,
    val items: List<ReadingSeriesUiModel>
)

data class ReadingsHubUiState(
    val activeExperience: AppExperience = AppExperience.READINGS,
    val allSeries: List<ReadingSeriesUiModel> = emptyList(),
    val heroItems: List<ReadingSeriesUiModel> = emptyList(),
    val continueReading: List<ContinueReadingEntry> = emptyList(),
    val librarySeries: List<ReadingSeriesUiModel> = emptyList(),
    val favoriteSeries: List<ReadingSeriesUiModel> = emptyList(),
    val latestSeries: List<ReadingSeriesUiModel> = emptyList(),
    val typeSections: List<ReadingTypeSection> = emptyList(),
    val botHandle: String? = null,
    val assignedChannels: List<TelegramAssignedChannel> = emptyList(),
    val readingChannels: List<TelegramAssignedChannel> = emptyList(),
    val hasReadingChannels: Boolean = false,
    val isSyncing: Boolean = false,
    val isResyncingBot: Boolean = false,
    val statusMessage: String? = null
)

open class ReadingsHubViewModel(
    private val readingsRepository: ReadingsRepository,
    private val readingMetadataClient: ReadingMetadataClient,
    private val botBindingStore: TelegramBotBindingStore,
    private val telegramBotCoordinator: TelegramBotCoordinator,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val backfillCoordinator: TelegramCatalogBackfillCoordinator? = null
) : ViewModel() {

    private val localSyncing = MutableStateFlow(false)
    private val isResyncingBot = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilterType = MutableStateFlow<ReadingMediaType?>(null)
    val searchFilterType: StateFlow<ReadingMediaType?> = _searchFilterType.asStateFlow()

    private val _onlineSearchResults = MutableStateFlow<List<ReadingSearchHit>>(emptyList())
    val onlineSearchResults: StateFlow<List<ReadingSearchHit>> = _onlineSearchResults.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    private var onlineSearchJob: Job? = null

    val uiState: StateFlow<ReadingsHubUiState> = combine(
        readingsRepository.observeCatalogSeries(),
        botBindingStore.observeBotBinding(),
        userPreferencesRepository.activeExperienceFlow,
        combine(localSyncing, isResyncingBot) { local, resyncBot ->
            local to resyncBot
        },
        _statusMessage
    ) { seriesList, binding, exp, (isSyncingNow, resyncingBot), msg ->
        val assigned = binding?.channels.orEmpty()
        val readings = assigned.filter { it.purpose == TelegramChannelPurpose.READINGS }
        val hasChannels = readings.isNotEmpty()
        val continueList = seriesList.mapNotNull { series ->
            val lp = series.latestProgress ?: return@mapNotNull null
            val ch = series.chapters.firstOrNull { it.entity.chapterKey == lp.chapterKey }
                ?: series.continueChapter
                ?: return@mapNotNull null
            val total = lp.totalPages.coerceAtLeast(1)
            val frac = ((lp.currentPage + 1).toFloat() / total.toFloat()).coerceIn(0.02f, 1f)
            ContinueReadingEntry(
                series = series,
                chapter = ch,
                progressFraction = frac,
                pageLabel = "p.${lp.currentPage + 1}/$total"
            )
        }
        val hero = seriesList
            .filter { !it.entity.coverUrl.isNullOrBlank() || !it.entity.bannerUrl.isNullOrBlank() }
            .ifEmpty { seriesList }
            .take(5)
        val sections = ReadingMediaType.entries.mapNotNull { t ->
            val matched = seriesList.filter { it.type == t }
            if (matched.isEmpty()) null else ReadingTypeSection(t.displayLabel, matched)
        }
        ReadingsHubUiState(
            activeExperience = exp,
            allSeries = seriesList,
            heroItems = hero,
            continueReading = continueList,
            librarySeries = seriesList.filter { it.entity.isInLibrary },
            favoriteSeries = seriesList.filter { it.entity.isFavorite },
            latestSeries = seriesList.sortedByDescending { it.entity.updatedAt },
            typeSections = sections,
            botHandle = binding?.bot?.username?.let { "@$it" } ?: binding?.bot?.title,
            assignedChannels = assigned,
            readingChannels = readings,
            hasReadingChannels = hasChannels,
            isSyncing = isSyncingNow,
            isResyncingBot = resyncingBot,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReadingsHubUiState())

    fun openOnlineSearchHit(hit: ReadingSearchHit): String = readingsRepository.cacheOnlinePreviewHit(hit)

    fun switchExperience(experience: AppExperience) {
        viewModelScope.launch {
            userPreferencesRepository.setActiveExperience(experience)
        }
    }

    fun syncCatalog() {
        if (localSyncing.value) return
        viewModelScope.launch {
            localSyncing.value = true
            try {
                val coordinator = backfillCoordinator
                val incompleteBackfill = coordinator?.progress?.value?.let {
                    it.totalChannels > 0 && it.completedChannels < it.totalChannels
                } == true
                if (coordinator != null && incompleteBackfill) {
                    coordinator.resume()
                    _statusMessage.value = "Catalog sync resumed"
                    return@launch
                }
                val channels = telegramBotCoordinator.resolveAssignedChannels(
                    purpose = TelegramChannelPurpose.READINGS,
                    titleFallbackKeyword = "readings"
                )
                readingsRepository.syncAssignedReadingChannels(channelsOverride = channels)
                    .onSuccess { rep ->
                        _statusMessage.value = if (rep.syncedChapters == 0) {
                            "Catalog is up to date"
                        } else {
                            "Updated ${rep.syncedSeries} series · ${rep.syncedChapters} chapters"
                        }
                    }
                    .onFailure { err ->
                        _statusMessage.value = err.message ?: "Catalog refresh failed"
                    }
            } finally {
                localSyncing.value = false
            }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
        triggerOnlineSearch(query, _searchFilterType.value)
    }

    fun onSearchTypeFilterChange(type: ReadingMediaType?) {
        _searchFilterType.value = type
        if (_searchQuery.value.isNotBlank()) {
            triggerOnlineSearch(_searchQuery.value, type)
        }
    }

    private fun triggerOnlineSearch(query: String, type: ReadingMediaType?) {
        onlineSearchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _onlineSearchResults.value = emptyList()
            _isSearchingOnline.value = false
            return
        }
        onlineSearchJob = viewModelScope.launch {
            delay(350)
            _isSearchingOnline.value = true
            val res = readingMetadataClient.searchReadings(trimmed, type).getOrDefault(emptyList())
            _onlineSearchResults.value = res
            _isSearchingOnline.value = false
        }
    }

    fun resyncBotAndFolder() {
        if (isResyncingBot.value) return
        viewModelScope.launch {
            isResyncingBot.value = true
            try {
                telegramBotCoordinator.resyncActiveBot()
                    .onSuccess { outcome ->
                        when (outcome) {
                            is BotHandshakeOutcome.Connected -> {
                                val warning = outcome.folderWarning?.takeIf { it.isNotBlank() }
                                _statusMessage.value = if (warning != null) {
                                    "Updated ${outcome.channels.size} sources · $warning"
                                } else {
                                    "Updated ${outcome.channels.size} sources"
                                }
                                syncCatalog()
                            }
                            is BotHandshakeOutcome.TimedOut -> _statusMessage.value = outcome.message
                            is BotHandshakeOutcome.Unauthorized -> _statusMessage.value = outcome.message
                            is BotHandshakeOutcome.EmptyChannels -> _statusMessage.value = "No channels configured in bot"
                        }
                    }
                    .onFailure { err ->
                        _statusMessage.value = err.message ?: "Unable to re-sync bot & folder"
                    }
            } finally {
                isResyncingBot.value = false
            }
        }
    }

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }

    fun enrichSeriesOnDemand(seriesKeys: Collection<String>) {
        if (seriesKeys.isEmpty()) return
        viewModelScope.launch {
            runCatching { readingsRepository.hydrateSeriesOnDemand(seriesKeys) }
        }
    }
}
