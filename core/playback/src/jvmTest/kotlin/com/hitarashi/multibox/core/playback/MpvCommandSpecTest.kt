package com.hitarashi.multibox.core.playback

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class MpvCommandSpecTest {

    @Test
    fun telegramStreamLocatorRoundTrips() {
        val uri = TelegramStreamLocator.buildUri(chatId = -100123456789L, messageId = 42L, fileId = 77)
        assertThat(uri).isEqualTo("tg://chat/-100123456789/msg/42?file=77")

        val parsed = TelegramStreamLocator.parse(uri)
        assertThat(parsed).isEqualTo(
            TelegramStreamRef(chatId = -100123456789L, messageId = 42L, fileId = 77)
        )
        assertThat(TelegramStreamLocator.parse("https://example.com/file.mp4")).isNull()
    }

    @Test
    fun buildsAudioAndVideoLaunchArgs() {
        val audioArgs = MpvCommandSpec.buildAudioLaunchArgs("/tmp/audio.sock")
        assertThat(audioArgs).contains("--vid=no")
        assertThat(audioArgs).contains("--vo=null")
        assertThat(audioArgs).contains("--input-ipc-server=/tmp/audio.sock")

        val videoArgs = MpvCommandSpec.buildVideoLaunchArgs("/tmp/video.sock", windowId = 999L)
        assertThat(videoArgs).contains("--wid=999")
        assertThat(videoArgs).contains("--input-ipc-server=/tmp/video.sock")
    }

    @Test
    fun encodesAndParsesMpvIpcMessages() {
        val cmd = MpvCommandSpec.audioAddCommand(
            requestId = 12,
            urlOrPath = "http://127.0.0.1:8080/tg/1/2?file=3",
            flags = "select",
            title = "Japanese 5.1",
            lang = "jpn"
        )
        assertThat(cmd).contains("\"request_id\":12")
        assertThat(cmd).contains("\"audio-add\"")

        val propEvent = MpvCommandSpec.parseMessage(
            """{"event":"property-change","id":1,"name":"time-pos","data":45.25}"""
        )
        assertThat(propEvent).isEqualTo(
            MpvCommandSpec.MpvMessage.PropertyChange(
                name = "time-pos",
                doubleValue = 45.25,
                booleanValue = null,
                stringValue = "45.25"
            )
        )

        val eofEvent = MpvCommandSpec.parseMessage(
            """{"event":"end-file","reason":"eof"}"""
        )
        assertThat(eofEvent).isEqualTo(MpvCommandSpec.MpvMessage.Event(name = "end-file", reason = "eof"))
    }
}
