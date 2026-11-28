package com.hitarashi.multibox.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey
    @SerializedName(value = "songId", alternate = ["song_id"])
    val songId: Long,
    @SerializedName("content")
    val content: String,
    @SerializedName(value = "isSynced", alternate = ["is_synced"])
    val isSynced: Boolean = false,
    @SerializedName("source")
    val source: String? = null,
    @ColumnInfo(name = "provider_url", defaultValue = "NULL")
    @SerializedName("providerUrl")
    val providerUrl: String? = null,
    @ColumnInfo(name = "author", defaultValue = "NULL")
    @SerializedName("author")
    val author: String? = null,
    @ColumnInfo(name = "author_url", defaultValue = "NULL")
    @SerializedName("authorUrl")
    val authorUrl: String? = null,
    @ColumnInfo(name = "timing_tier", defaultValue = "0")
    @SerializedName("timingTier")
    val timingTier: Int = 0,
    @ColumnInfo(name = "miss_lookup_key", defaultValue = "NULL")
    @SerializedName("missLookupKey")
    val missLookupKey: String? = null,
    @ColumnInfo(name = "miss_expires_at", defaultValue = "NULL")
    @SerializedName("missExpiresAt")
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
