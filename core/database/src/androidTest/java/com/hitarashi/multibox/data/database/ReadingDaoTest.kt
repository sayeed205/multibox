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
class ReadingDaoTest {

    private lateinit var database: MultiboxDatabase
    private lateinit var dao: ReadingDao

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MultiboxDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.readingDao()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun clearRemoteIndexPreservesDownloadedChaptersAndReadingProgress() = runTest {
        dao.upsertSeries(
            listOf(
                ReadingSeriesEntity("reading:anilist:1", "manga", title = "Downloaded Manga"),
                ReadingSeriesEntity("reading:anilist:2", "manga", title = "Remote Only Manga")
            )
        )
        dao.upsertChapters(
            listOf(
                ReadingChapterEntity(
                    chapterKey = "reading:anilist:1|c1",
                    seriesKey = "reading:anilist:1",
                    telegramChatId = -1007L,
                    telegramMessageId = 1L,
                    telegramFileId = 1,
                    fileName = "c1.cbz",
                    readingType = "manga",
                    chapterNumber = 1f,
                    localPath = "/offline/c1.cbz"
                ),
                ReadingChapterEntity(
                    chapterKey = "reading:anilist:2|c1",
                    seriesKey = "reading:anilist:2",
                    telegramChatId = -1007L,
                    telegramMessageId = 2L,
                    telegramFileId = 2,
                    fileName = "c1.cbz",
                    readingType = "manga",
                    chapterNumber = 1f,
                    localPath = null
                )
            )
        )
        dao.upsertProgress(
            ReadingProgressEntity(
                chapterKey = "reading:anilist:2|c1",
                seriesKey = "reading:anilist:2",
                chapterNumber = 1f,
                currentPage = 12,
                totalPages = 24
            )
        )

        dao.clearRemoteIndex()

        assertThat(dao.getAllSeries().map { it.seriesKey }).containsExactly("reading:anilist:1")
        assertThat(dao.getChaptersForChat(-1007L).map { it.chapterKey }).containsExactly("reading:anilist:1|c1")
        assertThat(dao.getProgressForChapter("reading:anilist:2|c1")?.currentPage).isEqualTo(12)
    }

    @Test
    fun deleteChaptersByMessagesAndPruneRemovesEmptySeriesAtomically() = runTest {
        dao.upsertSeries(listOf(ReadingSeriesEntity("reading:anilist:3", "manga", title = "Bleach")))
        dao.upsertChapters(
            listOf(
                ReadingChapterEntity(
                    chapterKey = "reading:anilist:3|c1",
                    seriesKey = "reading:anilist:3",
                    telegramChatId = -1007L,
                    telegramMessageId = 10L,
                    telegramFileId = 10,
                    fileName = "c1.cbz",
                    readingType = "manga",
                    chapterNumber = 1f
                )
            )
        )

        dao.deleteChaptersByMessagesAndPrune(-1007L, listOf(10L))

        assertThat(dao.getAllSeries()).isEmpty()
        assertThat(dao.getChaptersForChat(-1007L)).isEmpty()
    }
}
