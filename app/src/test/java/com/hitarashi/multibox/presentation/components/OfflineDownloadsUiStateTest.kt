package com.hitarashi.multibox.presentation.components

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackWithVariants
import com.hitarashi.multibox.data.applemusic.TelegramDownloadState
import com.hitarashi.multibox.data.applemusic.TelegramVariantKey
import org.junit.jupiter.api.Test

class OfflineDownloadsUiStateTest {

    private fun variant(
        trackId: String,
        codec: String,
        localPath: String? = null,
        size: Long = 10_000_000L
    ) = AppleMusicAudioVariant(
        appleTrackId = trackId,
        codec = codec,
        telegramChatId = -100L,
        telegramMessageId = 1L,
        fileId = 10,
        uniqueFileId = "u_$trackId",
        fileName = "${trackId}_$codec.m4a",
        mimeType = "audio/mp4",
        fileSizeBytes = size,
        durationSec = 180,
        localPath = localPath,
        addedAt = 0L
    )

    private fun meta(trackId: String, title: String) = AppleMusicTrackMetadata(
        trackId = trackId,
        title = title,
        artistName = "Artist",
        albumName = "Album",
        durationMs = 180_000L
    )

    @Test
    fun `buildOfflineDownloadsUiState summarizes active downloads and offline storage totals`() {
        val zebraVar = variant("100", "alac", localPath = "/music/zebra.m4a", size = 5_000_000L)
        val alphaVar = variant("200", "aac", localPath = "/music/alpha.m4a", size = 2_000_000L)
        val cloudVar = variant("300", "ec-3", localPath = null)
        val tracks = listOf(
            AppleMusicTrackWithVariants(
                appleTrackId = "100",
                metadata = meta("100", "Zebra Song"),
                variants = listOf(zebraVar),
                preferredVariant = zebraVar
            ),
            AppleMusicTrackWithVariants(
                appleTrackId = "200",
                metadata = meta("200", "Alpha Song"),
                variants = listOf(alphaVar),
                preferredVariant = alphaVar
            ),
            AppleMusicTrackWithVariants(
                appleTrackId = "300",
                metadata = meta("300", "Cloud Streaming"),
                variants = listOf(cloudVar),
                preferredVariant = cloudVar
            )
        )
        val states = mapOf(
            TelegramVariantKey("300", "ec-3") to TelegramDownloadState.Downloading(
                fileId = 55,
                downloadedBytes = 1_048_576L,
                totalBytes = 4_194_304L
            ),
            TelegramVariantKey("400", "aac") to TelegramDownloadState.Failed("Network timeout")
        )

        val uiState = buildOfflineDownloadsUiState(
            tracks = tracks,
            downloadStates = states,
            fileSizeLookup = { path ->
                when (path) {
                    "/music/zebra.m4a" -> 12_582_912L
                    "/music/alpha.m4a" -> 4_194_304L
                    else -> null
                }
            }
        )

        assertThat(uiState.downloadedCount).isEqualTo(2)
        assertThat(uiState.downloadedTracks.map { it.title }).containsExactly("Alpha Song", "Zebra Song").inOrder()
        assertThat(uiState.totalStorageBytes).isEqualTo(16_777_216L)
        assertThat(uiState.activeCount).isEqualTo(1)
        assertThat(uiState.failedCount).isEqualTo(1)
        assertThat(uiState.activeDownloads.first().isDownloading).isTrue()
        assertThat(uiState.activeDownloads.last().isFailed).isTrue()
    }

    @Test
    fun `formatStorageBytes formats MB and GB consistently`() {
        assertThat(formatStorageBytes(0L)).isEqualTo("0 MB")
        assertThat(formatStorageBytes(5L * 1024L * 1024L)).isEqualTo("5.00 MB")
        assertThat(formatStorageBytes(25L * 1024L * 1024L)).isEqualTo("25.0 MB")
        assertThat(formatStorageBytes(2L * 1024L * 1024L * 1024L)).isEqualTo("2.00 GB")
    }
}
