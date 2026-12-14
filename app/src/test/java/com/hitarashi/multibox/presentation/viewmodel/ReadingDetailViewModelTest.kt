package com.hitarashi.multibox.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.data.database.ReadingChapterEntity
import com.hitarashi.multibox.data.database.ReadingProgressEntity
import com.hitarashi.multibox.data.database.ReadingSeriesEntity
import com.hitarashi.multibox.data.readings.ReadingChapterItem
import com.hitarashi.multibox.data.readings.ReadingChapterListEntry
import com.hitarashi.multibox.data.readings.ReadingSeriesUiModel
import com.hitarashi.multibox.data.readings.ReadingsRepository
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingChapterFilter
import com.hitarashi.multibox.shared.presentation.viewmodel.ReadingDetailViewModel
import com.hitarashi.multibox.shared.presentation.viewmodel.projectReadingDetailUiState
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingDetailViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @BeforeEach
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `projectReadingDetailUiState computes missing chapters and applies ALL UNREAD DOWNLOADED filters`() {
        val seriesKey = "reading:anilist:100"
        val ch1Read = ReadingChapterItem(
            entity = ReadingChapterEntity(
                chapterKey = "$seriesKey|c1",
                seriesKey = seriesKey,
                telegramChatId = 1L,
                telegramMessageId = 1L,
                telegramFileId = 1,
                telegramUniqueFileId = "u1",
                fileName = "c1.cbz",
                mimeType = "application/zip",
                fileSizeBytes = 100L,
                readingType = ReadingMediaType.MANGA.wireValue,
                chapterNumber = 1f
            ),
            progress = ReadingProgressEntity(
                chapterKey = "$seriesKey|c1",
                seriesKey = seriesKey,
                isRead = true
            ),
            sortChapter = 1f,
            isDownloaded = true
        )
        val ch3UnreadOnline = ReadingChapterItem(
            entity = ReadingChapterEntity(
                chapterKey = "$seriesKey|c3",
                seriesKey = seriesKey,
                telegramChatId = 1L,
                telegramMessageId = 3L,
                telegramFileId = 3,
                telegramUniqueFileId = "u3",
                fileName = "c3.cbz",
                mimeType = "application/zip",
                fileSizeBytes = 100L,
                readingType = ReadingMediaType.MANGA.wireValue,
                chapterNumber = 3f
            ),
            progress = null,
            sortChapter = 3f,
            isDownloaded = false
        )
        val model = ReadingSeriesUiModel(
            entity = ReadingSeriesEntity(
                seriesKey = seriesKey,
                readingType = ReadingMediaType.MANGA.wireValue,
                title = "Sample Manga"
            ),
            type = ReadingMediaType.MANGA,
            ids = com.hitarashi.multibox.core.model.media.MediaExternalIds(anilist = "100"),
            authors = emptyList(),
            artists = emptyList(),
            publishers = emptyList(),
            genres = emptyList(),
            tags = emptyList(),
            providerRatings = emptyList(),
            artworkOptions = emptyList(),
            effectiveDirection = ReadingDirection.RTL,
            chapters = listOf(ch1Read, ch3UnreadOnline),
            downloadedCount = 1,
            readChaptersCount = 1,
            totalChaptersCount = 2,
            latestProgress = null,
            chapterTitles = emptyMap(),
            isAvailableInLibrary = true
        )

        val allState = projectReadingDetailUiState(
            seriesKey = seriesKey,
            series = model,
            chapterFilter = ReadingChapterFilter.ALL,
            isRefreshingMetadata = false,
            downloadingChapters = emptySet(),
            statusMessage = null
        )
        assertThat(allState.displayChapters.missingNumbers).containsExactly(2)
        assertThat(allState.filteredRows).hasSize(3)
        assertThat(allState.filteredRows.any { it is ReadingChapterListEntry.Missing && it.chapterNumber == 2 }).isTrue()

        val unreadState = projectReadingDetailUiState(
            seriesKey = seriesKey,
            series = model,
            chapterFilter = ReadingChapterFilter.UNREAD,
            isRefreshingMetadata = false,
            downloadingChapters = emptySet(),
            statusMessage = null
        )
        assertThat(unreadState.filteredRows.map { it.stableKey }).containsExactly("$seriesKey|c3")

        val offlineState = projectReadingDetailUiState(
            seriesKey = seriesKey,
            series = model,
            chapterFilter = ReadingChapterFilter.DOWNLOADED,
            isRefreshingMetadata = false,
            downloadingChapters = emptySet(),
            statusMessage = null
        )
        assertThat(offlineState.filteredRows.map { it.stableKey }).containsExactly("$seriesKey|c1")
    }

    @Test
    fun `toggleLibrary and refreshMetadata update statusMessage and delegate to repository`() = runTest {
        val seriesKey = "reading:anilist:200"
        val model = ReadingSeriesUiModel(
            entity = ReadingSeriesEntity(
                seriesKey = seriesKey,
                readingType = ReadingMediaType.MANGA.wireValue,
                title = "Monster",
                isInLibrary = false
            ),
            type = ReadingMediaType.MANGA,
            ids = com.hitarashi.multibox.core.model.media.MediaExternalIds(anilist = "200"),
            authors = emptyList(),
            artists = emptyList(),
            publishers = emptyList(),
            genres = emptyList(),
            tags = emptyList(),
            providerRatings = emptyList(),
            artworkOptions = emptyList(),
            effectiveDirection = ReadingDirection.RTL,
            chapters = emptyList(),
            downloadedCount = 0,
            readChaptersCount = 0,
            totalChaptersCount = 0,
            latestProgress = null,
            chapterTitles = emptyMap(),
            isAvailableInLibrary = true
        )
        val repo = mockk<ReadingsRepository>(relaxed = true) {
            every { observeSeriesOrPreview(seriesKey) } returns flowOf(model)
            every { observeSeries(seriesKey) } returns flowOf(model)
            coEvery { refreshSeriesMetadata(seriesKey) } returns Result.success(Unit)
        }

        val vm = ReadingDetailViewModel(
            seriesKey = seriesKey,
            readingsRepository = repo
        )
        val collectJob = launch(testDispatcher) { vm.uiState.collect() }

        vm.toggleLibrary()
        coVerify { repo.toggleLibrary(seriesKey) }
        assertThat(vm.uiState.value.statusMessage).isEqualTo("Added to Reading List")

        vm.dismissStatusMessage()
        assertThat(vm.uiState.value.statusMessage).isNull()

        vm.refreshMetadata()
        coVerify { repo.refreshSeriesMetadata(seriesKey) }
        assertThat(vm.uiState.value.statusMessage).isEqualTo("Metadata refreshed")

        collectJob.cancel()
    }
}
