package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.data.backup.BackupGateway
import com.hitarashi.multibox.data.backup.KmpBackupGateway
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.repository.ArtistImageGateway
import com.hitarashi.multibox.data.update.AppUpdateGateway
import com.hitarashi.multibox.data.worker.LibrarySyncGateway
import com.hitarashi.multibox.presentation.viewmodel.ArtworkColorSchemeProvider
import com.hitarashi.multibox.presentation.viewmodel.AudioOutputGateway
import com.hitarashi.multibox.presentation.viewmodel.NoopAudioOutputGateway
import com.hitarashi.multibox.presentation.viewmodel.NoopUsbDacGateway
import com.hitarashi.multibox.presentation.viewmodel.UsbDacGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.BackupTransferTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultBackupTransferTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultSmartMixTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.DesktopSetupPermissionsGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.MashupDeckControllerFactory
import com.hitarashi.multibox.shared.presentation.viewmodel.NoopMashupDeckControllerFactory
import com.hitarashi.multibox.shared.presentation.viewmodel.PlaylistPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SettingsPlatformGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SetupPermissionsGateway
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.SystemVolumeGateway
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.module

private class DesktopArtistImageGateway(
    private val musicDao: com.hitarashi.multibox.data.database.MusicDao
) : ArtistImageGateway {
    override suspend fun getArtistImageUrl(artistName: String, artistId: Long): String? =
        if (artistName.isBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                val canonicalId = musicDao.getArtistIdByNormalizedName(artistName) ?: artistId
                musicDao.getArtistImageUrl(canonicalId)
                    ?: musicDao.getArtistImageUrlByNormalizedName(artistName)
            }
        }

    override suspend fun getEffectiveArtistImageUrl(artistId: Long, artistName: String): String? =
        withContext(Dispatchers.IO) {
            musicDao.getArtistCustomImage(artistId)?.takeIf { it.isNotBlank() }
                ?: getArtistImageUrl(artistName, artistId)
        }
}

internal actual fun platformGatewaysModule(): Module = module {
    single<LibrarySyncGateway> {
        DesktopLibrarySyncGateway(
            musicDao = get(),
            userPreferencesRepository = get(),
            json = get()
        )
    }
    single<ArtistImageGateway> { DesktopArtistImageGateway(musicDao = get()) }
    single { ArtworkColorSchemeProvider { null } }
    single<AppUpdateGateway> { DesktopAppUpdateGateway(preferences = get()) }
    single<SystemVolumeGateway> {
        object : SystemVolumeGateway {
            private var volume = 0.7f
            override fun getVolumePercent(): Float = volume
            override fun setVolumePercent(percent: Float) {
                volume = percent.coerceIn(0f, 1f)
            }
        }
    }
    single<SmartMixTextProvider> { DefaultSmartMixTextProvider }
    single<AudioOutputGateway> { NoopAudioOutputGateway }
    single<UsbDacGateway> { NoopUsbDacGateway }
    single<BackupGateway> {
        KmpBackupGateway(
            cacheDirPath = get<SharedPlatformPaths>().cacheDirPath,
            openInputStream = { uriString -> File(uriString).takeIf { it.isFile }?.inputStream() },
            backupWriter = get(),
            backupReader = get(),
            restorePlanner = get(),
            restoreExecutor = get(),
            validationPipeline = get(),
            backupHistoryRepository = get(),
            handlers = get(named("backupHandlers"))
        )
    }
    single<SetupPermissionsGateway> { DesktopSetupPermissionsGateway }
    single<BackupTransferTextProvider> { DefaultBackupTransferTextProvider }
    single<SettingsPlatformGateway> { DesktopSettingsPlatformGateway() }
    single<PlaylistPlatformGateway> {
        DesktopPlaylistPlatformGateway(appFilesDirPath = get<SharedPlatformPaths>().filesDirPath)
    }
    single<MashupDeckControllerFactory> { NoopMashupDeckControllerFactory }
}
