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

    @Test
    fun `parses supported Apple Music and Classical URLs across schemes and rejects music videos`() {
        val songAlbumQuery = AppleMusicLinkParser.parse("https://music.apple.com/in/album/random-access-memories/617154241?i=617154366")
        assertThat(songAlbumQuery).isInstanceOf(AppleMusicLinkTarget.Song::class.java)
        with(songAlbumQuery as AppleMusicLinkTarget.Song) {
            assertThat(trackId).isEqualTo("617154366")
            assertThat(albumId).isEqualTo("617154241")
            assertThat(storefront).isEqualTo("in")
        }

        val songDirect = AppleMusicLinkParser.parse("https://geo.music.apple.com/us/song/get-lucky/617154366")
        assertThat(songDirect).isEqualTo(
            AppleMusicLinkTarget.Song(
                trackId = "617154366",
                albumId = null,
                storefront = "us",
                isClassical = false,
                rawUrl = "https://geo.music.apple.com/us/song/get-lucky/617154366"
            )
        )

        val albumTarget = AppleMusicLinkParser.parse("music://music.apple.com/gb/album/abbey-road/1441164426")
        assertThat(albumTarget).isInstanceOf(AppleMusicLinkTarget.Album::class.java)
        assertThat((albumTarget as AppleMusicLinkTarget.Album).albumId).isEqualTo("1441164426")
        assertThat(albumTarget.storefront).isEqualTo("gb")

        val composer = AppleMusicLinkParser.parse("https://classical.music.apple.com/us/composer/ludwig-van-beethoven/2789217")
        assertThat(composer).isInstanceOf(AppleMusicLinkTarget.Artist::class.java)
        with(composer as AppleMusicLinkTarget.Artist) {
            assertThat(artistId).isEqualTo("2789217")
            assertThat(isClassical).isTrue()
        }

        val playlist = AppleMusicLinkParser.parse("https://music.apple.com/us/playlist/todays-hits/pl.f4d106fed2bd41148aaacabb233eb5eb")
        assertThat(playlist).isInstanceOf(AppleMusicLinkTarget.Playlist::class.java)
        assertThat((playlist as AppleMusicLinkTarget.Playlist).playlistId).isEqualTo("pl.f4d106fed2bd41148aaacabb233eb5eb")

        val multi = AppleMusicLinkParser.parse("https://music.apple.com/us/multi/essentials/976439526")
        assertThat(multi).isInstanceOf(AppleMusicLinkTarget.Curator::class.java)
        assertThat((multi as AppleMusicLinkTarget.Curator).curatorId).isEqualTo("976439526")

        val station = AppleMusicLinkParser.parse("https://music.apple.com/us/station/apple-music-1/ra.978194965")
        assertThat(station).isInstanceOf(AppleMusicLinkTarget.Station::class.java)
        assertThat((station as AppleMusicLinkTarget.Station).stationId).isEqualTo("ra.978194965")

        val genreCharts = AppleMusicLinkParser.parse("https://music.apple.com/us/genre/classical/5")
        assertThat(genreCharts).isInstanceOf(AppleMusicLinkTarget.Charts::class.java)
        assertThat((genreCharts as AppleMusicLinkTarget.Charts).genreId).isEqualTo("5")

        val classicalHome = AppleMusicLinkParser.parse("https://classical.music.apple.com/us")
        assertThat(classicalHome).isInstanceOf(AppleMusicLinkTarget.Charts::class.java)
        with(classicalHome as AppleMusicLinkTarget.Charts) {
            assertThat(isClassical).isTrue()
            assertThat(genreId).isEqualTo("5")
        }

        val search = AppleMusicLinkParser.parse("https://music.apple.com/us/search?term=ar%20rahman")
        assertThat(search).isInstanceOf(AppleMusicLinkTarget.Search::class.java)
        assertThat((search as AppleMusicLinkTarget.Search).query).isEqualTo("ar rahman")

        val musicVideo = AppleMusicLinkParser.parse("https://music.apple.com/us/music-video/thriller/123456")
        assertThat(musicVideo).isInstanceOf(AppleMusicLinkTarget.Unsupported::class.java)

        val userProfile = AppleMusicLinkParser.parse("https://music.apple.com/profile/johndoe")
        assertThat(userProfile).isInstanceOf(AppleMusicLinkTarget.Unsupported::class.java)

        assertThat(AppleMusicLinkParser.parse("https://open.spotify.com/track/123")).isNull()
        assertThat(AppleMusicLinkParser.parse("just a search query")).isNull()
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
