package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.data.backup.BackupGateway
import com.hitarashi.multibox.data.backup.NoopBackupGateway
import com.hitarashi.multibox.data.backup.model.BackupHistoryEntry
import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupTransferProgressUpdate
import com.hitarashi.multibox.data.backup.model.RestorePlan
import com.hitarashi.multibox.data.backup.model.RestoreResult
import com.hitarashi.multibox.data.model.Playlist
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.preferences.AlbumArtPaletteStyle
import com.hitarashi.multibox.data.repository.ArtistImageGateway
import com.hitarashi.multibox.data.update.AppUpdateGateway
import com.hitarashi.multibox.data.update.UpdateChannel
import com.hitarashi.multibox.data.update.UpdateStatus
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.data.worker.SyncProgress
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputDevice
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputGateway
import com.hitarashi.multibox.presentation.viewmodel.ColorSchemePair
import com.hitarashi.multibox.shared.presentation.viewmodel.BackupTransferTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultBackupTransferTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultPlaylistPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.M3uSyncStateSnapshot
import com.hitarashi.multibox.shared.presentation.viewmodel.MashupDeckControllerFactory
import com.hitarashi.multibox.shared.presentation.viewmodel.NoopMashupDeckControllerFactory
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultSettingsPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultSmartMixTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupPermissionsGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupPermissionsSnapshot
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.SystemVolumeGateway
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.koin.core.module.Module
import org.koin.dsl.module

class AndroidPlatformGatewayHolder {
    @Volatile
    var librarySyncDelegate: LibrarySyncGateway? = null

    @Volatile
    var artistImageDelegate: ArtistImageGateway? = null

    @Volatile
    var appUpdateDelegate: AppUpdateGateway? = null

    @Volatile
    var systemVolumeDelegate: SystemVolumeGateway? = null

    @Volatile
    var audioOutputDelegate: AudioOutputGateway? = null

    @Volatile
    var backupDelegate: BackupGateway? = null

    @Volatile
    var setupPermissionsDelegate: SetupPermissionsGateway? = null

    @Volatile
    var backupTransferTextDelegate: BackupTransferTextProvider? = null

    @Volatile
    var settingsPlatformDelegate: SettingsPlatformGateway? = null

    @Volatile
    var playlistPlatformDelegate: PlaylistPlatformGateway? = null

    @Volatile
    var m3uSyncDelegate: M3uSyncGateway? = null

    @Volatile
    var mashupDeckFactoryDelegate: MashupDeckControllerFactory? = null
}

private class DelegatingLibrarySyncGateway(
    private val holder: AndroidPlatformGatewayHolder
) : LibrarySyncGateway {
    override val isSyncing: Flow<Boolean>
        get() = holder.librarySyncDelegate?.isSyncing ?: flowOf(false)
    override val syncProgress: Flow<SyncProgress>
        get() = holder.librarySyncDelegate?.syncProgress ?: flowOf(SyncProgress())
    override val syncFailed: Flow<Unit>
        get() = holder.librarySyncDelegate?.syncFailed ?: emptyFlow()
    override fun sync() { holder.librarySyncDelegate?.sync() }
    override fun fullSync(deepScan: Boolean) { holder.librarySyncDelegate?.fullSync(deepScan) }
    override fun rebuildDatabase() { holder.librarySyncDelegate?.rebuildDatabase() }
    override fun forceRefresh() { holder.librarySyncDelegate?.forceRefresh() }
}

private class DelegatingArtistImageGateway(
    private val holder: AndroidPlatformGatewayHolder
) : ArtistImageGateway {
    override suspend fun getArtistImageUrl(artistName: String, artistId: Long): String? =
        holder.artistImageDelegate?.getArtistImageUrl(artistName, artistId)

    override suspend fun getEffectiveArtistImageUrl(artistId: Long, artistName: String): String? =
        holder.artistImageDelegate?.getEffectiveArtistImageUrl(artistId, artistName)

    override suspend fun setCustomArtistImageFromUri(artistId: Long, sourceUriString: String): String? =
        holder.artistImageDelegate?.setCustomArtistImageFromUri(artistId, sourceUriString)

    override suspend fun clearCustomArtistImage(artistId: Long) {
        holder.artistImageDelegate?.clearCustomArtistImage(artistId)
    }
}

