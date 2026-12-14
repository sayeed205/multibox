package com.hitarashi.multibox.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@Entity(
    tableName = "song_engagements",
    indices = [
        Index(value = ["play_count"], unique = false)
    ]
)
data class SongEngagementEntity(
    @PrimaryKey
    @ColumnInfo(name = "song_id")
    @JsonNames("song_id")
    val songId: String,

    @ColumnInfo(name = "play_count")
    @JsonNames("play_count", "score", "plays")
    val playCount: Int = 0,

    @ColumnInfo(name = "total_play_duration_ms")
    @JsonNames("total_play_duration_ms", "totalDuration", "total_duration", "durationMs", "duration_ms")
    val totalPlayDurationMs: Long = 0L,

    @ColumnInfo(name = "last_played_timestamp")
    @JsonNames("last_played_timestamp", "lastPlayedAt", "last_played_at", "timestamp")
    val lastPlayedTimestamp: Long = 0L
)
