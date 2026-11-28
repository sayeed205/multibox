package com.hitarashi.multibox.core.model.media

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VideoMediaModelsTest {

    @Test
    fun `parses split video, audio, subtitle, and font captions accurately`() {
        val videoCap = """{"type":"anime","ids":{"tmdb":1429,"imdb":"tt2560140","anilist":16498,"mal":16498},"s":1,"e":1,"kind":"video","lang":"ja"}"""
        val audioCap = """{"type":"anime","ids":{"anilist":16498},"s":1,"e":1,"kind":"audio","lang":"en"}"""
        val subCap = """{"type":"show","ids":{"tmdb":1399},"s":2,"e":9,"kind":"sub","lang":"en"}"""
        val fontCap = """{"type":"anime","ids":{"anilist":16498},"kind":"font","title":"Roboto-Bold.ttf"}"""
        val movieCap = """{"type":"movie","ids":{"tmdb":27205,"imdb":"tt1375666"},"kind":"video","lang":"en"}"""

        val v = MediaStreamCaptionParser.parse(videoCap)!!
        assertThat(v.type).isEqualTo(VideoMediaType.ANIME)
        assertThat(v.kind).isEqualTo(MediaStreamKind.VIDEO)
        assertThat(v.ids.canonicalTitleKey(v.type)).isEqualTo("anilist:16498")
        assertThat(v.ids.lookupTokens(v.type)).containsExactly(
            "tmdb:tv:1429", "imdb:tt2560140", "anilist:16498", "mal:16498"
        )
        assertThat(v.effectiveSeason).isEqualTo(1)
        assertThat(v.effectiveEpisode).isEqualTo(1)
        assertThat(v.episodeKey("anilist:16498")).isEqualTo("anilist:16498|s1e1")

        val a = MediaStreamCaptionParser.parse(audioCap)!!
        assertThat(a.kind).isEqualTo(MediaStreamKind.AUDIO)
        assertThat(a.lang).isEqualTo("en")

        val s = MediaStreamCaptionParser.parse(subCap)!!
        assertThat(s.type).isEqualTo(VideoMediaType.SHOW)
        assertThat(s.kind).isEqualTo(MediaStreamKind.SUBTITLE)
        assertThat(s.effectiveSeason).isEqualTo(2)
        assertThat(s.effectiveEpisode).isEqualTo(9)

        val f = MediaStreamCaptionParser.parse(fontCap)!!
        assertThat(f.kind).isEqualTo(MediaStreamKind.FONT)
        assertThat(f.title).isEqualTo("Roboto-Bold.ttf")

        val m = MediaStreamCaptionParser.parse(movieCap)!!
        assertThat(m.type).isEqualTo(VideoMediaType.MOVIE)
        assertThat(m.ids.canonicalTitleKey(m.type)).isEqualTo("tmdb:movie:27205")
        assertThat(m.episodeKey("tmdb:movie:27205")).isEqualTo("tmdb:movie:27205|movie")
    }

    @Test
    fun `rejects malformed captions or episodic posts without season or episode`() {
        assertThat(MediaStreamCaptionParser.parse("just a plain filename")).isNull()
        assertThat(MediaStreamCaptionParser.parse("""{"type":"movie","kind":"video"}""")).isNull()
        assertThat(MediaStreamCaptionParser.parse("""{"type":"anime","ids":{"anilist":16498},"kind":"video"}""")).isNull()
    }
}
