package com.hitarashi.multibox.data.video

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import com.hitarashi.multibox.core.clients.RemoteWatchedEntry
import com.hitarashi.multibox.core.clients.TrackerAuthState
import com.hitarashi.multibox.core.clients.TraktClientIdProvider
import com.hitarashi.multibox.core.clients.tracker.TraktClientAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.data.database.MediaCatalogDao
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.database.MediaWatchProgressEntity
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class TraktAuthCoordinatorTest {

    @Test
    fun `matches registered trakt redirect callback scheme only`() = runTest {
        val traktClient = mockk<TraktClientAdapter>(relaxed = true) {
            every { authState } returns MutableStateFlow(TrackerAuthState.Disconnected)
        }
        val coordinator = TraktAuthCoordinator(
            traktClient = traktClient,
            clientIdProvider = TraktClientIdProvider { "trakt-id" },
            mediaCatalogDao = mockk(relaxed = true),
            scrobbleCoordinator = mockk(relaxed = true),
            scope = TestScope(testScheduler)
        )

        assertThat(coordinator.isTraktRedirectUri("multibox://oauth/callback/trakt?code=abc123")).isTrue()
        assertThat(coordinator.isTraktRedirectUri("content://media/external/video/1")).isFalse()
        assertThat(coordinator.hasClientIdConfigured()).isTrue()
        assertThat(coordinator.provider()).isEqualTo(MediaTrackerProvider.TRAKT)
    }

    @Test
    fun `syncWatchedHistory marks matching local shows and movies watched in Room`() = runTest {
        val traktClient = mockk<TraktClientAdapter>(relaxed = true) {
            every { authState } returns MutableStateFlow(TrackerAuthState.Connected("alice"))
        }
        val dao = mockk<MediaCatalogDao>(relaxed = true)
        coEvery { traktClient.pullWatchedHistory() } returns Result.success(
            listOf(
                RemoteWatchedEntry(
                    ids = MediaExternalIds(tmdb = "27205", imdb = "tt1375666"),
                    type = VideoMediaType.MOVIE,
                    watchedAtEpochSec = 1_700_000_000L
                ),
                RemoteWatchedEntry(
                    ids = MediaExternalIds(tvdb = "81189"),
                    type = VideoMediaType.SHOW,
                    seasonNumber = 1,
                    episodeNumber = 1,
                    watchedAtEpochSec = 1_700_000_500L
                )
            )
        )
        coEvery { dao.getAllTitles() } returns listOf(
            MediaTitleEntity(titleKey = "tmdb:27205", mediaType = "movie", title = "Inception", tmdbId = "27205"),
            MediaTitleEntity(titleKey = "tvdb:81189", mediaType = "show", title = "Breaking Bad", tvdbId = "81189")
        )
        coEvery { dao.getProgressForEpisode(any()) } returns null

        val saved = mutableListOf<MediaWatchProgressEntity>()
        val progressSlot = slot<MediaWatchProgressEntity>()
        coEvery { dao.upsertWatchProgress(capture(progressSlot)) } answers {
            saved += progressSlot.captured
        }

        val coordinator = TraktAuthCoordinator(
            traktClient = traktClient,
            clientIdProvider = TraktClientIdProvider { "trakt-id" },
            mediaCatalogDao = dao,
            scrobbleCoordinator = mockk(relaxed = true),
            scope = TestScope(testScheduler)
        )

        val count = coordinator.syncWatchedHistory().getOrThrow()
        assertThat(count).isEqualTo(2)
        assertThat(saved.map { it.episodeKey }).containsExactly("tmdb:27205|s0e1", "tvdb:81189|s1e1")
        assertThat(saved.all { it.isWatched }).isTrue()
        coVerify(exactly = 2) { dao.upsertWatchProgress(any()) }
    }
}
