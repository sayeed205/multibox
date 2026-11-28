package com.hitarashi.multibox.data.listenbrainz

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import com.hitarashi.multibox.core.clients.ListenBrainzAccountState
import com.hitarashi.multibox.core.clients.ListenBrainzClient
import com.hitarashi.multibox.core.clients.ListenBrainzEndpoints
import com.hitarashi.multibox.core.clients.ListenBrainzListenPayload
import com.hitarashi.multibox.core.clients.ListenBrainzProfileStats
import com.hitarashi.multibox.core.clients.ListenBrainzSubmitResult
import com.hitarashi.multibox.core.clients.ListenBrainzTrackMetadata
import com.hitarashi.multibox.data.database.ListenBrainzDao
import com.hitarashi.multibox.data.database.ListenBrainzPendingListenEntity
import com.hitarashi.multibox.data.worker.ScrobbleFlushWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** Connecting failed because the entered server URL is not a usable http(s) URL. */
class InvalidServerUrlException : IllegalArgumentException("Invalid ListenBrainz server URL")

/**
 * Owns the ListenBrainz account (user token in EncryptedSharedPreferences), offline queue
 * management in [ListenBrainzDao], WorkManager flush scheduling, and delegates HTTP requests to
 * [ListenBrainzClient].
 *
 * Scrobbling is opt-in: with no stored token, every path here is a no-op.
 */
