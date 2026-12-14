package com.hitarashi.multibox.data.worker

import kotlinx.coroutines.flow.Flow

data class SyncProgress(
    val isRunning: Boolean = false,
    val currentCount: Int = 0,
    val totalCount: Int = 0,
    val isCompleted: Boolean = false,
    val phase: SyncPhase = SyncPhase.IDLE
) {
    enum class SyncPhase {
        IDLE,
        FETCHING_MEDIASTORE,
        PROCESSING_FILES,
        SAVING_TO_DATABASE,
        SCANNING_LRC,
        CLEANING_CACHE,
        SYNCING_CLOUD,
        COMPLETING
    }

    val progress: Float
        get() = if (totalCount > 0) currentCount.toFloat() / totalCount else 0f

    val hasProgress: Boolean
        get() = totalCount > 0
}

interface LibrarySyncGateway {
    val isSyncing: Flow<Boolean>
    val syncProgress: Flow<SyncProgress>
    val syncFailed: Flow<Unit>
    fun sync()
    fun fullSync(deepScan: Boolean = true)
    fun rebuildDatabase()
    fun forceRefresh()
}
