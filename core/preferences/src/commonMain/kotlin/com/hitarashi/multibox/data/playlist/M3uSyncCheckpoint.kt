package com.hitarashi.multibox.data.playlist

import kotlinx.serialization.Serializable

@Serializable
data class M3uSyncCheckpoint(
    val appHash: String,
    val fileHash: String,
)
