package com.hitarashi.multibox.core.model.applemusic

import com.hitarashi.multibox.utils.GenreParser
import com.hitarashi.multibox.utils.normalizeMetadataText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class CoreModelCommonTest {

    @Test
    fun linkParserWorksInCommonMain() {
        val song = AppleMusicLinkParser.parse("https://music.apple.com/in/album/random-access-memories/617154241?i=617154366")
        assertIs<AppleMusicLinkTarget.Song>(song)
        assertEquals("617154366", song.trackId)
        assertEquals("617154241", song.albumId)
        assertEquals("in", song.storefront)

        val search = AppleMusicLinkParser.parse("https://music.apple.com/us/search?term=ar%20rahman")
        assertIs<AppleMusicLinkTarget.Search>(search)
        assertEquals("ar rahman", search.query)

        assertIs<AppleMusicLinkTarget.Unsupported>(
            AppleMusicLinkParser.parse("https://music.apple.com/us/music-video/thriller/123456")
        )
        assertNull(AppleMusicLinkParser.parse("not a url"))
    }

    @Test
    fun genreParserAndMetadataTextWorkInCommonMain() {
        assertEquals(listOf("Alternative", "Indie Rock"), GenreParser.split("Alternative; Indie Rock"))
        assertEquals("indie_rock", GenreParser.key("  Indie   Rock  "))
        assertEquals("Caf\u00e9", "  Café  ".normalizeMetadataText())
    }
}
