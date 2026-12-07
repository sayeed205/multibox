package com.hitarashi.multibox.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.preferences.AppExperience
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.database.MediaEpisodeEntity
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.TraktAuthCoordinator
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
class VideoHubViewModelTest {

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
    fun `filters by media type and computes continue watching fraction`() = runTest {
        val showEp1 = MediaEpisodeGroup(
            episode = MediaEpisodeEntity("show|s1e1", "show", 1, 1, "Pilot", runtimeMinutes = 50),
            videoStreams = emptyList(),
            audioStreams = emptyList(),
            subtitleStreams = emptyList(),
            progress = MediaWatchProgressEntity(
                episodeKey = "show|s1e1",
                titleKey = "show",
                seasonNumber = 1,
                episodeNumber = 1,
                positionMs = 1_500_000L,
                durationMs = 3_000_000L,
                isWatched = false,
                lastWatchedAt = 5_000L
            )
        )
        val showTitle = MediaTitleWithStreams(
            title = MediaTitleEntity("show", "show", "Breaking Bad", rating = 9.5f),
            genres = listOf("Drama"),
            episodes = listOf(showEp1),
            latestProgress = showEp1.progress
        )
        val movieTitle = MediaTitleWithStreams(
            title = MediaTitleEntity("movie", "movie", "Inception", rating = 8.8f),
            genres = listOf("Sci-Fi"),
            episodes = listOf(
                MediaEpisodeGroup(
                    episode = MediaEpisodeEntity("movie|s0e1", "movie", 0, 1, "Inception"),
                    videoStreams = emptyList(),
                    audioStreams = emptyList(),
                    subtitleStreams = emptyList(),
                    progress = null
                )
            ),
            latestProgress = null
        )

        val repo = mockk<VideoCatalogRepository> {
            every { observeCatalogTitles() } returns flowOf(listOf(showTitle, movieTitle))
            every { observeVideoLists() } returns flowOf(emptyList())
            coEvery { searchOnlineTitles(any(), any()) } returns emptyList()
        }
        val tokenStore = mockk<AppleMusicTokenStore> {
            every { observeBotBinding() } returns flowOf(null)
        }
        val telegramAuthGateway = mockk<com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway> {
            every { authState } returns MutableStateFlow(com.hitarashi.multibox.core.model.telegram.TelegramAuthState.Ready)
            every { currentUser } returns MutableStateFlow(
                com.hitarashi.multibox.core.model.telegram.TelegramSessionUser(
                    id = 42L,
                    firstName = "Alice",
                    lastName = "Doe",
                    username = "alicedoe",
                    phoneNumber = "+15551234",
                    avatarPath = "/tmp/avatar.jpg"
                )
            )
        }
        val traktCoordinator = mockk<TraktAuthCoordinator> {
            every { authState } returns MutableStateFlow(TrackerAuthState.Connected("alice"))
        }
        val externalTrackerCoordinator = mockk<com.hitarashi.multibox.data.video.ExternalTrackerCoordinator>(relaxed = true) {
            every { simklAuthState } returns MutableStateFlow(TrackerAuthState.Disconnected)
            every { mdblistAuthState } returns MutableStateFlow(TrackerAuthState.Disconnected)
        }
        val prefs = mockk<UserPreferencesRepository> {
            every { activeExperienceFlow } returns flowOf(AppExperience.MUSIC)
        }
        val coordinator = mockk<com.hitarashi.multibox.data.telegram.TelegramChannelNotificationCoordinator> {
            every { isForegroundSyncing } returns MutableStateFlow(true)
        }

        val vm = VideoHubViewModel(
            repo,
            tokenStore,
            telegramAuthGateway,
            traktCoordinator,
            externalTrackerCoordinator,
            prefs,
            coordinator
        )
        val job = backgroundScope.launch(testDispatcher) { vm.uiState.collect() }

        // Background/foreground auto-sync must not show the manual refresh loading indicator.
        assertThat(vm.uiState.value.isSyncing).isFalse()
        assertThat(vm.uiState.value.shows).containsExactly(showTitle)
        assertThat(vm.uiState.value.movies).containsExactly(movieTitle)
        assertThat(vm.uiState.value.continueWatching).hasSize(1)
        assertThat(vm.uiState.value.continueWatching.first().progressFraction).isWithin(0.01f).of(0.5f)
        assertThat(vm.uiState.value.isTraktConnected).isTrue()
        assertThat(vm.uiState.value.isTelegramConnected).isTrue()
        assertThat(vm.uiState.value.telegramUser?.avatarPath).isEqualTo("/tmp/avatar.jpg")
        assertThat(vm.uiState.value.connectedTrackerLabels).containsExactly("Trakt · alice")

        vm.setFilter(VideoMediaType.MOVIE)
        assertThat(vm.uiState.value.filteredTitles).containsExactly(movieTitle)

        vm.setFilter(null)
        vm.setSearchQuery("Breaking")
        assertThat(vm.uiState.value.filteredTitles).containsExactly(showTitle)

        job.cancel()
    }
}
