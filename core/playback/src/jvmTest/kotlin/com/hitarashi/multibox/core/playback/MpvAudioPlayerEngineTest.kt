package com.hitarashi.multibox.core.playback

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.data.model.Song
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MpvAudioPlayerEngineTest {

    private class FakeTransport : MpvTransport {
        private var reqId = 1
        val sentCommands = mutableListOf<String>()
        private val _messages = MutableSharedFlow<MpvCommandSpec.MpvMessage>(extraBufferCapacity = 64)
        override val messages: SharedFlow<MpvCommandSpec.MpvMessage> = _messages

        override suspend fun ensureStarted(): Result<Unit> = Result.success(Unit)
        override fun nextRequestId(): Int = reqId++
        override fun sendRaw(commandJsonLine: String): Boolean {
            sentCommands.add(commandJsonLine)
            return true
        }
        override fun release() = Unit

        suspend fun emit(msg: MpvCommandSpec.MpvMessage) {
            _messages.emit(msg)
        }
    }

    private fun testSong(id: String, path: String) = Song(
        id = id,
        title = "Title $id",
        artist = "Artist $id",
        artistId = 1L,
        album = "Album",
        albumId = 1L,
        path = path,
        contentUriString = path,
        albumArtUriString = null,
        duration = 180_000L,
        mimeType = "audio/flac",
        bitrate = 1000,
        sampleRate = 44100
    )

    @Test
    fun queueNavigationAndRepeatTransitionsWorkCleanly() = runTest {
        val tempFile = Files.createTempFile("track-", ".mp3").toFile()
        try {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val transport = FakeTransport()
            val loopback = TdlibLoopbackStreamServer(object : TelegramFileStreamGateway {})
            val engine = MpvAudioPlayerEngine(loopback, transport, dispatcher)

            val songs = listOf(
                testSong("1", tempFile.absolutePath),
                testSong("2", tempFile.absolutePath),
                testSong("3", tempFile.absolutePath)
            )

            engine.playSongs(songs, startIndex = 0, playImmediately = true)
            advanceUntilIdle()

            assertThat(engine.state.value.currentSong?.id).isEqualTo("1")
            assertThat(transport.sentCommands.any { it.contains("\"loadfile\"") }).isTrue()

            engine.next()
            advanceUntilIdle()
            assertThat(engine.state.value.currentSong?.id).isEqualTo("2")

            // Repeat ONE stays on current track at EOF
            engine.setRepeatMode(PlaybackRepeatMode.ONE)
            transport.emit(MpvCommandSpec.MpvMessage.Event("start-file"))
            advanceUntilIdle()
            transport.emit(MpvCommandSpec.MpvMessage.Event("end-file", "eof"))
            advanceUntilIdle()
            assertThat(engine.state.value.currentSong?.id).isEqualTo("2")

            // Move item in queue updates currentQueueIndex cleanly
            engine.moveQueueItem(fromIndex = 1, toIndex = 2)
            assertThat(engine.state.value.currentQueueIndex).isEqualTo(2)
            assertThat(engine.state.value.currentSong?.id).isEqualTo("2")

            engine.release()
            loopback.close()
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun slowSwitchPausesCurrentAudioImmediatelyBeforeResolvingRemoteTrack() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val transport = FakeTransport()
        val loopback = TdlibLoopbackStreamServer(object : TelegramFileStreamGateway {})
        val engine = MpvAudioPlayerEngine(loopback, transport, dispatcher)

        val remoteSong = testSong("remote-1", "tg://chat/-1001/msg/55?file=10")
        engine.playSongs(listOf(remoteSong), startIndex = 0, playImmediately = true)

        // Synchronously before the coroutine dispatches ensureStarted/loadfile,
        // state already reflects the clicked song and playback pauses previous audio.
        assertThat(engine.state.value.currentSong?.id).isEqualTo("remote-1")
        assertThat(engine.state.value.isPlaying).isFalse()
        assertThat(engine.state.value.isBuffering).isTrue()
        assertThat(transport.sentCommands.firstOrNull()).contains("\"pause\"")
        assertThat(transport.sentCommands.firstOrNull()).contains("true")

        engine.release()
        loopback.close()
    }

    @Test
    fun playSongsAppliesInitialStartPositionWhenFileLoads() = runTest {
        val tempFile = Files.createTempFile("track-start-", ".mp3").toFile()
        try {
            val dispatcher = StandardTestDispatcher(testScheduler)
            val transport = FakeTransport()
            val loopback = TdlibLoopbackStreamServer(object : TelegramFileStreamGateway {})
            val engine = MpvAudioPlayerEngine(loopback, transport, dispatcher)

            engine.playSongs(
                songs = listOf(testSong("seek-1", tempFile.absolutePath)),
                startIndex = 0,
                playImmediately = true,
                startPositionMs = 45_000L
            )
            assertThat(engine.currentPositionMs.value).isEqualTo(45_000L)

            advanceUntilIdle()
            transport.emit(MpvCommandSpec.MpvMessage.Event("file-loaded"))
            advanceUntilIdle()

            assertThat(
                transport.sentCommands.any { it.contains("\"seek\"") && it.contains("45.0") }
            ).isTrue()

            engine.release()
            loopback.close()
        } finally {
            tempFile.delete()
        }
    }
}