private class DelegatingAppUpdateGateway(
    private val holder: AndroidPlatformGatewayHolder
) : AppUpdateGateway {
    private val fallbackStatus = MutableStateFlow<UpdateStatus>(UpdateStatus.Idle)

    override val installedVersionName: String
        get() = holder.appUpdateDelegate?.installedVersionName ?: "0.0.0"
    override val installedChannel: UpdateChannel
        get() = holder.appUpdateDelegate?.installedChannel ?: UpdateChannel.STABLE
    override val selectedChannel: Flow<UpdateChannel>
        get() = holder.appUpdateDelegate?.selectedChannel ?: flowOf(UpdateChannel.STABLE)
    override val autoCheckEnabled: Flow<Boolean>
        get() = holder.appUpdateDelegate?.autoCheckEnabled ?: flowOf(false)
    override val status: StateFlow<UpdateStatus>
        get() = holder.appUpdateDelegate?.status ?: fallbackStatus.asStateFlow()
    override fun checkNow() { holder.appUpdateDelegate?.checkNow() }
    override fun setChannel(channel: UpdateChannel) { holder.appUpdateDelegate?.setChannel(channel) }
    override fun setAutoCheck(enabled: Boolean) { holder.appUpdateDelegate?.setAutoCheck(enabled) }
    override fun downloadAndInstall() { holder.appUpdateDelegate?.downloadAndInstall() }
    override fun cancel() { holder.appUpdateDelegate?.cancel() }
    override fun dismiss() { holder.appUpdateDelegate?.dismiss() }
    override fun canRequestPackageInstalls(): Boolean =
        holder.appUpdateDelegate?.canRequestPackageInstalls() == true
    override fun resumeInstall() { holder.appUpdateDelegate?.resumeInstall() }
}

