package com.hitarashi.multibox.data.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaCatalogDaoTest {

    private lateinit var database: MultiboxDatabase
    private lateinit var dao: MediaCatalogDao

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MultiboxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.mediaCatalogDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun indexedTokenLookupAndBatchEpisodePreloadWork() = runTest {
        val aot = MediaTitleEntity(
            titleKey = "anilist:16498",
            mediaType = "anime",
            title = "Attack on Titan",
            anilistId = "16498",
            kitsuId = "7442",
            bangumiId = "55770"
        )
        val matrix = MediaTitleEntity(
            titleKey = "tmdb:movie:603",
            mediaType = "movie",
            title = "The Matrix",
            tmdbId = "603"
        )
        dao.upsertTitlesWithTokens(listOf(aot, matrix))
        dao.upsertEpisodes(
            listOf(
                MediaEpisodeEntity("anilist:16498|s1e1", "anilist:16498", 1, 1, "To You, in 2000 Years"),
                MediaEpisodeEntity("tmdb:movie:603|movie", "tmdb:movie:603", 0, 1, "The Matrix")
            )
        )

        assertThat(dao.findTitleByAnyToken(listOf("bangumi:55770"))?.titleKey).isEqualTo("anilist:16498")
        assertThat(dao.findTitlesByTokens(listOf("kitsu:7442", "tmdb:movie:603")).map { it.titleKey })
            .containsExactly("anilist:16498", "tmdb:movie:603")
        assertThat(dao.getEpisodesForTitles(listOf("anilist:16498", "tmdb:movie:603")))
            .hasSize(2)
    }

    @Test
    fun clearRemoteIndexPreservesOfflineDownloadsAndWatchProgress() = runTest {
        val offlineShow = MediaTitleEntity(
            titleKey = "tmdb:tv:1396",
            mediaType = "show",
            title = "Breaking Bad",
            tmdbId = "1396"
        )
        val onlineMovie = MediaTitleEntity(
            titleKey = "tmdb:movie:603",
            mediaType = "movie",
            title = "The Matrix",
            tmdbId = "603"
        )
        dao.upsertTitlesWithTokens(listOf(offlineShow, onlineMovie))
        dao.upsertEpisodes(
            listOf(
                MediaEpisodeEntity("tmdb:tv:1396|s1e1", "tmdb:tv:1396", 1, 1, "Pilot"),
                MediaEpisodeEntity("tmdb:movie:603|movie", "tmdb:movie:603", 0, 1, "The Matrix")
            )
        )
        dao.upsertStreams(
            listOf(
                TelegramMediaStreamEntity(
                    episodeKey = "tmdb:tv:1396|s1e1",
                    titleKey = "tmdb:tv:1396",
                    mediaType = "show",
                    seasonNumber = 1,
                    episodeNumber = 1,
                    kind = "video",
                    telegramChatId = -1001L,
                    telegramMessageId = 10L,
                    fileId = 10,
                    uniqueFileId = "u10",
                    fileName = "ep1.mkv",
                    localPath = "/offline/ep1.mkv"
                ),
                TelegramMediaStreamEntity(
                    episodeKey = "tmdb:movie:603|movie",
                    titleKey = "tmdb:movie:603",
                    mediaType = "movie",
                    seasonNumber = 0,
                    episodeNumber = 1,
                    kind = "video",
                    telegramChatId = -1001L,
                    telegramMessageId = 11L,
                    fileId = 11,
                    uniqueFileId = "u11",
                    fileName = "matrix.mkv",
                    localPath = null
                )
            )
        )
        dao.upsertWatchProgress(
            MediaWatchProgressEntity(
                episodeKey = "tmdb:movie:603|movie",
                titleKey = "tmdb:movie:603",
                seasonNumber = 0,
                episodeNumber = 1,
                positionMs = 45_000L,
                durationMs = 100_000L
            )
        )

        dao.clearRemoteIndex()

        assertThat(dao.getAllTitles().map { it.titleKey }).containsExactly("tmdb:tv:1396")
        assertThat(dao.getStreamsForChat(-1001L).map { it.telegramMessageId }).containsExactly(10L)
        assertThat(dao.getProgressForEpisode("tmdb:movie:603|movie")?.positionMs).isEqualTo(45_000L)
    }
}
