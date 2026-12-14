package com.hitarashi.multibox.data.listenbrainz

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath

/**
 * Pure Okio JSON file-backed [ListenBrainzCredentialStore] for KMP targets where Android's
 * EncryptedSharedPreferences is unavailable.
 */
class OkioListenBrainzCredentialStore(
    private val filePath: String
) : ListenBrainzCredentialStore {

    @Serializable
    private data class StoredCredentials(
        val token: String? = null,
        val userName: String? = null,
        val authInvalid: Boolean = false,
        val serverUrl: String? = null
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override fun read(): ListenBrainzCredentials {
        val path = filePath.toPath()
        if (!FileSystem.SYSTEM.exists(path)) return ListenBrainzCredentials()
        return runCatching {
            val raw = FileSystem.SYSTEM.read(path) { readUtf8() }
            val stored = json.decodeFromString<StoredCredentials>(raw)
            ListenBrainzCredentials(
                token = stored.token,
                userName = stored.userName,
                authInvalid = stored.authInvalid,
                serverUrl = stored.serverUrl
            )
        }.getOrDefault(ListenBrainzCredentials())
    }

    override fun saveConnection(token: String, userName: String, serverUrl: String?) {
        val path = filePath.toPath()
        path.parent?.let { parent ->
            if (!FileSystem.SYSTEM.exists(parent)) {
                FileSystem.SYSTEM.createDirectories(parent)
            }
        }
        val payload = json.encodeToString(
            StoredCredentials(
                token = token,
                userName = userName,
                authInvalid = false,
                serverUrl = serverUrl
            )
        )
        FileSystem.SYSTEM.write(path) {
            writeUtf8(payload)
        }
        restrictCredentialFilePermissions(filePath)
    }

    override fun markAuthInvalid() {
        val current = read()
        if (current.token == null && current.userName == null) return
        val path = filePath.toPath()
        path.parent?.let { parent ->
            if (!FileSystem.SYSTEM.exists(parent)) {
                FileSystem.SYSTEM.createDirectories(parent)
            }
        }
        val payload = json.encodeToString(
            StoredCredentials(
                token = current.token,
                userName = current.userName,
                authInvalid = true,
                serverUrl = current.serverUrl
            )
        )
        FileSystem.SYSTEM.write(path) {
            writeUtf8(payload)
        }
        restrictCredentialFilePermissions(filePath)
    }

    override fun clear() {
        val path = filePath.toPath()
        if (FileSystem.SYSTEM.exists(path)) {
            FileSystem.SYSTEM.delete(path, mustExist = false)
        }
    }
}

/**
 * Fallback [ScrobbleFlushScheduler] for non-WorkManager KMP targets; ListenBrainz submissions
 * still execute synchronously via explicit `flush()` / `tryFlush()`.
 */
class NoOpScrobbleFlushScheduler : ScrobbleFlushScheduler {
    override fun scheduleFlush() = Unit

    override fun scheduleFlushAfter(delaySeconds: Long) = Unit
}

internal expect fun restrictCredentialFilePermissions(filePath: String)