internal actual fun platformGatewaysModule(): Module = module {
    single { AndroidPlatformGatewayHolder() }
    single<LibrarySyncGateway> { DelegatingLibrarySyncGateway(holder = get()) }
    single<ArtistImageGateway> { DelegatingArtistImageGateway(holder = get()) }
    single<AppUpdateGateway> { DelegatingAppUpdateGateway(holder = get()) }
    single<SystemVolumeGateway> {
        val holder: AndroidPlatformGatewayHolder = get()
        object : SystemVolumeGateway {
            override fun getVolumePercent(): Float = holder.systemVolumeDelegate?.getVolumePercent() ?: 0.5f
            override fun setVolumePercent(percent: Float) {
                holder.systemVolumeDelegate?.setVolumePercent(percent)
            }
        }
    }
    single<SmartMixTextProvider> { DefaultSmartMixTextProvider }
    single<AudioOutputGateway> {
        val holder: AndroidPlatformGatewayHolder = get()
        val fallbackOutputs = MutableStateFlow<List<AudioOutputDevice>>(emptyList()).asStateFlow()
        object : AudioOutputGateway {
            override val outputs: StateFlow<List<AudioOutputDevice>>
                get() = holder.audioOutputDelegate?.outputs ?: fallbackOutputs
            override fun start() { holder.audioOutputDelegate?.start() }
            override fun stop() { holder.audioOutputDelegate?.stop() }
            override fun select(deviceId: Int) { holder.audioOutputDelegate?.select(deviceId) }
        }
    }
    single<BackupGateway> {
        val holder: AndroidPlatformGatewayHolder = get()
        object : BackupGateway {
            override fun getBackupHistory(): Flow<List<BackupHistoryEntry>> =
                holder.backupDelegate?.getBackupHistory() ?: NoopBackupGateway.getBackupHistory()
            override suspend fun export(uri: String, sections: Set<BackupSection>, passphrase: String?, onProgress: (BackupTransferProgressUpdate) -> Unit): Result<Unit> =
                holder.backupDelegate?.export(uri, sections, passphrase, onProgress) ?: NoopBackupGateway.export(uri, sections, passphrase, onProgress)
            override suspend fun inspectBackup(uri: String, passphrase: String?): Result<RestorePlan> =
                holder.backupDelegate?.inspectBackup(uri, passphrase) ?: NoopBackupGateway.inspectBackup(uri, passphrase)
            override suspend fun restore(uri: String, plan: RestorePlan, onProgress: (BackupTransferProgressUpdate) -> Unit): Result<RestoreResult> =
                holder.backupDelegate?.restore(uri, plan, onProgress) ?: NoopBackupGateway.restore(uri, plan, onProgress)
            override fun discardDecryptedBackup(uri: String) {
                holder.backupDelegate?.discardDecryptedBackup(uri)
            }
            override suspend fun removeBackupHistoryEntry(uri: String) {
                holder.backupDelegate?.removeBackupHistoryEntry(uri)
            }
        }
    }
    single<SetupPermissionsGateway> {
        val holder: AndroidPlatformGatewayHolder = get()
        object : SetupPermissionsGateway {
            override fun checkPermissions(): SetupPermissionsSnapshot =
                holder.setupPermissionsDelegate?.checkPermissions() ?: SetupPermissionsSnapshot()
        }
    }
    single<BackupTransferTextProvider> {
        val holder: AndroidPlatformGatewayHolder = get()
        object : BackupTransferTextProvider {
            private fun active(): BackupTransferTextProvider =
                holder.backupTransferTextDelegate ?: DefaultBackupTransferTextProvider
            override fun invalidBackupFormat(detail: String?): String = active().invalidBackupFormat(detail)
            override fun preparingRestoreTitle(): String = active().preparingRestoreTitle()
            override fun startingTaskDetail(): String = active().startingTaskDetail()
            override fun restoreCompletedSuccess(): String = active().restoreCompletedSuccess()
            override fun restoreCompletedPartialIssues(): String = active().restoreCompletedPartialIssues()
            override fun restoreCouldNotComplete(error: String?): String = active().restoreCouldNotComplete(error)
            override fun restoreFailed(error: String?): String = active().restoreFailed(error)
            override fun preparingBackupTitle(): String = active().preparingBackupTitle()
            override fun startingBackupTaskDetail(): String = active().startingBackupTaskDetail()
            override fun dataExportedSuccess(): String = active().dataExportedSuccess()
            override fun exportFailed(detail: String?): String = active().exportFailed(detail)
            override fun dataRestoredSuccess(): String = active().dataRestoredSuccess()
            override fun restorePartialUnresolved(failedSectionNames: String): String = active().restorePartialUnresolved(failedSectionNames)
            override fun unknownError(): String = active().unknownError()
        }
    }
    single<SettingsPlatformGateway> {
        val holder: AndroidPlatformGatewayHolder = get()
        object : SettingsPlatformGateway {
            private fun active(): SettingsPlatformGateway =
                holder.settingsPlatformDelegate ?: DefaultSettingsPlatformGateway
            override val pcmFloatOutputSupported: Boolean get() = active().pcmFloatOutputSupported
            override val bitPerfectUsbOutputSupported: Boolean get() = active().bitPerfectUsbOutputSupported
            override fun currentLanguageTag(): String = active().currentLanguageTag()
            override fun applyLanguage(normalizedTag: String) = active().applyLanguage(normalizedTag)
            override suspend fun getPreviewColorScheme(albumArtUri: String, paletteStyle: AlbumArtPaletteStyle, colorAccuracyLevel: Int): ColorSchemePair? =
                active().getPreviewColorScheme(albumArtUri, paletteStyle, colorAccuracyLevel)
            override suspend fun setFolderArtworkEnabled(enabled: Boolean) = active().setFolderArtworkEnabled(enabled)
            override fun updateAlbumArtCacheLimitMb(limitMb: Int) = active().updateAlbumArtCacheLimitMb(limitMb)
            override fun testCrashMessage(): String = active().testCrashMessage()
        }
    }
    single<PlaylistPlatformGateway> {
        val holder: AndroidPlatformGatewayHolder = get()
        object : PlaylistPlatformGateway {
            private fun active(): PlaylistPlatformGateway =
                holder.playlistPlatformDelegate ?: DefaultPlaylistPlatformGateway
            override suspend fun saveCoverImage(imageUri: String, uniqueId: String, cropScale: Float, cropPanX: Float, cropPanY: Float): String? =
                active().saveCoverImage(imageUri, uniqueId, cropScale, cropPanX, cropPanY)
            override fun deleteManagedCoverImage(path: String) = active().deleteManagedCoverImage(path)
            override suspend fun parseM3u(uri: String): Pair<String, List<String>> = active().parseM3u(uri)
            override suspend fun exportM3u(playlist: Playlist, songs: List<Song>, uri: String) =
                active().exportM3u(playlist, songs, uri)
            override suspend fun exportPlaylistsAsM3u(playlistsWithSongs: List<Pair<Playlist, List<Song>>>) =
                active().exportPlaylistsAsM3u(playlistsWithSongs)
            override suspend fun showMessage(message: String) = active().showMessage(message)
        }
    }
    single<MashupDeckControllerFactory> {
        val holder: AndroidPlatformGatewayHolder = get()
        MashupDeckControllerFactory {
            (holder.mashupDeckFactoryDelegate ?: NoopMashupDeckControllerFactory).create()
        }
    }
    single<M3uSyncGateway> {
        val holder: AndroidPlatformGatewayHolder = get()
        val fallback = com.hitarashi.multibox.shared.presentation.viewmodel.DefaultM3uSyncGateway(
            preferences = get(),
            scope = get()
        )
        object : M3uSyncGateway {
            private fun active(): M3uSyncGateway = holder.m3uSyncDelegate ?: fallback
            override val state: StateFlow<M3uSyncStateSnapshot> get() = active().state
            override suspend fun configure(treeUri: String) = active().configure(treeUri)
            override suspend fun syncNow() = active().syncNow()
            override suspend fun disable() = active().disable()
        }
    }
}
