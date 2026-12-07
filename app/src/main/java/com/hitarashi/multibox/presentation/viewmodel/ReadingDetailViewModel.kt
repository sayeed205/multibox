package com.hitarashi.multibox.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.data.readings.ReadingChapterDisplayResult
import com.hitarashi.multibox.data.readings.ReadingChapterListEntry
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.data.readings.buildReadingChapterDisplayList
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class ReadingChapterFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    DOWNLOADED("Offline")
}

data class ReadingDetailUiState(
    val seriesKey: String = "",
    val series: ReadingSeriesUiModel? = null,
    val chapterFilter: ReadingChapterFilter = ReadingChapterFilter.ALL,
    val displayChapters: ReadingChapterDisplayResult = ReadingChapterDisplayResult(
        allItems = emptyList(),
        missingNumbers = emptyList(),
        missingCount = 0
    ),
    val filteredRows: List<ReadingChapterListEntry> = emptyList(),
    val isRefreshingMetadata: Boolean = false,
    val downloadingChapters: Set<String> = emptySet(),
    val statusMessage: String? = null
)

fun projectReadingDetailUiState(
    seriesKey: String,
    series: ReadingSeriesUiModel?,
    chapterFilter: ReadingChapterFilter,
    isRefreshingMetadata: Boolean,
    downloadingChapters: Set<String>,
    statusMessage: String?
): ReadingDetailUiState {
    if (series == null) {
        return ReadingDetailUiState(
            seriesKey = seriesKey,
            series = null,
            chapterFilter = chapterFilter,
            isRefreshingMetadata = isRefreshingMetadata,
            downloadingChapters = downloadingChapters,
            statusMessage = statusMessage
        )
    }
    val displayChapters = buildReadingChapterDisplayList(series)
    val filteredRows = when (chapterFilter) {
        ReadingChapterFilter.ALL -> displayChapters.allItems
        ReadingChapterFilter.UNREAD -> series.chapters
            .filter { !(it.progress?.isRead ?: false) }
            .map { ReadingChapterListEntry.Available(it) }
        ReadingChapterFilter.DOWNLOADED -> series.chapters
            .filter { it.isDownloaded }
            .map { ReadingChapterListEntry.Available(it) }
    }
    return ReadingDetailUiState(
        seriesKey = seriesKey,
        series = series,
        chapterFilter = chapterFilter,
        displayChapters = displayChapters,
        filteredRows = filteredRows,
        isRefreshingMetadata = isRefreshingMetadata,
        downloadingChapters = downloadingChapters,
        statusMessage = statusMessage
    )
}

