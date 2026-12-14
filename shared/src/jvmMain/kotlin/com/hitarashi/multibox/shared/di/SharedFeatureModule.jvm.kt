package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.data.backup.format.BackupArchiveReader
import com.hitarashi.multibox.data.backup.format.BackupReader
import com.hitarashi.multibox.data.backup.format.BackupWriter
import com.hitarashi.multibox.data.backup.validation.BackupFileValidator
import com.hitarashi.multibox.data.backup.validation.FileBackupFileValidator
import java.io.File
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformFeatureModule(): Module = module {
    single {
        val homeRoot = System.getProperty("multibox.home")?.takeIf { it.isNotBlank() }
            ?: File(System.getProperty("user.home"), ".multibox").absolutePath
        val filesDir = File(homeRoot, "files").apply { mkdirs() }
        val cacheDir = File(homeRoot, "cache").apply { mkdirs() }
        SharedPlatformPaths(
            filesDirPath = filesDir.absolutePath,
            cacheDirPath = cacheDir.absolutePath
        )
    }
    single { SharedNetworkStatus { true } }
}

internal actual fun platformBackupModule(): Module = module {
    single {
        BackupReader(
            openInputStream = { uriString -> File(uriString).takeIf { it.isFile }?.inputStream() },
            json = get(),
            formatDetector = get(),
            legacyAdapter = get()
        )
    }
    single<BackupArchiveReader> { get<BackupReader>() }
    single {
        BackupWriter(
            openOutputStream = { uriString ->
                File(uriString).apply { parentFile?.mkdirs() }.outputStream()
            },
            json = get()
        )
    }
    single<BackupFileValidator> { FileBackupFileValidator(formatDetector = get()) }
}