@Singleton
class ListenBrainzRepository @Inject constructor(
    private val client: ListenBrainzClient,
    private val listenBrainzDao: ListenBrainzDao,
    private val workManager: WorkManager,
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val TAG = "ListenBrainzRepo"
        private const val PREFS_NAME = "listenbrainz_prefs"
        private const val KEY_TOKEN = "token"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_AUTH_INVALID = "auth_invalid"
        private const val KEY_SERVER_URL = "server_url"

        private const val SUBMISSION_CLIENT = "Multibox"
        private const val MAX_QUEUE_SIZE = 3000
    }

    private val prefs: SharedPreferences = createCredentialPrefs()

    /** Serializes queue mutation against disconnect so consent revocation is a clean boundary. */
    private val queueMutex = Mutex()

    @Volatile
    private var cachedToken: String? = prefs.getString(KEY_TOKEN, null)

    private val _accountState = MutableStateFlow(
        ListenBrainzAccountState(
            isConnected = cachedToken != null,
            userName = prefs.getString(KEY_USER_NAME, null),
            needsReauth = prefs.getBoolean(KEY_AUTH_INVALID, false),
            serverUrl = prefs.getString(KEY_SERVER_URL, null)
        )
    )
    val accountState: StateFlow<ListenBrainzAccountState> = _accountState.asStateFlow()

    val pendingListenCount = listenBrainzDao.countFlow()

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            PREFS_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun createCredentialPrefs(): SharedPreferences = try {
        createEncryptedPrefs()
    } catch (e: Exception) {
        Timber.e(e, "$TAG: EncryptedSharedPreferences unreadable, deleting and recreating")
        context.deleteSharedPreferences(PREFS_NAME)
        try {
            createEncryptedPrefs()
        } catch (e2: Exception) {
            Timber.e(e2, "$TAG: Encrypted prefs unavailable, falling back to plain")
            context.getSharedPreferences("${PREFS_NAME}_plain", Context.MODE_PRIVATE)
        }
    }

    fun hasToken(): Boolean = cachedToken != null

    /**
     * True when a token is stored and not known to be invalid. Gate outbound requests on this;
     * [hasToken] alone only decides whether listens should still be collected into the queue.
     */
    fun isAuthorized(): Boolean = cachedToken != null && !_accountState.value.needsReauth

    /**
     * Inserts under the same lock [disconnect] takes, so a listen admitted before a disconnect
     * can never land in the queue after consent was revoked. Returns false when disconnected.
     */
    suspend fun enqueueListen(listen: ListenBrainzPendingListenEntity): Boolean {
        return queueMutex.withLock {
            if (cachedToken == null) return@withLock false
            listenBrainzDao.insert(listen)
            val overflow = listenBrainzDao.count() - MAX_QUEUE_SIZE
            if (overflow > 0) {
                listenBrainzDao.deleteOldest(overflow)
                Timber.w("ListenBrainz queue capped at %d, dropped %d oldest listens", MAX_QUEUE_SIZE, overflow)
            }
            true
        }
    }

    /**
     * Validates [token] against the chosen server and stores both on success.
     * A blank [serverUrl] means the official listenbrainz.org endpoint; anything else
     * must parse into an http(s) URL and may point at any ListenBrainz-compatible
     * server (self-hosted ListenBrainz, Maloja, ...). Returns the user name on success.
     */
    suspend fun connect(token: String, serverUrl: String? = null): Result<String> {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Empty token"))

        val trimmedUrl = serverUrl?.trim().orEmpty()
        val storedUrl = if (trimmedUrl.isEmpty()) {
            null
        } else {
            ListenBrainzEndpoints.parseBaseUrl(trimmedUrl)?.toString()
                ?: return Result.failure(InvalidServerUrlException())
        }

        val validationResult = client.validateToken(trimmed, storedUrl)
        return validationResult.onSuccess { userName ->
            prefs.edit {
                putString(KEY_TOKEN, trimmed)
                putString(KEY_USER_NAME, userName)
                putBoolean(KEY_AUTH_INVALID, false)
                if (storedUrl != null) {
                    putString(KEY_SERVER_URL, storedUrl)
                } else {
                    remove(KEY_SERVER_URL)
                }
            }
            cachedToken = trimmed
            _accountState.value = ListenBrainzAccountState(
                isConnected = true,
                userName = userName,
                needsReauth = false,
                serverUrl = storedUrl
            )
            scheduleFlush()
        }.onFailure { e ->
            Timber.e(e, "$TAG: Token validation failed")
        }
    }

    /** Clears the account and drops any queued listens — disconnecting revokes consent. */
    suspend fun disconnect() {
        queueMutex.withLock {
            prefs.edit {
                remove(KEY_TOKEN)
                remove(KEY_USER_NAME)
                remove(KEY_AUTH_INVALID)
                remove(KEY_SERVER_URL)
            }
            cachedToken = null
            _accountState.value = ListenBrainzAccountState()
            listenBrainzDao.clear()
        }
    }

    /**
     * Reads the connected account's public profile numbers. Returns null when the account has no
     * user name (Maloja replies without one) or the server exposes neither endpoint.
     */
    suspend fun fetchProfileStats(): ListenBrainzProfileStats? {
        val token = cachedToken ?: return null
        val userName = _accountState.value.userName?.takeIf { it.isNotBlank() } ?: return null
        return client.fetchProfileStats(token, userName, _accountState.value.serverUrl)
    }

    suspend fun submitListens(listens: List<ListenBrainzPendingListenEntity>): ListenBrainzSubmitResult {
        val token = cachedToken ?: return ListenBrainzSubmitResult.AuthFailed
        val payloads = listens.map { entity ->
            ListenBrainzListenPayload(
                listenedAtSec = entity.listenedAtMs / 1000L,
                trackMetadata = trackMetadata(
                    trackName = entity.trackName,
                    artistName = entity.artistName,
                    releaseName = entity.releaseName,
                    durationMs = entity.durationMs,
                    recordingMbid = entity.recordingMbid
                )
            )
        }
        return client.submitListens(token, payloads, _accountState.value.serverUrl).also { result ->
            if (result is ListenBrainzSubmitResult.AuthFailed) markAuthInvalid()
        }
    }

    suspend fun submitPlayingNow(
        trackName: String,
        artistName: String,
        releaseName: String?,
        durationMs: Long?,
        recordingMbid: String?
    ): ListenBrainzSubmitResult {
        val token = cachedToken ?: return ListenBrainzSubmitResult.AuthFailed
        val result = client.submitPlayingNow(
            token = token,
            track = trackMetadata(trackName, artistName, releaseName, durationMs, recordingMbid),
            serverUrl = _accountState.value.serverUrl
        )
        if (result is ListenBrainzSubmitResult.AuthFailed) markAuthInvalid()
        return result
    }

    private fun markAuthInvalid() {
        prefs.edit { putBoolean(KEY_AUTH_INVALID, true) }
        _accountState.value = _accountState.value.copy(needsReauth = true)
    }

    fun scheduleFlush() {
        workManager.enqueueUniqueWork(
            ScrobbleFlushWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            ScrobbleFlushWorker.request()
        )
    }

    /** Chains the next flush attempt no earlier than a server-directed retry window. */
    fun scheduleFlushAfter(delaySeconds: Long) {
        workManager.enqueueUniqueWork(
            ScrobbleFlushWorker.WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            ScrobbleFlushWorker.request(initialDelaySeconds = delaySeconds)
        )
    }

    private fun trackMetadata(
        trackName: String,
        artistName: String,
        releaseName: String?,
        durationMs: Long?,
        recordingMbid: String?
    ): ListenBrainzTrackMetadata = ListenBrainzTrackMetadata(
        artistName = artistName,
        trackName = trackName,
        releaseName = releaseName,
        durationMs = durationMs,
        recordingMbid = recordingMbid,
        mediaPlayer = SUBMISSION_CLIENT,
        submissionClient = SUBMISSION_CLIENT
    )
}
