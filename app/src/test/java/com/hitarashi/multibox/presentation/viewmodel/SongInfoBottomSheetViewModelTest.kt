package com.hitarashi.multibox.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.R
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.model.Song
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.jupiter.api.Test

class SongInfoBottomSheetViewModelTest {

    private val downloadManager = mockk<TelegramDownloadManager>(relaxed = true) {
        every { downloadStates } returns MutableStateFlow(emptyMap())
    }

    private val viewModel = SongInfoBottomSheetViewModel(
        musicDao = mockk(relaxed = true),
        musicBrainzRepository = mockk(relaxed = true),
        telegramDownloadManager = downloadManager,
        appContext = mockk(relaxed = true),
    )

    @Test
    fun `local song shows its file path under the localized path label`() {
        val info = viewModel.getSongLocationInfo(
            song(path = "/storage/emulated/0/Music/song.flac", contentUri = "content://media/external/audio/media/1")
        )

        assertThat(info.labelRes).isEqualTo(R.string.song_info_label_path)
        assertThat(info.value).isEqualTo("/storage/emulated/0/Music/song.flac")
        assertThat(info.isCloud).isFalse()
    }

    private fun song(path: String, contentUri: String) = Song(
        id = "1",
        title = "Song",
        artist = "Artist",
        artistId = 1L,
        album = "Album",
        albumId = 1L,
        path = path,
        contentUriString = contentUri,
        albumArtUriString = null,
        duration = 60_000L,
        mimeType = "audio/flac",
        bitrate = null,
        sampleRate = null,
    )
}
