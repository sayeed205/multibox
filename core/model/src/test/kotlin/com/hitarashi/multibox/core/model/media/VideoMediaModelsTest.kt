package com.hitarashi.multibox.core.model.media

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VideoMediaModelsTest {

    @Test
    fun `parses split video, audio, and mks subtitle captions accurately`() {
        val videoCap = """{"type":"anime","ids":{"tmdb":1429,"imdb":"tt2560140","anilist":16498,"mal":16498},"s":1,"e":1,"kind":"video","lang":"ja"}"""
        val audioCap = """{"type":"anime","ids":{"anilist":16498},"s":1,"e":1,"kind":"audio","lang":"en"}"""
        val subCap = """{"type":"show","ids":{"tmdb":1399},"s":2,"e":9,"kind":"sub","lang":"eng","codec":"mks","title":"Chyuu Fansubs"}"""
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
        assertThat(s.lang).isEqualTo("eng")
        assertThat(s.title).isEqualTo("Chyuu Fansubs")
        assertThat(s.effectiveSeason).isEqualTo(2)
        assertThat(s.effectiveEpisode).isEqualTo(9)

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
        assertThat(
            MediaStreamCaptionParser.parse(
                """{"type":"show","ids":{"tmdb":1396},"s":1,"extra":{"cat":"featurette","name":"Test","id":"abcd1234"},"kind":"video","res":"360p","codec":"mjpeg"}"""
            )
        ).isNull()
    }

    @Test
    fun `parses rich video, audio channel layout, and mks subtitle metadata`() {
        val videoCap = """{"type":"anime","ids":{"anilist":16498,"mal":16498,"tmdb":1429,"imdb":"tt2560140","tvdb":267440},"s":1,"e":1,"kind":"video","res":"1080p","codec":"hevc","bit":10,"hdr":"HDR10","group":"Judas"}"""
        val audioCap = """{"type":"movie","ids":{"tmdb":27205,"imdb":"tt1375666"},"kind":"audio","lang":"eng","codec":"truehd","ch":"7.1","group":"MTBB","title":"Director Commentary"}"""
        val subCap = """{"type":"show","ids":{"tmdb":1399,"imdb":"tt0944947","tvdb":121361},"s":1,"e":1,"kind":"sub","lang":"eng","langs":["eng","bn"],"group":"Judas","subs":["ENG: Signs-Songs","BN: Full"]}"""

        val v = MediaStreamCaptionParser.parse(videoCap)!!
        assertThat(v.res).isEqualTo("1080p")
        assertThat(v.codec).isEqualTo("hevc")
        assertThat(v.bitDepth).isEqualTo(10)
        assertThat(v.hdr).isEqualTo("HDR10")
        assertThat(v.group).isEqualTo("Judas")

        val a = MediaStreamCaptionParser.parse(audioCap)!!
        assertThat(a.type).isEqualTo(VideoMediaType.MOVIE)
        assertThat(a.codec).isEqualTo("truehd")
        assertThat(a.channels).isEqualTo("7.1")
        assertThat(a.group).isEqualTo("MTBB")
        assertThat(a.title).isEqualTo("Director Commentary")

        val s = MediaStreamCaptionParser.parse(subCap)!!
        assertThat(s.type).isEqualTo(VideoMediaType.SHOW)
        assertThat(s.langs).containsExactly("eng", "bn").inOrder()
        assertThat(s.subs).containsExactly("ENG: Signs-Songs", "BN: Full").inOrder()
        assertThat(s.group).isEqualTo("Judas")
    }

    @Test
    fun `parses segment timestamps only on video captions and roundtrips json`() {
        val videoCap = """{"type":"anime","ids":{"anilist":16498,"mal":25777},"s":2,"e":1,"kind":"video","res":"1080p","codec":"hevc","seg":{"recap":[18.2,108.2],"op":[167.7,257.7],"ed":[1430,1461]}}"""
        val movieCap = """{"type":"movie","ids":{"imdb":"tt0816692"},"kind":"video","res":"1080p","seg":{"credits":[9839.8,10144.2],"post":[10150,10200],"bogus":[50,10]}}"""
        val audioCap = """{"type":"anime","ids":{"anilist":16498},"s":2,"e":1,"kind":"audio","lang":"jpn","seg":{"op":[10,90]}}"""

        val v = MediaStreamCaptionParser.parse(videoCap)!!
        assertThat(v.segments.map { it.type }).containsExactly(
            MediaSegmentKind.RECAP,
            MediaSegmentKind.OP,
            MediaSegmentKind.ED
        ).inOrder()
        assertThat(v.segments[1].startMs).isEqualTo(167_700L)
        assertThat(v.segments[1].endMs).isEqualTo(257_700L)

        val encoded = MediaSegment.encodeList(v.segments)
        assertThat(MediaSegment.decodeList(encoded)).isEqualTo(v.segments)

        val m = MediaStreamCaptionParser.parse(movieCap)!!
        assertThat(m.segments.map { it.type }).containsExactly(
            MediaSegmentKind.CREDITS,
            MediaSegmentKind.POST
        ).inOrder()
        assertThat(MediaSegmentKind.CREDITS.isSkippable).isTrue()
        assertThat(MediaSegmentKind.POST.isSkippable).isFalse()

        val a = MediaStreamCaptionParser.parse(audioCap)!!
        assertThat(a.segments).isEmpty()
    }

    @Test
    fun `parses season-scoped and movie extras without episode numbers`() {
        val showExtraVideo =
            """{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747"},"s":1,"extra":{"cat":"deleted_scene","name":"Mr White's Plan","id":"5d659277"},"kind":"video","res":"1080p","codec":"hevc"}"""
        val showExtraAudio =
            """{"type":"show","ids":{"tmdb":1396,"imdb":"tt0903747"},"s":1,"extra":{"cat":"deleted_scene","name":"Mr White's Plan","id":"5d659277"},"kind":"audio","lang":"eng","codec":"aac","ch":"5.1"}"""
        val movieExtra =
            """{"type":"movie","ids":{"imdb":"tt1375666"},"extra":{"cat":"behind_the_scenes","name":"Zero Gravity Hallway","id":"abcd1234"},"kind":"video","res":"1080p"}"""

        val v = MediaStreamCaptionParser.parse(showExtraVideo)!!
        assertThat(v.isExtra).isTrue()
        assertThat(v.extra?.category).isEqualTo(MediaExtraCategory.DELETED_SCENE)
        assertThat(v.extra?.name).isEqualTo("Mr White's Plan")
        assertThat(v.extra?.id).isEqualTo("5d659277")
        assertThat(v.effectiveSeason).isEqualTo(1)
        assertThat(v.effectiveEpisode).isEqualTo(0)
        assertThat(v.episodeKey("tmdb:tv:1396")).isEqualTo("tmdb:tv:1396|s1|extra|5d659277")

        val a = MediaStreamCaptionParser.parse(showExtraAudio)!!
        assertThat(a.episodeKey("tmdb:tv:1396")).isEqualTo(v.episodeKey("tmdb:tv:1396"))

        val m = MediaStreamCaptionParser.parse(movieExtra)!!
        assertThat(m.type).isEqualTo(VideoMediaType.MOVIE)
        assertThat(m.isExtra).isTrue()
        assertThat(m.extra?.category).isEqualTo(MediaExtraCategory.BEHIND_THE_SCENES)
        assertThat(m.effectiveSeason).isEqualTo(0)
        assertThat(m.episodeKey("imdb:tt1375666")).isEqualTo("imdb:tt1375666|s0|extra|abcd1234")
    }

    @Test
    fun `parses movie cuts safely and ignores surrounding curly braces in caption prose`() {
        val mainCut = MediaStreamCaptionParser.parse(
            """Release {4K HDR}\n{"type":"movie","ids":{"tmdb":603,"imdb":"tt0133093"},"kind":"video","res":"2160p"}\n[Mirror {1}]"""
        )!!
        val extendedVideo = MediaStreamCaptionParser.parse(
            """{"type":"movie","ids":{"tmdb":603},"cut":"Extended Cut","kind":"video","res":"1080p"}"""
        )!!
        val extendedAudio = MediaStreamCaptionParser.parse(
            """{"type":"movie","ids":{"imdb":"tt0133093"},"edition":"Extended Cut","kind":"audio","lang":"eng"}"""
        )!!

        assertThat(mainCut.edition).isNull()
        assertThat(mainCut.episodeKey("tmdb:movie:603")).isEqualTo("tmdb:movie:603|movie")
        assertThat(extendedVideo.edition).isEqualTo("Extended Cut")
        assertThat(extendedVideo.episodeKey("tmdb:movie:603")).isEqualTo("tmdb:movie:603|movie|cut|extended_cut")
        assertThat(extendedAudio.episodeKey("tmdb:movie:603")).isEqualTo(extendedVideo.episodeKey("tmdb:movie:603"))
    }
}
