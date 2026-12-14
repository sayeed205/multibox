package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.core.model.media.ReadingColorMode
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.readings.ReadingChapterItem
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.data.readings.ReadingsRepository
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class ReaderColorFilter(val displayName: String) {
    NATURAL("Natural"),
    CRISP_BNW("Crisp B&W"),
    WARM_PAPER("Warm Paper")
}

data class ReadingReaderUiState(
    val series: ReadingSeriesUiModel? = null,
    val currentChapter: ReadingChapterItem? = null,
    val previousChapter: ReadingChapterItem? = null,
    val nextChapter: ReadingChapterItem? = null,
    val pages: List<String> = emptyList(),
    val initialPage: Int = 0,
    val currentPage: Int = 0,
    val direction: ReadingDirection = ReadingDirection.RTL,
    val colorFilter: ReaderColorFilter = ReaderColorFilter.NATURAL,
    val keepScreenOn: Boolean = true,
    val isLoading: Boolean = true,
    val downloadProgress: Float? = null,
    val downloadStatusText: String? = null,
    val errorMessage: String? = null
)

open class ReadingReaderViewModel(
    private val seriesKey: String,
    initialChapterKey: String,
    private val readingsRepository: ReadingsRepository,
    private val telegramGateway: TelegramFileStreamGateway
) : ViewModel() {

    private val activeChapterKey = MutableStateFlow(initialChapterKey)
    private val loadedPages = MutableStateFlow<List<String>>(emptyList())
    private val currentPage = MutableStateFlow(0)
    private val initialPage = MutableStateFlow(0)
    private val isLoading = MutableStateFlow(true)
    private val downloadProgress = MutableStateFlow<Float?>(null)
    private val downloadStatusText = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val directionOverride = MutableStateFlow<ReadingDirection?>(null)
    private val colorFilter = MutableStateFlow(ReaderColorFilter.NATURAL)
    private val keepScreenOn = MutableStateFlow(true)

    private var downloadObserverJob: Job? = null

    val uiState: StateFlow<ReadingReaderUiState> = combine(
        readingsRepository.observeSeries(seriesKey),
        activeChapterKey,
        loadedPages,
        combine(
            currentPage,
            initialPage,
            isLoading,
            downloadProgress,
            downloadStatusText
        ) { cur, initP, load, dlProg, dlText ->
            ReaderProgressSlice(cur, initP, load, dlProg, dlText)
        },
        combine(errorMessage, directionOverride, colorFilter, keepScreenOn) { err, dir, filter, keepOn ->
            ReaderPrefSlice(err, dir, filter, keepOn)
        }
    ) { series, chapterKey, pages, prog, prefs ->
        val chapters = series?.chapters.orEmpty()
        val idx = chapters.indexOfFirst { it.entity.chapterKey == chapterKey }
        val currentCh = chapters.getOrNull(idx)
        val prevCh = if (idx > 0) chapters[idx - 1] else null
        val nextCh = if (idx >= 0 && idx < chapters.lastIndex) chapters[idx + 1] else null

        val effectiveDir = prefs.directionOverride
            ?: currentCh?.entity?.direction?.let { ReadingDirection.fromWire(it) }
            ?: series?.effectiveDirection
            ?: ReadingDirection.RTL

        ReadingReaderUiState(
            series = series,
            currentChapter = currentCh,
            previousChapter = prevCh,
            nextChapter = nextCh,
            pages = pages,
            initialPage = prog.initialPage,
            currentPage = prog.currentPage,
            direction = effectiveDir,
            colorFilter = prefs.colorFilter,
            keepScreenOn = prefs.keepScreenOn,
            isLoading = prog.isLoading,
            downloadProgress = prog.downloadProgress,
            downloadStatusText = prog.downloadStatusText,
            errorMessage = prefs.errorMessage
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReadingReaderUiState())

    init {
        loadChapter(initialChapterKey)
    }

    fun loadChapter(chapterKey: String) {
        activeChapterKey.value = chapterKey
        isLoading.value = true
        downloadProgress.value = null
        downloadStatusText.value = null
        errorMessage.value = null
        loadedPages.value = emptyList()
        downloadObserverJob?.cancel()

        viewModelScope.launch {
            val series = readingsRepository.observeSeries(seriesKey).firstOrNull()
            val ch = series?.chapters?.firstOrNull { it.entity.chapterKey == chapterKey }
            if (ch?.entity?.colorMode == ReadingColorMode.BNW.wireValue && colorFilter.value == ReaderColorFilter.NATURAL) {
                // Keep Natural by default so grayscale artwork stays faithful; user can toggle Crisp B&W anytime.
            }
            if (ch != null && !ch.isDownloaded) {
                val expectedBytes = ch.entity.fileSizeBytes
                downloadObserverJob = launch {
                    telegramGateway.fileStreamUpdates.collect { state ->
                        if (state.fileId == ch.entity.telegramFileId ||
                            (expectedBytes > 0L && state.totalSize == expectedBytes)
                        ) {
                            val total = state.totalSize.takeIf { it > 0L } ?: expectedBytes
                            val downloaded = state.downloadedPrefixSize
                            if (total > 0L && downloaded > 0L) {
                                downloadProgress.value = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                val downloadedMb = ((downloaded / 1_048_576.0) * 10).roundToInt() / 10.0
                                val totalMb = ((total / 1_048_576.0) * 10).roundToInt() / 10.0
                                downloadStatusText.value = "$downloadedMb / $totalMb MB"
                            }
                        }
                    }
                }
            }

            val progress = ch?.progress
            val resumePage = if (progress != null && !progress.isRead && progress.currentPage > 0) {
                progress.currentPage
            } else {
                0
            }

            readingsRepository.ensureChapterReady(chapterKey)
                .onSuccess { extracted ->
                    downloadObserverJob?.cancel()
                    val safeInit = resumePage.coerceIn(0, (extracted.pagePaths.size - 1).coerceAtLeast(0))
                    initialPage.value = safeInit
                    currentPage.value = safeInit
                    loadedPages.value = extracted.pagePaths
                    isLoading.value = false
                    downloadProgress.value = null
                    downloadStatusText.value = null
                    readingsRepository.updateReadingProgress(
                        seriesKey = seriesKey,
                        chapterKey = chapterKey,
                        currentPage = safeInit,
                        totalPages = extracted.pagePaths.size
                    )
                }
                .onFailure { err ->
                    downloadObserverJob?.cancel()
                    errorMessage.value = err.message ?: "Unable to open reading chapter"
                    isLoading.value = false
                    downloadProgress.value = null
                    downloadStatusText.value = null
                }
        }
    }

    fun onPageChanged(pageIndex: Int) {
        val total = loadedPages.value.size
        if (total <= 0) return
        val clamped = pageIndex.coerceIn(0, total - 1)
        if (currentPage.value == clamped) return
        currentPage.value = clamped
        val key = activeChapterKey.value
        viewModelScope.launch {
            readingsRepository.updateReadingProgress(
                seriesKey = seriesKey,
                chapterKey = key,
                currentPage = clamped,
                totalPages = total
            )
        }
    }

    fun setDirection(direction: ReadingDirection) {
        directionOverride.value = direction
        viewModelScope.launch {
            readingsRepository.setDirectionOverride(seriesKey, direction)
        }
    }

    fun setColorFilter(filter: ReaderColorFilter) {
        colorFilter.value = filter
    }

    fun setKeepScreenOn(enabled: Boolean) {
        keepScreenOn.value = enabled
    }

    private data class ReaderProgressSlice(
        val currentPage: Int,
        val initialPage: Int,
        val isLoading: Boolean,
        val downloadProgress: Float?,
        val downloadStatusText: String?
    )

    private data class ReaderPrefSlice(
        val errorMessage: String?,
        val directionOverride: ReadingDirection?,
        val colorFilter: ReaderColorFilter,
        val keepScreenOn: Boolean
    )
}
