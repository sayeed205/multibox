package com.hitarashi.multibox.data.video

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.MediaScrobbleClient
import com.hitarashi.multibox.core.clients.MediaScrobbleEvent
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.PendingMediaScrobbleEntity
import com.hitarashi.multibox.data.preferences.TrackerPreferencesRepository
import com.hitarashi.multibox.data.preferences.TrackerProviderPreferences
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MediaScrobbleCoordinatorTest {

    @Test
    fun `enqueueScrobble stores pending item offline without remote push, then flushes when online`() = runTest {
        val offlineState = MutableStateFlow(true)
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns offlineState
        }
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val traktClient = mockk<MediaScrobbleClient>(relaxed = true) {
            every { provider } returns MediaTrackerProvider.TRAKT
            every { authState } returns MutableStateFlow(TrackerAuthState.Connected("alex"))
            coEvery { scrobble(any()) } returns Result.success(Unit)
        }
        val disconnectedAniList = mockk<MediaScrobbleClient>(relaxed = true) {
            every { provider } returns MediaTrackerProvider.ANILIST
            every { authState } returns MutableStateFlow(TrackerAuthState.Disconnected)
        }

        val pendingRow = PendingMediaScrobbleEntity(
            id = 7L,
            provider = MediaTrackerProvider.TRAKT.id,
            mediaType = VideoMediaType.ANIME.wireValue,
            tmdbId = "1429",
            anilistId = "16498",
            seasonNumber = 1,
            episodeNumber = 4,
            progressPercent = 96f,
            watchedAtEpochSec = 1_700_000_000L,
            isCompleted = true,
            createdAtMs = 1_700_000_000L
        )
        coEvery { dao.enqueuePendingScrobble(any()) } returns 7L
        coEvery { dao.getPendingScrobbles(50) } returns listOf(pendingRow)

        val trackerPrefs = mockk<TrackerPreferencesRepository>(relaxed = true) {
            coEvery { getPreferences(any()) } returns TrackerProviderPreferences()
        }
        val coordinator = MediaScrobbleCoordinator(
            clients = setOf(traktClient, disconnectedAniList),
            mediaCatalogDao = dao,
            userPreferencesRepository = prefs,
            trackerPreferencesRepository = trackerPrefs
        )

        val queuedCount = coordinator.enqueueScrobble(
            MediaScrobbleEvent(
                type = VideoMediaType.ANIME,
                ids = MediaExternalIds(tmdb = "1429", anilist = "16498"),
                seasonNumber = 1,
                episodeNumber = 4,
                progressPercent = 96f
            )
        )
        assertThat(queuedCount).isEqualTo(1)
        coVerify(exactly = 1) { dao.enqueuePendingScrobble(match { it.provider == "trakt" && it.episodeNumber == 4 }) }
        coVerify(exactly = 0) { traktClient.scrobble(any()) }

        // Back online -> flush delivers scrobble and removes outbox row
        offlineState.value = false
        val flushed = coordinator.flushPendingScrobbles()
        assertThat(flushed).isEqualTo(1)
        coVerify(exactly = 1) { traktClient.scrobble(match { it.seasonNumber == 1 && it.episodeNumber == 4 }) }
        coVerify(exactly = 1) { dao.deletePendingScrobble(7L) }
    }

    @Test
    fun `enqueueScrobble skips connected provider when per-provider scrobbleEnabled is false`() = runTest {
        val prefs = mockk<UserPreferencesRepository>(relaxed = true) {
            every { offlineModeEnabledFlow } returns MutableStateFlow(true)
        }
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        val simklClient = mockk<MediaScrobbleClient>(relaxed = true) {
            every { provider } returns MediaTrackerProvider.SIMKL
            every { authState } returns MutableStateFlow(TrackerAuthState.Connected("simkl_user"))
        }
        val mdblistClient = mockk<MediaScrobbleClient>(relaxed = true) {
            every { provider } returns MediaTrackerProvider.MDBLIST
            every { authState } returns MutableStateFlow(TrackerAuthState.Connected("mdb_user"))
        }
        val trackerPrefs = mockk<TrackerPreferencesRepository>(relaxed = true) {
            coEvery { getPreferences(MediaTrackerProvider.SIMKL) } returns TrackerProviderPreferences(scrobbleEnabled = false)
            coEvery { getPreferences(MediaTrackerProvider.MDBLIST) } returns TrackerProviderPreferences(scrobbleEnabled = true)
        }
        val coordinator = MediaScrobbleCoordinator(
            clients = setOf(simklClient, mdblistClient),
            mediaCatalogDao = dao,
            userPreferencesRepository = prefs,
            trackerPreferencesRepository = trackerPrefs
        )
        val queued = coordinator.enqueueScrobble(
            MediaScrobbleEvent(
                type = VideoMediaType.MOVIE,
                ids = MediaExternalIds(tmdb = "27205", imdb = "tt1375666"),
                progressPercent = 95f
            )
        )
        assertThat(queued).isEqualTo(1)
        coVerify(exactly = 1) { dao.enqueuePendingScrobble(match { it.provider == "mdblist" }) }
        coVerify(exactly = 0) { dao.enqueuePendingScrobble(match { it.provider == "simkl" }) }
    }
}
