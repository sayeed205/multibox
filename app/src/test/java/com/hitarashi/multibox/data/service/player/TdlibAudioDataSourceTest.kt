package com.hitarashi.multibox.data.service.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamState
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import java.io.File

@OptIn(UnstableApi::class)
class TdlibAudioDataSourceTest {

    @Test
    fun `streams progressive chunks and transitions cleanly when local path finalizes`() {
        val payload = ByteArray(2048) { index -> (index % 127).toByte() }
        val partialFile = File.createTempFile("tg_temp", ".part").apply {
            writeBytes(payload.copyOfRange(0, 1024))
            deleteOnExit()
        }
        val finalFile = File.createTempFile("tg_final", ".m4a").apply {
            writeBytes(payload)
            deleteOnExit()
        }

        val gateway = mockk<TelegramMediaCatalogGateway>()
        coEvery { gateway.resolvePlayableFileId(77, -1001L, 10L) } returns Result.success(77)
        coEvery { gateway.awaitFileBytes(77, 0L) } returns Result.success(
            TelegramFileStreamState(
                fileId = 77,
                totalSize = payload.size.toLong(),
                localPath = partialFile.absolutePath,
                downloadOffset = 0L,
                downloadedPrefixSize = 1024L,
                isDownloadingCompleted = false
            )
        )
        coEvery { gateway.awaitFileBytes(77, 1024L) } returns Result.success(
            TelegramFileStreamState(
                fileId = 77,
                totalSize = payload.size.toLong(),
                localPath = finalFile.absolutePath,
                downloadOffset = 0L,
                downloadedPrefixSize = payload.size.toLong(),
                isDownloadingCompleted = true
            )
        )

        val uri = mockk<Uri> {
            every { scheme } returns "tg"
            every { pathSegments } returns listOf("-1001", "msg", "10")
            every { getQueryParameter("file") } returns "77"
        }
        val dataSource = TdlibAudioDataSource(gateway)
        val openedLength = dataSource.open(DataSpec.Builder().setUri(uri).build())
        assertThat(openedLength).isEqualTo(payload.size.toLong())

        val out = ByteArray(payload.size)
        var totalRead = 0
        while (totalRead < payload.size) {
            val count = dataSource.read(out, totalRead, payload.size - totalRead)
            assertThat(count).isGreaterThan(0)
            totalRead += count
        }

        assertThat(dataSource.read(ByteArray(16), 0, 16)).isEqualTo(C.RESULT_END_OF_INPUT)
        assertThat(out).isEqualTo(payload)
        dataSource.close()
    }
}
