package com.hitarashi.multibox.shared.di

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.hitarashi.multibox.data.backup.format.BackupArchiveReader
import com.hitarashi.multibox.data.backup.format.BackupFormatDetector
import com.hitarashi.multibox.data.backup.format.BackupReader
import com.hitarashi.multibox.data.backup.format.BackupWriter
import com.hitarashi.multibox.data.backup.format.readHeader
import com.hitarashi.multibox.data.backup.model.BackupValidationResult
import com.hitarashi.multibox.data.backup.model.ValidationError
import com.hitarashi.multibox.data.backup.validation.BackupFileValidator
import com.hitarashi.multibox.data.backup.validation.FileBackupFileValidator
import java.io.File
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformFeatureModule(): Module = module {
    single {
        val context: Context = get()
        SharedPlatformPaths(
            filesDirPath = context.filesDir.absolutePath,
            cacheDirPath = context.cacheDir.absolutePath
        )
    }
    single {
        val context: Context = get()
        SharedNetworkStatus {
            val connectivityManager =
                context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return@SharedNetworkStatus false
            val network = connectivityManager.activeNetwork ?: return@SharedNetworkStatus false
            val capabilities =
                connectivityManager.getNetworkCapabilities(network) ?: return@SharedNetworkStatus false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        }
    }
}

internal actual fun platformBackupModule(): Module = module {
    single {
        val context: Context = get()
        BackupReader(
            openInputStream = { uriString ->
                if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
                    context.contentResolver.openInputStream(Uri.parse(uriString))
                } else {
                    File(uriString).takeIf { it.isFile }?.inputStream()
                }
            },
            json = get(),
            formatDetector = get(),
            legacyAdapter = get()
        )
    }
    single<BackupArchiveReader> { get<BackupReader>() }
    single {
        val context: Context = get()
        BackupWriter(
            openOutputStream = { uriString ->
                if (uriString.startsWith("content://") || uriString.startsWith("file://")) {
                    context.contentResolver.openOutputStream(Uri.parse(uriString))
                } else {
                    File(uriString).apply { parentFile?.mkdirs() }.outputStream()
                }
            },
            json = get()
        )
    }
    single<BackupFileValidator> {
        val context: Context = get()
        val formatDetector: BackupFormatDetector = get()
        val fileValidator = FileBackupFileValidator(formatDetector)
        BackupFileValidator { uriString ->
            if (uriString.startsWith("content://")) {
                val stream = context.contentResolver.openInputStream(Uri.parse(uriString))
                if (stream == null) {
                    BackupValidationResult.Invalid(
                        listOf(ValidationError(code = "UNREADABLE_FILE", message = "Cannot open backup file."))
                    )
                } else {
                    val format = stream.use { formatDetector.detect(formatDetector.readHeader(it)) }
                    if (format == BackupFormatDetector.Format.UNKNOWN) {
                        BackupValidationResult.Invalid(
                            listOf(ValidationError(code = "UNKNOWN_FORMAT", message = "Unrecognized backup file format."))
                        )
                    } else {
                        BackupValidationResult.Valid
                    }
                }
            } else {
                val path = uriString.removePrefix("file://")
                fileValidator.validate(path)
            }
        }
    }
}
