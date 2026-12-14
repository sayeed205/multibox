package com.hitarashi.multibox.presentation.viewmodel

import android.content.Context
import android.net.Uri
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.Futures
import com.hitarashi.multibox.MainCoroutineExtension
import com.hitarashi.multibox.core.playback.AudioPlaybackSnapshot
import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.data.media.MediaControllerFactory
import com.hitarashi.multibox.data.media.MediaMapper
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.data.service.player.DualPlayerEngine
import com.hitarashi.multibox.data.usb.UsbDirectDacManager
import com.hitarashi.multibox.data.worker.SyncManager
import com.hitarashi.multibox.di.DispatcherProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.DailyMixStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.LibraryStateHolder
import com.hitarashi.multibox.shared.presentation.viewmodel.ListeningStatsTracker
import com.hitarashi.multibox.shared.presentation.viewmodel.SearchStateHolder
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainCoroutineExtension::class)
class AndroidPlaybackSessionCoordinatorTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context: Context = mockk(relaxed = true)
    private val musicRepository: MusicRepository = mockk(relaxed = true)
    private val userPreferencesRepository: UserPreferencesRepository = mockk(relaxed = true)
    private val syncManager: SyncManager = mockk(relaxed = true)
    private val dualPlayerEngine: DualPlayerEngine = mockk(relaxed = true)
    private val listeningStatsTracker: ListeningStatsTracker = mockk(relaxed = true)
    private val dailyMixStateHolder: DailyMixStateHolder = mockk(relaxed = true)
    private val playbackStateHolder: PlaybackStateHolder = mockk(relaxed = true)
    private val connectivityStateHolder: ConnectivityStateHolder = mockk(relaxed = true)
    private val sleepTimerStateHolder: SleepTimerStateHolder = mockk(relaxed = true)
    private val searchStateHolder: SearchStateHolder = mockk(relaxed = true)
    private val libraryStateHolder: LibraryStateHolder = mockk(relaxed = true)
    private val externalMediaStateHolder: ExternalMediaStateHolder = mockk(relaxed = true)
    private val themeStateHolder: ThemeStateHolder = mockk(relaxed = true)
    private val usbDirectDacManager: UsbDirectDacManager = mockk(relaxed = true)
    private val audioPlayerEngine: AudioPlayerEngine = mockk(relaxed = true)
    private val sessionToken: SessionToken = mockk(relaxed = true)
    private val mediaControllerFactory: MediaControllerFactory = mockk()
    private val mediaController: MediaController = mockk(relaxed = true)
    private val mediaMapper: MediaMapper = mockk(relaxed = true)

    private val dispatchers = object : DispatcherProvider {
        override val main: CoroutineDispatcher = testDispatcher
        override val io: CoroutineDispatcher = testDispatcher
        override val default: CoroutineDispatcher = testDispatcher
    }

    private lateinit var coordinator: AndroidPlaybackSessionCoordinator

    @BeforeEach
    fun setUp() {
        every { playbackStateHolder.stablePlayerState } returns MutableStateFlow(StablePlayerState())
        every { playbackStateHolder.currentPosition } returns MutableStateFlow(0L)
        every { themeStateHolder.activePlayerColorSchemePair } returns MutableStateFlow(null)
        every { themeStateHolder.currentAlbumArtUri } returns MutableStateFlow(null)
        every { userPreferencesRepository.navBarCornerRadiusFlow } returns flowOf(28)
        every { userPreferencesRepository.persistentShuffleEnabledFlow } returns flowOf(false)
        every { syncManager.isSyncing } returns MutableStateFlow(false)
        every { audioPlayerEngine.state } returns MutableStateFlow(AudioPlaybackSnapshot())
        every { mediaController.isConnected } returns true
        every { mediaController.repeatMode } returns Player.REPEAT_MODE_OFF
        every { mediaController.currentMediaItem } returns null
        every { mediaControllerFactory.create(any(), any(), any()) } returns Futures.immediateFuture(mediaController)

        coordinator = AndroidPlaybackSessionCoordinator(
            context = context,
            musicRepository = musicRepository,
            userPreferencesRepository = userPreferencesRepository,
            syncManager = syncManager,
            dualPlayerEngine = dualPlayerEngine,
            listeningStatsTracker = listeningStatsTracker,
            dailyMixStateHolder = dailyMixStateHolder,
            playbackStateHolder = playbackStateHolder,
            connectivityStateHolder = connectivityStateHolder,
            sleepTimerStateHolder = sleepTimerStateHolder,
            searchStateHolder = searchStateHolder,
            libraryStateHolder = libraryStateHolder,
            externalMediaStateHolder = externalMediaStateHolder,
            themeStateHolder = themeStateHolder,
            usbDirectDacManager = usbDirectDacManager,
            audioPlayerEngine = audioPlayerEngine,
            sessionToken = sessionToken,
            mediaControllerFactory = mediaControllerFactory,
            dispatchers = dispatchers,
            mediaMapper = mediaMapper
        )
    }

    @Test
    fun `triggerShuffleAllFromTile shuffles bounded repository songs onto engine`() = runTest(testDispatcher) {
        val sampleSongs = listOf(testSong("1"), testSong("2"))
        coEvery { musicRepository.getRandomSongs(10_000) } returns sampleSongs

        coordinator.triggerShuffleAllFromTile()
        advanceUntilIdle()

        verify { audioPlayerEngine.setShuffleEnabled(true) }
        verify { audioPlayerEngine.playSongs(match { it.toSet() == sampleSongs.toSet() }, 0, true) }
    }

    @Test
    fun `playExternalUri resolves song queue and starts engine playback`() = runTest(testDispatcher) {
        val uri: Uri = mockk()
        val externalSong = testSong("ext_1")
        val loaded = ExternalSongLoadResult(externalSong, relativePath = null, bucketId = null, displayName = "Track")
        coEvery { externalMediaStateHolder.buildExternalSongFromUri(uri) } returns loaded
        coEvery { externalMediaStateHolder.buildExternalQueue(loaded, uri) } returns listOf(externalSong)

        coordinator.playExternalUri(uri)
        advanceUntilIdle()

        verify { playbackStateHolder.setCurrentPosition(0L) }
        verify { audioPlayerEngine.playSongs(listOf(externalSong), 0, true) }
    }

    @Test
    fun `transport and search helpers delegate cleanly`() {
        coordinator.playPause()
        coordinator.seekTo(12_345L)
        coordinator.performSearch("sam smith")

        verify { audioPlayerEngine.playPause() }
        verify { audioPlayerEngine.seekTo(12_345L) }
        verify { searchStateHolder.performSearch("sam smith") }
    }

    private fun testSong(id: String) = Song(
        id = id,
        title = "Track $id",
        artist = "Artist",
        artistId = 1L,
        album = "Album",
        albumId = 1L,
        path = "/music/$id.m4a",
        contentUriString = "content://media/external/audio/media/$id",
        albumArtUriString = null,
        duration = 180_000L,
        mimeType = "audio/alac",
        bitrate = 1_388_000,
        sampleRate = 44_100
    )
}
