package com.hitarashi.multibox.data.video

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import io.mockk.mockk
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Test

class MediaMetadataResolverTest {

    private val resolver = MediaMetadataResolver(
        okHttpClient = OkHttpClient(),
        userPreferencesRepository = mockk<UserPreferencesRepository>(relaxed = true),
        json = Json { ignoreUnknownKeys = true; isLenient = true }
    )

    @Test
    fun `parseAniListResponse extracts title artwork score genres and episodes`() {
        val body = """
            {
              "data": {
                "Media": {
                  "id": 16498,
                  "idMal": 16498,
                  "title": { "romaji": "Shingeki no Kyojin", "english": "Attack on Titan", "native": "進撃の巨人" },
                  "description": "Hundreds of years ago, <i>Titans</i> pushed humanity behind walls.",
                  "seasonYear": 2013,
                  "episodes": 25,
                  "status": "FINISHED",
                  "averageScore": 85,
                  "genres": ["Action", "Drama"],
                  "bannerImage": "https://cdn.anilist.co/banner.jpg",
                  "coverImage": { "extraLarge": "https://cdn.anilist.co/poster.jpg" },
                  "streamingEpisodes": [
                    { "title": "Episode 1 - To You, in 2000 Years", "thumbnail": "https://cdn.anilist.co/ep1.jpg" }
                  ]
                }
              }
            }
        """.trimIndent()

        val meta = resolver.parseAniListResponse(body, MediaExternalIds(tmdb = "1429", anilist = "16498"))!!
        assertThat(meta.title).isEqualTo("Attack on Titan")
        assertThat(meta.originalTitle).isEqualTo("進撃の巨人")
        assertThat(meta.overview).doesNotContain("<i>")
        assertThat(meta.releaseYear).isEqualTo(2013)
        assertThat(meta.rating).isWithin(0.01f).of(8.5f)
        assertThat(meta.genres).containsExactly("Action", "Drama").inOrder()
        assertThat(meta.episodes).hasSize(1)
        assertThat(meta.episodes.first().episodeNumber).isEqualTo(1)
        assertThat(meta.episodes.first().episodeTitle).isEqualTo("To You, in 2000 Years")
    }

    @Test
    fun `parseCinemetaResponse extracts movie and series episodes without API keys`() {
        val body = """
            {
              "meta": {
                "imdb_id": "tt0944947",
                "name": "Game of Thrones",
                "description": "Nine noble families fight for control.",
                "releaseInfo": "2011-2019",
                "imdbRating": "9.2",
                "poster": "https://images.metahub.space/poster/small/tt0944947/img",
                "background": "https://images.metahub.space/background/medium/tt0944947/img",
                "genres": ["Drama", "Fantasy"],
                "videos": [
                  { "season": 1, "episode": 1, "name": "Winter Is Coming", "thumbnail": "https://img/ep1.jpg", "released": "2011-04-17T00:00:00.000Z" }
                ]
              }
            }
        """.trimIndent()

        val meta = resolver.parseCinemetaResponse(body, MediaExternalIds(imdb = "tt0944947"))!!
        assertThat(meta.title).isEqualTo("Game of Thrones")
        assertThat(meta.releaseYear).isEqualTo(2011)
        assertThat(meta.rating).isWithin(0.01f).of(9.2f)
        assertThat(meta.episodes.first().seasonNumber).isEqualTo(1)
        assertThat(meta.episodes.first().episodeTitle).isEqualTo("Winter Is Coming")
        assertThat(meta.episodes.first().airDate).isEqualTo("2011-04-17")
    }
}
