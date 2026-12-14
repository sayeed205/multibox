package com.hitarashi.multibox.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey
    @JsonNames("song_id")
    val songId: Long,
    val content: String,
    @JsonNames("is_synced")
    val isSynced: Boolean = false,
    val source: String? = null,
    @ColumnInfo(name = "provider_url", defaultValue = "NULL")
    val providerUrl: String? = null,
    @ColumnInfo(name = "author", defaultValue = "NULL")
    val author: String? = null,
    @ColumnInfo(name = "author_url", defaultValue = "NULL")
    val authorUrl: String? = null,
    @ColumnInfo(name = "timing_tier", defaultValue = "0")
    val timingTier: Int = 0,
    @ColumnInfo(name = "miss_lookup_key", defaultValue = "NULL")
    val missLookupKey: String? = null,
    @ColumnInfo(name = "miss_expires_at", defaultValue = "NULL")
    val missExpiresAt: Long? = null
) {
    companion object {
        const val SOURCE_NOT_FOUND = "LYRICS_NOT_FOUND"
        const val TIER_NONE = 0
        const val TIER_PLAIN = 1
        const val TIER_LINE_SYNCED = 2
        const val TIER_WORD_SYNCED = 3
    }
}
