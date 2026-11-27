package com.hitarashi.multibox.core.model.applemusic

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppleMusicDomainTest {

    @Test
    fun `parses valid strict and embedded json captions`() {
        val strict = TrackCaptionParser.parse("""{"codec": "alac", "track_id": "1738291045"}""")
        assertThat(strict).isEqualTo(ParsedTrackCaption(trackId = "1738291045", codec = "alac"))

        val embedded = TrackCaptionParser.parse("Uploaded by bot\n{\"codec\": \"EC-3\", \"track_id\": 99887766}")
        assertThat(embedded).isEqualTo(ParsedTrackCaption(trackId = "99887766", codec = "ec-3"))

        assertThat(TrackCaptionParser.parse("no json here")).isNull()
        assertThat(TrackCaptionParser.parse("""{"codec":"aac"}""")).isNull()
    }

    @Test
    fun `selects variant based on dolby device capability`() {
        val aac = sampleVariant("aac")
        val alac = sampleVariant("alac")
        val ec3 = sampleVariant("ec-3")

        assertThat(
            AudioCodecVariantSelector.selectDefault(listOf(aac, alac, ec3), dolbySupported = true)
        ).isEqualTo(ec3)

        assertThat(
            AudioCodecVariantSelector.selectDefault(listOf(aac, alac, ec3), dolbySupported = false)
        ).isEqualTo(alac)

        assertThat(
            AudioCodecVariantSelector.selectDefault(listOf(ec3), dolbySupported = false)
        ).isEqualTo(ec3)
    }

    @Test
    fun `resolves templated artwork url cleanly`() {
        val meta = AppleMusicTrackMetadata(
            trackId = "1234",
            title = "Song",
            artistName = "Artist",
            albumName = "Album",
            artworkUrlTemplate = "https://is1-ssl.mzstatic.com/image/thumb/Music/{w}x{h}bb.{f}"
        )
        assertThat(meta.artworkUrl(800))
            .isEqualTo("https://is1-ssl.mzstatic.com/image/thumb/Music/800x800bb.jpg")
    }

    private fun sampleVariant(codec: String) = AppleMusicAudioVariant(
        appleTrackId = "1234",
        codec = codec,
        telegramChatId = -1001L,
        telegramMessageId = 10L,
        fileId = 1,
        uniqueFileId = "u_$codec",
        fileName = "track.$codec"
    )
}
