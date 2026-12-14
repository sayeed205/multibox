package com.hitarashi.multibox.data.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hitarashi.multibox.data.model.TransitionSettings
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@Entity(
    tableName = "transition_rules",
    indices = [Index(value = ["playlistId", "fromTrackId", "toTrackId"], unique = true)]
)
data class TransitionRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val playlistId: String,
    @JsonNames("fromSongId", "from_song_id")
    val fromTrackId: String?,
    @JsonNames("toSongId", "to_song_id")
    val toTrackId: String?,
    @Embedded
    val settings: TransitionSettings
)
