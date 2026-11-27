package com.hitarashi.multibox.core.model.applemusic

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AppleMusicDomainTest {

    @Test
    fun `parses valid strict, embedded, camelCase trackId, and normalized codec captions`() {
        val strict = TrackCaptionParser.parse("""{"codec": "alac", "track_id": "1738291045"}""")
        assertThat(strict).isEqualTo(ParsedTrackCaption(trackId = "1738291045", codec = "alac"))

        val embedded = TrackCaptionParser.parse("Uploaded by bot\n{\"codec\": \"EC-3\", \"track_id\": 99887766}")
        assertThat(embedded).isEqualTo(ParsedTrackCaption(trackId = "99887766", codec = "ec-3"))

        val camelCase = TrackCaptionParser.parse("""{"codec": "dolby_atmos", "trackId": "track_1.2-3"}""")
        assertThat(camelCase).isEqualTo(ParsedTrackCaption(trackId = "track_1.2-3", codec = "ec-3"))

        val m4a = TrackCaptionParser.parse("""{"codec": "M4A", "track_id": "111"}""")
        assertThat(m4a).isEqualTo(ParsedTrackCaption(trackId = "111", codec = "aac"))

        val customCodec = TrackCaptionParser.parse("""{"codec": "FLAC", "track_id": "222"}""")
        assertThat(customCodec).isEqualTo(ParsedTrackCaption(trackId = "222", codec = "flac"))
    }

    @Test
    fun `rejects invalid, blank, malformed, or incomplete captions`() {
        assertThat(TrackCaptionParser.parse(null)).isNull()
        assertThat(TrackCaptionParser.parse("   ")).isNull()
        assertThat(TrackCaptionParser.parse("no json here")).isNull()
        assertThat(TrackCaptionParser.parse("} reversed {")).isNull()
        assertThat(TrackCaptionParser.parse("{not valid json}")).isNull()
        assertThat(TrackCaptionParser.parse("""["array"]""")).isNull()
        assertThat(TrackCaptionParser.parse("""{"codec":"aac"}""")).isNull()
        assertThat(TrackCaptionParser.parse("""{"codec":"aac","track_id":"bad id!"}""")).isNull()
        assertThat(TrackCaptionParser.parse("""{"track_id":"123"}""")).isNull()
        assertThat(TrackCaptionParser.parse("""{"codec":"   ","track_id":"123"}""")).isNull()
    }

    @Test
    fun `selects variant and preference scores based on dolby device capability`() {
        val unknown = sampleVariant("flac")
        val aac = sampleVariant("aac")
        val alac = sampleVariant("alac")
        val ec3 = sampleVariant("ec-3")

        assertThat(AudioCodecVariantSelector.selectDefault(emptyList(), dolbySupported = true)).isNull()
        assertThat(
            AudioCodecVariantSelector.selectDefault(listOf(unknown, aac, alac, ec3), dolbySupported = true)
        ).isEqualTo(ec3)

        assertThat(
            AudioCodecVariantSelector.selectDefault(listOf(unknown, aac, alac, ec3), dolbySupported = false)
        ).isEqualTo(alac)

        assertThat(
            AudioCodecVariantSelector.selectDefault(listOf(ec3), dolbySupported = false)
        ).isEqualTo(ec3)

        assertThat(AudioCodecVariantSelector.isDolbyCodec("ec3")).isTrue()
        assertThat(AudioCodecVariantSelector.isDolbyCodec("e_ac_3")).isTrue()
        assertThat(AudioCodecVariantSelector.isDolbyCodec("Atmos")).isTrue()
        assertThat(AudioCodecVariantSelector.isDolbyCodec("alac")).isFalse()

        assertThat(AudioCodecVariantSelector.preferenceScore("ec3")).isEqualTo(3)
        assertThat(AudioCodecVariantSelector.preferenceScore("alac")).isEqualTo(2)
        assertThat(AudioCodecVariantSelector.preferenceScore("aac")).isEqualTo(1)
        assertThat(AudioCodecVariantSelector.preferenceScore("ogg")).isEqualTo(0)

        assertThat(ec3.codecBadge).isEqualTo("Atmos")
        assertThat(alac.codecBadge).isEqualTo("ALAC")
        assertThat(aac.codecBadge).isEqualTo("AAC")
        assertThat(unknown.codecBadge).isEqualTo("FLAC")
    }

    @Test
    fun `resolves and clamps templated artwork url cleanly`() {
        val meta = AppleMusicTrackMetadata(
            trackId = "1234",
            title = "Song",
            artistName = "Artist",
            albumName = "Album",
            artworkUrlTemplate = "https://is1-ssl.mzstatic.com/image/thumb/Music/{W}x{H}bb.{F}"
        )
        assertThat(meta.artworkUrl())
            .isEqualTo("https://is1-ssl.mzstatic.com/image/thumb/Music/1200x1200bb.jpg")
        assertThat(meta.artworkUrl(16))
            .isEqualTo("https://is1-ssl.mzstatic.com/image/thumb/Music/64x64bb.jpg")
        assertThat(meta.artworkUrl(9000))
            .isEqualTo("https://is1-ssl.mzstatic.com/image/thumb/Music/3000x3000bb.jpg")

        assertThat(meta.copy(artworkUrlTemplate = null).artworkUrl()).isNull()
        assertThat(meta.copy(artworkUrlTemplate = "   ").artworkUrl()).isNull()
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
