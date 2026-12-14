package com.hitarashi.multibox.data.applemusic

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.applemusic.TelegramPreferredCodec
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamState
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.database.AppleCatalogDao
import com.hitarashi.multibox.data.database.AppleTrackEntity
import com.hitarashi.multibox.data.database.TelegramTrackVariantEntity
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
class TelegramDownloadManagerTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `enqueueDownload copies downloaded file to Multibox Music tree and updates localPath`() = runTest {
        val tdTempFile = File(tempDir, "tdlib_cached.bin").apply { writeText("audio-bytes") }
        val musicRoot = File(tempDir, "Download/Multibox/Music").apply { mkdirs() }
        val variantAlac = TelegramTrackVariantEntity(
            appleTrackId = "100",
            codec = "alac",
            telegramChatId = -1001L,
            telegramMessageId = 55L,
            fileId = 10,
            uniqueFileId = "u10",
            fileName = "01 - Track.m4a",
            mimeType = "audio/mp4",
            fileSizeBytes = 11L,
            durationSec = 180
        )
        val trackMeta = AppleTrackEntity(
            trackId = "100",
            title = "Midnight",
            artistName = "Artist A",
            albumName = "Album B"
        )

        val gateway = mockk<TelegramFileStreamGateway> {
            every { fileStreamUpdates } returns emptyFlow()
            coEvery { resolvePlayableFileId(10, -1001L, 55L) } returns Result.success(10)
            coEvery { requestFileStream(10, 0L) } returns Result.success(
                TelegramFileStreamState(10, 11L, tdTempFile.absolutePath, 0L, 11L, true)
            )
        }
        val dao = mockk<AppleCatalogDao>(relaxUnitFun = true) {
            coEvery { getAllVariants() } returns listOf(variantAlac)
            coEvery { getTracksByIds(listOf("100")) } returns listOf(trackMeta)
        }
        val repo = mockk<AppleCatalogRepository>(relaxUnitFun = true)
        val codecSupport = mockk<PlatformAudioCodecSupport> {
            every { supportsDolbyEac3() } returns false
        }
        val prefs = mockk<UserPreferencesRepository> {
            every { telegramPreferredCodecFlow } returns flowOf(TelegramPreferredCodec.ALAC)
        }

        var writtenPath: String? = null
        coEvery { dao.updateVariantLocalPath("100", "alac", any()) } answers {
            writtenPath = thirdArg()
        }

        val manager = TelegramDownloadManager(
            telegramGateway = gateway,
            appleCatalogDao = dao,
            appleCatalogRepository = repo,
            codecSupport = codecSupport,
            userPreferencesRepository = prefs,
            ioDispatcher = Dispatchers.IO,
            destinationResolver = { artist, album, title, codecLabel, fileName, mimeType ->
                File(File(File(musicRoot, artist), album), "$title [$codecLabel].m4a").absolutePath
            },
            deleteFile = { path -> path?.let { File(it).delete() } == true }
        )

        manager.enqueueDownload("100")

        val deadline = System.currentTimeMillis() + 3_000L
        while (writtenPath == null && System.currentTimeMillis() < deadline) {
            delay(25L)
        }

        val finalFile = writtenPath?.let(::File)
        assertThat(finalFile).isNotNull()
        assertThat(finalFile!!.exists()).isTrue()
        assertThat(finalFile.readText()).isEqualTo("audio-bytes")
        assertThat(finalFile.absolutePath).contains("Artist A/Album B/Midnight [ALAC].m4a")
        coVerify { repo.refreshMusicLibraryProjection() }
    }

    @Test
    fun `deleteDownload removes managed file, clears DB path, and refreshes projection`() = runTest {
        val localAudio = File(tempDir, "offline.m4a").apply { writeText("bytes") }
        val variant = TelegramTrackVariantEntity(
            appleTrackId = "100",
            codec = "alac",
            telegramChatId = -1001L,
            telegramMessageId = 55L,
            fileId = 10,
            uniqueFileId = "u10",
            fileName = "offline.m4a",
            localPath = localAudio.absolutePath
        )
        val gateway = mockk<TelegramFileStreamGateway>(relaxed = true)
        val dao = mockk<AppleCatalogDao>(relaxUnitFun = true) {
            coEvery { getAllVariants() } returns listOf(variant)
        }
        val repo = mockk<AppleCatalogRepository>(relaxUnitFun = true)
        val codecSupport = mockk<PlatformAudioCodecSupport> { every { supportsDolbyEac3() } returns false }
        val prefs = mockk<UserPreferencesRepository> {
            every { telegramPreferredCodecFlow } returns flowOf(TelegramPreferredCodec.AUTO)
        }

        val manager = TelegramDownloadManager(
            telegramGateway = gateway,
            appleCatalogDao = dao,
            appleCatalogRepository = repo,
            codecSupport = codecSupport,
            userPreferencesRepository = prefs,
            ioDispatcher = Dispatchers.IO,
            destinationResolver = { _, _, _, _, _, _ -> File(tempDir, "unused.m4a").absolutePath },
            deleteFile = { path -> path?.let { File(it).delete() } == true }
        )

        manager.deleteDownload("100", "alac")

        assertThat(localAudio.exists()).isFalse()
        coVerify { dao.clearVariantLocalPath("100", "alac") }
        coVerify { repo.refreshMusicLibraryProjection() }
    }
}
