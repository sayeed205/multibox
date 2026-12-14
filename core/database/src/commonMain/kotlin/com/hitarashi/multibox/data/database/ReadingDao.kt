package com.hitarashi.multibox.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ReadingDao {

    @Transaction
    @Query("SELECT * FROM reading_series ORDER BY updated_at DESC")
    fun observeAllSeriesWithDetails(): Flow<List<ReadingSeriesWithChapters>>

    @Transaction
    @Query("SELECT * FROM reading_series WHERE series_key = :seriesKey LIMIT 1")
    fun observeSeriesWithDetails(seriesKey: String): Flow<ReadingSeriesWithChapters?>

    @Query("SELECT * FROM reading_series")
    suspend fun getAllSeries(): List<ReadingSeriesEntity>

    @Query("SELECT * FROM reading_series WHERE series_key = :seriesKey LIMIT 1")
    suspend fun getSeries(seriesKey: String): ReadingSeriesEntity?

    @Query("SELECT * FROM reading_series WHERE metadata_fetched_at = 0 OR cover_url IS NULL OR cover_url = '' ORDER BY updated_at DESC")
    suspend fun getSeriesPendingMetadata(): List<ReadingSeriesEntity>

    @Query("SELECT * FROM reading_series WHERE series_key IN (:seriesKeys)")
    suspend fun getSeriesByKeys(seriesKeys: List<String>): List<ReadingSeriesEntity>

    @Query("SELECT * FROM reading_chapters WHERE chapter_key = :chapterKey LIMIT 1")
    suspend fun getChapter(chapterKey: String): ReadingChapterEntity?

    @Query("SELECT * FROM reading_chapters WHERE telegram_chat_id = :chatId")
    suspend fun getChaptersForChat(chatId: Long): List<ReadingChapterEntity>

    @Query("SELECT telegram_message_id FROM reading_chapters WHERE telegram_chat_id = :chatId")
    suspend fun getMessageIdsForChat(chatId: Long): List<Long>

    @Query("SELECT * FROM reading_chapters WHERE series_key IN (:seriesKeys)")
    suspend fun getChaptersForSeries(seriesKeys: List<String>): List<ReadingChapterEntity>

    @Query("SELECT * FROM reading_chapters WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun getChaptersByMessages(chatId: Long, messageIds: List<Long>): List<ReadingChapterEntity>

    @Query("SELECT MAX(telegram_message_id) FROM reading_chapters WHERE telegram_chat_id = :chatId")
    suspend fun getLatestMessageIdForChat(chatId: Long): Long?

    @Query("SELECT * FROM reading_progress WHERE series_key = :seriesKey")
    suspend fun getProgressForSeries(seriesKey: String): List<ReadingProgressEntity>

    @Query("SELECT * FROM reading_progress WHERE chapter_key = :chapterKey LIMIT 1")
    suspend fun getProgressForChapter(chapterKey: String): ReadingProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeries(series: List<ReadingSeriesEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSingleSeries(series: ReadingSeriesEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapters(chapters: List<ReadingChapterEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapter(chapter: ReadingChapterEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(progress: ReadingProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgressList(progress: List<ReadingProgressEntity>)

    @Query("UPDATE reading_series SET is_in_library = :inLibrary WHERE series_key = :seriesKey")
    suspend fun setSeriesInLibrary(seriesKey: String, inLibrary: Boolean)

    @Query("UPDATE reading_series SET is_favorite = :favorite WHERE series_key = :seriesKey")
    suspend fun setSeriesFavorite(seriesKey: String, favorite: Boolean)

    @Query("UPDATE reading_series SET user_rating = :rating WHERE series_key = :seriesKey")
    suspend fun setSeriesUserRating(seriesKey: String, rating: Int?)

    @Query("UPDATE reading_series SET user_direction_override = :direction WHERE series_key = :seriesKey")
    suspend fun setSeriesDirectionOverride(seriesKey: String, direction: String?)

    @Query("UPDATE reading_chapters SET local_path = :localPath, page_count = COALESCE(:pageCount, page_count) WHERE chapter_key = :chapterKey")
    suspend fun updateChapterLocalPath(chapterKey: String, localPath: String?, pageCount: Int? = null)

    @Query("DELETE FROM reading_chapters WHERE telegram_chat_id = :chatId AND telegram_message_id IN (:messageIds)")
    suspend fun deleteChaptersByMessages(chatId: Long, messageIds: List<Long>)

    @Query("DELETE FROM reading_chapters WHERE telegram_chat_id NOT IN (:activeChatIds)")
    suspend fun deleteChaptersNotInChats(activeChatIds: List<Long>)

    @Query("DELETE FROM reading_chapters")
    suspend fun deleteAllChapters()

    @Query("DELETE FROM reading_chapters WHERE local_path IS NULL OR local_path = ''")
    suspend fun deleteRemoteOnlyChapters()

    @Query("DELETE FROM reading_series WHERE series_key NOT IN (SELECT DISTINCT series_key FROM reading_chapters)")
    suspend fun deleteOrphanSeries()

    @Transaction
    suspend fun reconcileFullSync(activeChatIds: List<Long>) {
        if (activeChatIds.isEmpty()) {
            deleteRemoteOnlyChapters()
        } else {
            deleteChaptersNotInChats(activeChatIds)
        }
        deleteOrphanSeries()
    }

    @Transaction
    suspend fun deleteChaptersByMessagesAndPrune(chatId: Long, messageIds: List<Long>) {
        if (messageIds.isEmpty()) return
        messageIds.chunked(900).forEach { chunk -> deleteChaptersByMessages(chatId, chunk) }
        deleteOrphanSeries()
    }

    @Transaction
    suspend fun clearRemoteIndex() {
        deleteRemoteOnlyChapters()
        deleteOrphanSeries()
    }
}