@HiltViewModel
class ReadingDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val readingsRepository: ReadingsRepository
) : ViewModel() {

    private val seriesKey: String = savedStateHandle.get<String>("seriesKey")
        .orEmpty()
        .let { raw -> Uri.decode(raw) ?: raw }
    private val chapterFilterFlow = MutableStateFlow(ReadingChapterFilter.ALL)
    private val isRefreshingMetadataFlow = MutableStateFlow(false)
    private val downloadingChaptersFlow = MutableStateFlow<Set<String>>(emptySet())
    private val statusMessageFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ReadingDetailUiState> = combine(
        readingsRepository.observeSeriesOrPreview(seriesKey),
        chapterFilterFlow,
        isRefreshingMetadataFlow,
        downloadingChaptersFlow,
        statusMessageFlow
    ) { series, filter, isRefreshing, downloading, statusMsg ->
        projectReadingDetailUiState(
            seriesKey = seriesKey,
            series = series,
            chapterFilter = filter,
            isRefreshingMetadata = isRefreshing,
            downloadingChapters = downloading,
            statusMessage = statusMsg
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ReadingDetailUiState(seriesKey = seriesKey)
    )

    fun selectChapterFilter(filter: ReadingChapterFilter) {
        chapterFilterFlow.value = filter
    }

    fun toggleLibrary() {
        if (seriesKey.isBlank()) return
        viewModelScope.launch {
            val wasInLib = readingsRepository.observeSeries(seriesKey).first()?.entity?.isInLibrary == true
            readingsRepository.toggleLibrary(seriesKey)
            statusMessageFlow.value = if (wasInLib) "Removed from Reading List" else "Added to Reading List"
        }
    }

    fun toggleFavorite() {
        if (seriesKey.isBlank()) return
        viewModelScope.launch { readingsRepository.toggleFavorite(seriesKey) }
    }

    fun setUserRating(ratingOutOfTen: Int?) {
        if (seriesKey.isBlank()) return
        viewModelScope.launch {
            readingsRepository.setUserRating(seriesKey, ratingOutOfTen)
            statusMessageFlow.value = ratingOutOfTen?.let { "Saved score $it/10 to trackers" } ?: "Cleared rating"
        }
    }

    fun updateSeriesArtwork(kind: MediaArtworkKind, url: String?) {
        if (seriesKey.isBlank()) return
        viewModelScope.launch {
            readingsRepository.updateSeriesArtwork(seriesKey, kind, url)
            statusMessageFlow.value = if (url.isNullOrBlank()) {
                "Cleared ${kind.displayLabel.lowercase()}"
            } else {
                "Updated ${kind.displayLabel.lowercase()}"
            }
        }
    }

    fun setDirectionOverride(direction: ReadingDirection) {
        if (seriesKey.isBlank()) return
        viewModelScope.launch {
            readingsRepository.setDirectionOverride(seriesKey, direction)
            statusMessageFlow.value = "Reading mode: ${direction.displayLabel}"
        }
    }

    fun markChapterRead(chapterKey: String, read: Boolean) {
        if (seriesKey.isBlank()) return
        viewModelScope.launch {
            readingsRepository.markChapterReadState(seriesKey, chapterKey, read)
        }
    }

    fun refreshMetadata() {
        if (seriesKey.isBlank() || isRefreshingMetadataFlow.value) return
        viewModelScope.launch {
            isRefreshingMetadataFlow.value = true
            try {
                val isLocal = readingsRepository.observeSeries(seriesKey).first() != null
                if (isLocal) {
                    readingsRepository.refreshSeriesMetadata(seriesKey)
                        .onSuccess { statusMessageFlow.value = "Metadata refreshed" }
                        .onFailure { err -> statusMessageFlow.value = err.message ?: "Unable to refresh metadata" }
                } else {
                    readingsRepository.syncAssignedReadingChannels()
                    val nowLocal = readingsRepository.observeSeries(seriesKey).first() != null
                    if (!nowLocal) {
                        readingsRepository.refreshOnlinePreview(seriesKey, force = true)
                    }
                    statusMessageFlow.value = if (nowLocal) {
                        "Found uploaded chapters in library"
                    } else {
                        "Metadata refreshed · Not uploaded yet"
                    }
                }
            } finally {
                isRefreshingMetadataFlow.value = false
            }
        }
    }

    fun downloadChapter(chapterKey: String) {
        if (chapterKey in downloadingChaptersFlow.value) return
        viewModelScope.launch {
            downloadingChaptersFlow.update { it + chapterKey }
            try {
                readingsRepository.downloadChapterOffline(chapterKey)
                    .onSuccess { statusMessageFlow.value = "Saved chapter for offline reading" }
                    .onFailure { statusMessageFlow.value = it.message ?: "Chapter download failed" }
            } finally {
                downloadingChaptersFlow.update { it - chapterKey }
            }
        }
    }

    fun downloadUnreadBatch(limit: Int = 5) {
        if (seriesKey.isBlank()) return
        viewModelScope.launch {
            val targets = readingsRepository.observeSeries(seriesKey).first()
                ?.chapters
                ?.filter { !it.isDownloaded && it.progress?.isRead != true }
                ?.take(limit)
                .orEmpty()
            if (targets.isEmpty()) {
                statusMessageFlow.value = "No unread chapters left to download"
                return@launch
            }
            statusMessageFlow.value = "Downloading ${targets.size} chapter${if (targets.size == 1) "" else "s"}…"
            var okCount = 0
            targets.forEach { ch ->
                downloadingChaptersFlow.update { it + ch.entity.chapterKey }
                try {
                    if (readingsRepository.downloadChapterOffline(ch.entity.chapterKey).isSuccess) {
                        okCount++
                    }
                } finally {
                    downloadingChaptersFlow.update { it - ch.entity.chapterKey }
                }
            }
            statusMessageFlow.value = "Downloaded $okCount/${targets.size} chapters offline"
        }
    }

    fun removeDownload(chapterKey: String) {
        viewModelScope.launch {
            readingsRepository.removeOfflineDownload(chapterKey)
            statusMessageFlow.value = "Removed offline chapter"
        }
    }

    fun removeSeriesDownloads() {
        if (seriesKey.isBlank()) return
        viewModelScope.launch {
            val count = readingsRepository.removeSeriesDownloads(seriesKey)
            statusMessageFlow.value = if (count > 0) {
                "Removed $count offline chapter${if (count == 1) "" else "s"}"
            } else {
                "No offline chapters to remove"
            }
        }
    }

    fun dismissStatusMessage() {
        statusMessageFlow.value = null
    }
}
