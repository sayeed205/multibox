package com.hitarashi.multibox.data.applemusic

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import org.junit.Test

class AppleMusicScraperTest {

    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    @Test
    fun `extracts asset path and developer JWT from browse html and js bundle`() {
        val html = """
            <html><head><script type="module" src="/assets/index~abc123_def.js"></script></head></html>
        """.trimIndent()
        assertThat(AppleMusicScraperService.findAssetPath(html))
            .isEqualTo("/assets/index~abc123_def.js")

        val fakeJwt = "eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJBcHBsZSJ9.sig123"
        val jsBundle = """var a="ignored",t="$fakeJwt",b=1;const cfg={developerToken:t,locale:"en-US"};"""
        assertThat(AppleMusicScraperService.extractTokenFromBundle(jsBundle)).isEqualTo(fakeJwt)
    }

    @Test
    fun `parses amp-api song batch response with relationships and artwork template`() {
        val payload = """
            {
              "data": [
                {
                  "id": "1738291045",
                  "type": "songs",
                  "attributes": {
                    "name": "Starboy",
                    "artistName": "The Weeknd",
                    "albumName": "Starboy",
                    "composerName": "Abel Tesfaye",
                    "genreNames": ["R&B/Soul", "Music"],
                    "releaseDate": "2016-11-25",
                    "trackNumber": 1,
                    "discNumber": 1,
                    "durationInMillis": 230453,
                    "isrc": "USUG11600976",
                    "hasLyrics": true,
                    "isAppleDigitalMaster": true,
                    "contentRating": "explicit",
                    "audioTraits": ["lossless", "atmos", "spatial"],
                    "artwork": {
                      "url": "https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/art/{w}x{h}bb.jpg",
                      "bgColor": "0e1215",
                      "textColor1": "ffffff"
                    }
                  },
                  "relationships": {
                    "albums": { "data": [{ "id": "1440871397", "type": "albums" }] },
                    "artists": { "data": [{ "id": "479756766", "type": "artists" }] }
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = AppleMusicScraperService.parseCatalogSongsPayload(payload, "in", 999L, json)
        assertThat(parsed).hasSize(1)
        val song = parsed.first()
        assertThat(song.trackId).isEqualTo("1738291045")
        assertThat(song.title).isEqualTo("Starboy")
        assertThat(song.artistName).isEqualTo("The Weeknd")
        assertThat(song.albumCatalogId).isEqualTo("1440871397")
        assertThat(song.artistCatalogIds).containsExactly("479756766")
        assertThat(song.audioTraits).containsExactly("lossless", "atmos", "spatial")
        assertThat(song.isAppleDigitalMaster).isTrue()
        assertThat(song.storefront).isEqualTo("in")
        assertThat(song.artworkUrl(1000))
            .isEqualTo("https://is1-ssl.mzstatic.com/image/thumb/Music115/v4/art/1000x1000bb.jpg")
    }
}
