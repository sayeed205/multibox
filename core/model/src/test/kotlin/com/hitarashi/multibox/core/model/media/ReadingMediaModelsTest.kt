package com.hitarashi.multibox.core.model.media

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReadingMediaModelsTest {

    @Test
    fun `ReadingMediaType parses aliases and infers defaults`() {
        assertThat(ReadingMediaType.fromWire("ln")).isEqualTo(ReadingMediaType.LIGHT_NOVEL)
        assertThat(ReadingMediaType.fromWire("one-shot")).isEqualTo(ReadingMediaType.ONESHOT)
        assertThat(ReadingMediaType.fromWire("manga")?.defaultDirection).isEqualTo(ReadingDirection.RTL)
        assertThat(ReadingMediaType.fromWire("manhwa")?.defaultDirection).isEqualTo(ReadingDirection.WEBTOON)
        assertThat(ReadingMediaType.fromWire("comic")?.defaultDirection).isEqualTo(ReadingDirection.LTR)
        assertThat(ReadingMediaType.fromWire("light_novel")?.isNovel).isTrue()
    }

    @Test
    fun `canonicalReadingKey and lookupTokens prioritize IDs consistently`() {
        val ids = MediaExternalIds(
            anilist = "30657",
            mal = "657",
            mu = "1531",
            md = "AAA-BBB"
        )
        assertThat(ids.canonicalReadingKey(ReadingMediaType.MANGA)).isEqualTo("reading:anilist:30657")
        assertThat(ids.readingLookupTokens()).containsAtLeast(
            "reading:anilist:30657",
            "reading:mal:657",
            "reading:md:aaa-bbb",
            "reading:mu:1531"
        )
        assertThat(ids.hasAnyId).isTrue()
    }

    @Test
    fun `ReadingCaptionParser parses single decimal bundled volume and colored captions`() {
        val single = ReadingCaptionParser.parse(
            """{"type":"manga","ids":{"anilist":30436,"mal":436,"mu":1531},"ch":1.5,"color":"bnw","lang":"en","dir":"rtl","pages":36,"group":"Official"}"""
        )!!
        assertThat(single.type).isEqualTo(ReadingMediaType.MANGA)
        assertThat(single.ids.anilist).isEqualTo("30436")
        assertThat(single.ids.mal).isEqualTo("436")
        assertThat(single.ids.mu).isEqualTo("1531")
        assertThat(single.chapter).isEqualTo(1.5f)
        assertThat(single.colorMode).isEqualTo(ReadingColorMode.BNW)
        assertThat(single.direction).isEqualTo(ReadingDirection.RTL)
        assertThat(single.pages).isEqualTo(36)

        val bundled = ReadingCaptionParser.parse(
            """{"type":"comic","ids":{"cv":42649},"vol":1,"chs":[1,12],"edition":"Omnibus","color":"colored","dir":"ltr"}"""
        )!!
        assertThat(bundled.isBundledVolume).isTrue()
        assertThat(bundled.chapterRangeStart).isEqualTo(1f)
        assertThat(bundled.chapterRangeEnd).isEqualTo(12f)
        assertThat(bundled.effectiveTrackerChapter).isEqualTo(12f)
        assertThat(bundled.colorMode).isEqualTo(ReadingColorMode.COLORED)
        assertThat(bundled.edition).isEqualTo("Omnibus")
    }
}
