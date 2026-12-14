package com.hitarashi.multibox.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@Entity(
    tableName = "favorites",
    indices = [
        Index(value = ["timestamp"], unique = false)
    ]
)
data class FavoritesEntity(
    @PrimaryKey
    @JsonNames("song_id")
    val songId: Long,
    @JsonNames("is_favorite")
    val isFavorite: Boolean = true,
    @JsonNames("addedAt", "added_at")
    val timestamp: Long = currentEpochMillis()
)
