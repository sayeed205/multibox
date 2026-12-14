package com.hitarashi.multibox.core.playback

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamState
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import org.junit.jupiter.api.Test

class TdlibLoopbackStreamServerTest {

    @Test
    fun servesHttpRangeRequestsFromTelegramGateway() {
        val tempFile = Files.createTempFile("multibox-loopback-", ".bin").toFile()
        try {
            val bytes = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ".encodeToByteArray()
            tempFile.writeBytes(bytes)

            val gateway = object : TelegramFileStreamGateway {
                override suspend fun resolvePlayableFileId(
                    fileId: Int,
                    chatId: Long?,
                    messageId: Long?
                ): Result<Int> = Result.success(9001)

                override suspend fun awaitFileBytes(
                    fileId: Int,
                    position: Long,
                    timeoutMs: Long
                ): Result<TelegramFileStreamState> = Result.success(
                    TelegramFileStreamState(
                        fileId = fileId,
                        totalSize = bytes.size.toLong(),
                        localPath = tempFile.absolutePath,
                        downloadOffset = 0L,
                        downloadedPrefixSize = bytes.size.toLong(),
                        isDownloadingCompleted = true
                    )
                )
            }

            val server = TdlibLoopbackStreamServer(gateway)
            try {
                val url = server.resolvePlayableTarget("tg://chat/-10055/msg/77?file=12")
                assertThat(url).startsWith("http://127.0.0.1:")
                assertThat(url).contains("&token=")

                val conn = URI(url).toURL().openConnection() as HttpURLConnection
                conn.requestMethod = "GET"
                conn.setRequestProperty("Range", "bytes=10-15")
                assertThat(conn.responseCode).isEqualTo(206)
                assertThat(conn.getHeaderField("Content-Range")).isEqualTo("bytes 10-15/${bytes.size}")
                val body = conn.inputStream.readBytes().decodeToString()
                assertThat(body).isEqualTo("ABCDEF")
                conn.disconnect()

                val unauthenticatedUrl = url.substringBefore("&token=")
                val unauthConn = URI(unauthenticatedUrl).toURL().openConnection() as HttpURLConnection
                unauthConn.requestMethod = "GET"
                assertThat(unauthConn.responseCode).isEqualTo(403)
                unauthConn.disconnect()

                val wrongTokenConn = URI("$unauthenticatedUrl&token=invalid")
                    .toURL()
                    .openConnection() as HttpURLConnection
                wrongTokenConn.requestMethod = "GET"
                assertThat(wrongTokenConn.responseCode).isEqualTo(403)
                wrongTokenConn.disconnect()
            } finally {
                server.close()
            }
        } finally {
            File(tempFile.absolutePath).delete()
        }
    }
}
