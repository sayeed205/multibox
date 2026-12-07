package com.hitarashi.multibox.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.readings.ReadingChapterItem
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    val isRefreshingMetadata: Boolean = false,
    val downloadingChapters: Set<String> = emptySet(),
    val statusMessage: String? = null
)

@HiltViewModel
class ReadingsHubViewModel @Inject constructor(
    private val readingsRepository: ReadingsRepository,
    private val readingMetadataClient: ReadingMetadataClient,
    private val tokenStore: AppleMusicTokenStore,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val notificationCoordinator: TelegramChannelNotificationCoordinator
) : ViewModel() {

    private val localSyncing = MutableStateFlow(false)
    private val isResyncingBot = MutableStateFlow(false)
    private val _isRefreshingMetadata = MutableStateFlow(false)
    val isRefreshingMetadataState: StateFlow<Boolean> = _isRefreshingMetadata.asStateFlow()
    private val _downloadingChapters = MutableStateFlow<Set<String>>(emptySet())
    val downloadingChaptersState: StateFlow<Set<String>> = _downloadingChapters.asStateFlow()
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessageState: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchFilterType = MutableStateFlow<ReadingMediaType?>(null)
    val searchFilterType: StateFlow<ReadingMediaType?> = _searchFilterType.asStateFlow()

    private val _onlineSearchResults = MutableStateFlow<List<ReadingSearchHit>>(emptyList())
    val onlineSearchResults: StateFlow<List<ReadingSearchHit>> = _onlineSearchResults.asStateFlow()

    private val _isSearchingOnline = MutableStateFlow(false)
    val isSearchingOnline: StateFlow<Boolean> = _isSearchingOnline.asStateFlow()

    val pendingSearchTag: StateFlow<String?> = readingsRepository.pendingSearchTag

    private var onlineSearchJob: Job? = null

    val uiState: StateFlow<ReadingsHubUiState> = combine(
        readingsRepository.observeCatalogSeries(),
        tokenStore.observeBotBinding(),
        userPreferencesRepository.activeExperienceFlow,
        combine(
            localSyncing,
            isResyncingBot,
            _isRefreshingMetadata,
            _downloadingChapters
        ) { local, resyncBot, refreshMeta, dl ->
            SyncSlice(local, resyncBot, refreshMeta, dl)
        },
        _statusMessage
    ) { seriesList, binding, exp, meta, msg ->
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
            isSyncing = meta.isSyncing,
            isResyncingBot = meta.isResyncingBot,
            isRefreshingMetadata = meta.isRefreshingMetadata,
            downloadingChapters = meta.downloading,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReadingsHubUiState())

    fun observeSeries(seriesKey: String) = readingsRepository.observeSeries(seriesKey)

    fun observeSeriesDetail(seriesKey: String) = readingsRepository.observeSeriesOrPreview(seriesKey)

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
                readingsRepository.syncAssignedReadingChannels()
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

    fun requestSearchTag(tag: String) {
        readingsRepository.requestSearchTag(tag)
        _searchQuery.value = tag
        triggerOnlineSearch(tag, _searchFilterType.value)
    }

    fun consumePendingSearchTag() {
        readingsRepository.consumePendingSearchTag()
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

    fun toggleLibrary(seriesKey: String) {
        viewModelScope.launch {
            val wasInLib = readingsRepository.observeSeries(seriesKey).first()?.entity?.isInLibrary == true
            readingsRepository.toggleLibrary(seriesKey)
            _statusMessage.value = if (wasInLib) "Removed from Reading List" else "Added to Reading List"
        }
    }

    fun toggleFavorite(seriesKey: String) {
        viewModelScope.launch { readingsRepository.toggleFavorite(seriesKey) }
    }

    fun setUserRating(seriesKey: String, ratingOutOfTen: Int?) {
        viewModelScope.launch {
            readingsRepository.setUserRating(seriesKey, ratingOutOfTen)
            _statusMessage.value = ratingOutOfTen?.let { "Saved score $it/10 to trackers" } ?: "Cleared rating"
        }
    }

    fun updateSeriesArtwork(seriesKey: String, kind: MediaArtworkKind, url: String?) {
        viewModelScope.launch {
            readingsRepository.updateSeriesArtwork(seriesKey, kind, url)
            _statusMessage.value = if (url.isNullOrBlank()) {
                "Cleared ${kind.displayLabel.lowercase()}"
            } else {
                "Updated ${kind.displayLabel.lowercase()}"
            }
        }
    }

    fun setDirectionOverride(seriesKey: String, direction: ReadingDirection) {
        viewModelScope.launch {
            readingsRepository.setDirectionOverride(seriesKey, direction)
            _statusMessage.value = "Reading mode: ${direction.displayLabel}"
        }
    }

    fun markChapterRead(seriesKey: String, chapterKey: String, read: Boolean) {
        viewModelScope.launch { readingsRepository.markChapterReadState(seriesKey, chapterKey, read) }
    }

    fun resyncBotAndFolder() {
        if (isResyncingBot.value) return
        viewModelScope.launch {
            isResyncingBot.value = true
            try {
                readingsRepository.resyncBotAndFolder()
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

    fun refreshSeriesMetadata(seriesKey: String) {
        if (_isRefreshingMetadata.value) return
        viewModelScope.launch {
            _isRefreshingMetadata.value = true
            try {
                val isLocal = readingsRepository.observeSeries(seriesKey).first() != null
                if (isLocal) {
                    readingsRepository.refreshSeriesMetadata(seriesKey)
                        .onSuccess { _statusMessage.value = "Metadata refreshed" }
                        .onFailure { err -> _statusMessage.value = err.message ?: "Unable to refresh metadata" }
                } else {
                    readingsRepository.syncAssignedReadingChannels()
                    val nowLocal = readingsRepository.observeSeries(seriesKey).first() != null
                    if (!nowLocal) {
                        readingsRepository.refreshOnlinePreview(seriesKey, force = true)
                    }
                    _statusMessage.value = if (nowLocal) {
                        "Found uploaded chapters in library"
                    } else {
                        "Metadata refreshed · Not uploaded yet"
                    }
                }
            } finally {
                _isRefreshingMetadata.value = false
            }
        }
    }

    fun downloadChapter(chapterKey: String) {
        if (chapterKey in _downloadingChapters.value) return
        viewModelScope.launch {
            _downloadingChapters.update { it + chapterKey }
            try {
                readingsRepository.downloadChapterOffline(chapterKey)
                    .onSuccess { _statusMessage.value = "Saved chapter for offline reading" }
                    .onFailure { _statusMessage.value = it.message ?: "Chapter download failed" }
            } finally {
                _downloadingChapters.update { it - chapterKey }
            }
        }
    }

    fun downloadUnreadBatch(seriesKey: String, limit: Int = 5) {
        viewModelScope.launch {
            val targets = readingsRepository.observeSeries(seriesKey).first()
                ?.chapters
                ?.filter { !it.isDownloaded && it.progress?.isRead != true }
                ?.take(limit)
                .orEmpty()
            if (targets.isEmpty()) {
                _statusMessage.value = "No unread chapters left to download"
                return@launch
            }
            _statusMessage.value = "Downloading ${targets.size} chapter${if (targets.size == 1) "" else "s"}…"
            var okCount = 0
            targets.forEach { ch ->
                _downloadingChapters.update { it + ch.entity.chapterKey }
                try {
                    if (readingsRepository.downloadChapterOffline(ch.entity.chapterKey).isSuccess) {
                        okCount++
                    }
                } finally {
                    _downloadingChapters.update { it - ch.entity.chapterKey }
                }
            }
            _statusMessage.value = "Downloaded $okCount/${targets.size} chapters offline"
        }
    }

    fun removeDownload(chapterKey: String) {
        viewModelScope.launch {
            readingsRepository.removeOfflineDownload(chapterKey)
            _statusMessage.value = "Removed offline chapter"
        }
    }

    fun removeSeriesDownloads(seriesKey: String) {
        viewModelScope.launch {
            val count = readingsRepository.removeSeriesDownloads(seriesKey)
            _statusMessage.value = if (count > 0) {
                "Removed $count offline chapter${if (count == 1) "" else "s"}"
            } else {
                "No offline chapters to remove"
            }
        }
    }

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }

    private data class SyncSlice(
        val isSyncing: Boolean,
        val isResyncingBot: Boolean,
        val isRefreshingMetadata: Boolean,
        val downloading: Set<String>
    )
}
