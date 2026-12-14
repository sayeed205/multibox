package com.hitarashi.multibox.data.backup

import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.backup.model.RestoreResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface BackupGateway {
    fun getBackupHistory(): Flow<List<BackupHistoryEntry>>
    suspend fun export(
        uri: String,
        sections: Set<BackupSection>,
        passphrase: String? = null,
        onProgress: (BackupTransferProgressUpdate) -> Unit = {}
    ): Result<Unit>

    suspend fun inspectBackup(
        uri: String,
        passphrase: String? = null
    ): Result<RestorePlan>

    suspend fun restore(
        uri: String,
        plan: RestorePlan,
        onProgress: (BackupTransferProgressUpdate) -> Unit = {}
    ): Result<RestoreResult>

    fun discardDecryptedBackup(uri: String)
    suspend fun removeBackupHistoryEntry(uri: String)
}

object NoopBackupGateway : BackupGateway {
    override fun getBackupHistory(): Flow<List<BackupHistoryEntry>> = flowOf(emptyList())

    override suspend fun export(
        uri: String,
        sections: Set<BackupSection>,
        passphrase: String?,
        onProgress: (BackupTransferProgressUpdate) -> Unit
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Backup export is not yet supported on this platform"))

    override suspend fun inspectBackup(
        uri: String,
        passphrase: String?
    ): Result<RestorePlan> = Result.failure(UnsupportedOperationException("Backup restore is not yet supported on this platform"))

    override suspend fun restore(
        uri: String,
        plan: RestorePlan,
        onProgress: (BackupTransferProgressUpdate) -> Unit
    ): Result<RestoreResult> = Result.success(RestoreResult.TotalFailure("Backup restore is not yet supported on this platform"))

    override fun discardDecryptedBackup(uri: String) = Unit
    override suspend fun removeBackupHistoryEntry(uri: String) = Unit
}
