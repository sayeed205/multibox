package com.hitarashi.multibox.data.database

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExpectedEpisode
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.MediaSeasonMetadata
import org.junit.jupiter.api.Test

class MediaCatalogMappersTest {

    @Test
    fun `MediaCatalogMappers round-trip ratings artwork seasons genres chapter titles and CSV`() {
        val ratings = listOf(MediaProviderRating("AniList", "8.9", 8.9f))
        val artworks = listOf(MediaArtworkOption(MediaArtworkKind.POSTER, "TMDB", "https://img/poster.jpg"))
        val seasons = listOf(
            MediaSeasonMetadata(
                seasonNumber = 1,
                name = "Season 1",
                episodes = listOf(MediaExpectedEpisode(1, 1, "Pilot"))
            )
        )
        val genres = listOf("Action", "Mystery")
        val chapterTitles = mapOf("1" to "Romance Dawn", "2" to "They Call Him Straw Hat")
        val csv = MediaCatalogMappers.encodeDelimitedCsv(listOf("Oda", "  Oda ", "Inoue"))

        assertThat(MediaCatalogMappers.decodeProviderRatings(MediaCatalogMappers.encodeProviderRatings(ratings)))
            .isEqualTo(ratings)
        assertThat(MediaCatalogMappers.decodeArtworkOptions(MediaCatalogMappers.encodeArtworkOptions(artworks)))
            .isEqualTo(artworks)
        assertThat(MediaCatalogMappers.decodeSeasons(MediaCatalogMappers.encodeSeasons(seasons)))
            .isEqualTo(seasons)
        assertThat(MediaCatalogMappers.decodeGenres(MediaCatalogMappers.encodeGenres(genres)))
            .isEqualTo(genres)
        assertThat(MediaCatalogMappers.decodeChapterTitles(MediaCatalogMappers.encodeChapterTitles(chapterTitles)))
            .isEqualTo(chapterTitles)
        assertThat(MediaCatalogMappers.decodeDelimitedCsv(csv))
            .containsExactly("Oda", "Inoue").inOrder()
    }

    @Test
    fun `MediaCatalogMappers tolerate corrupt or blank JSON inputs`() {
        assertThat(MediaCatalogMappers.decodeProviderRatings("{corrupt")).isEmpty()
        assertThat(MediaCatalogMappers.decodeArtworkOptions("")).isEmpty()
        assertThat(MediaCatalogMappers.decodeSeasons("not-json")).isEmpty()
        assertThat(MediaCatalogMappers.decodeGenres("[")).isEmpty()
        assertThat(MediaCatalogMappers.decodeChapterTitles("oops")).isEmpty()
        assertThat(MediaCatalogMappers.decodeDelimitedCsv(" |  | ")).isEmpty()
    }

    @Test
    fun `MediaTitleEntity toExternalIds and toTokenEntities include kitsu shikimori and bangumi`() {
        val entity = MediaTitleEntity(
            titleKey = "anilist:16498",
            mediaType = "anime",
            title = "Attack on Titan",
            tmdbId = "1429",
            imdbId = "tt2560140",
            anilistId = "16498",
            malId = "16498",
            tvdbId = "267440",
            kitsuId = "7442",
            shikimoriId = "16498",
            bangumiId = "55770"
        )

        assertThat(entity.toExternalIds()).isEqualTo(
            MediaExternalIds(
                tmdb = "1429",
                imdb = "tt2560140",
                anilist = "16498",
                mal = "16498",
                tvdb = "267440",
                kitsu = "7442",
                shikimori = "16498",
                bangumi = "55770"
            )
        )
        assertThat(entity.toTokenEntities().map { it.token }).containsAtLeast(
            "kitsu:7442",
            "shikimori:16498",
            "bangumi:55770",
            "anilist:16498"
        )
    }
}
