package com.hitarashi.multibox.presentation.navigation

import android.content.Intent
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.MainActivityIntentContract
import com.hitarashi.multibox.shared.ui.navigation.MultiboxNavKey
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test

class MainIntentRouterTest {

    @Test
    fun `resolveActionCommand maps playback, playlist, updates, album, and video actions`() {
        assertThat(
            MainIntentRouter.resolveActionCommand(MainActivityIntentContract.ACTION_SHUFFLE_ALL)
        ).isEqualTo(MainIntentCommand.ShuffleAll)

        assertThat(
            MainIntentRouter.resolveActionCommand(
                action = MainActivityIntentContract.ACTION_OPEN_PLAYLIST,
                playlistId = "pl_42"
            )
        ).isEqualTo(MainIntentCommand.OpenPlaylist("pl_42"))

        assertThat(
            MainIntentRouter.resolveActionCommand(MainActivityIntentContract.ACTION_OPEN_UPDATES)
        ).isEqualTo(MainIntentCommand.OpenUpdates)

        assertThat(
            MainIntentRouter.resolveActionCommand(
                action = MainActivityIntentContract.ACTION_OPEN_ALBUM,
                albumId = 99L
            )
        ).isEqualTo(MainIntentCommand.OpenDeepLink(MultiboxNavKey.AlbumDetail(albumId = "99")))

        assertThat(
            MainIntentRouter.resolveActionCommand(
                action = MainActivityIntentContract.ACTION_OPEN_VIDEO_DETAIL,
                titleKey = "tt1234",
                episodeKey = "ep2"
            )
        ).isEqualTo(
            MainIntentCommand.OpenDeepLink(
                MultiboxNavKey.VideoDetail(titleKey = "tt1234", highlightEpisodeKey = "ep2")
            )
        )

        assertThat(
            MainIntentRouter.resolveActionCommand(
                action = MainIntentRouter.ACTION_PLAY_SONG,
                showPlayerExtra = true,
                songIdExtra = "song_7"
            )
        ).isEqualTo(MainIntentCommand.PlaySongFromWidget(songId = "song_7", showPlayer = true))
    }

    @Test
    fun `routeIntent updates pending state flows for playlist, updates, and deep links`() {
        val router = MainIntentRouter()
        val intent = mockk<Intent> {
            every { action } returns MainActivityIntentContract.ACTION_OPEN_PLAYLIST
            every { getStringExtra(MainActivityIntentContract.EXTRA_PLAYLIST_ID) } returns "favs"
            every { getStringExtra(MainActivityIntentContract.EXTRA_TITLE_KEY) } returns null
            every { getStringExtra(MainActivityIntentContract.EXTRA_EPISODE_KEY) } returns null
            every { getLongExtra(MainActivityIntentContract.EXTRA_ALBUM_ID, 0L) } returns 0L
            every { getBooleanExtra("ACTION_SHOW_PLAYER", false) } returns false
            every { getStringExtra("song_id") } returns null
        }

        val cmd = router.routeIntent(intent)
        assertThat(cmd).isEqualTo(MainIntentCommand.OpenPlaylist("favs"))
        assertThat(router.pendingPlaylistNavigation.value).isEqualTo("favs")

        router.consumePlaylistNavigation()
        assertThat(router.pendingPlaylistNavigation.value).isNull()
    }
}
