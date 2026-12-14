package com.hitarashi.multibox.data.listenbrainz

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import com.hitarashi.multibox.data.worker.ScrobbleFlushWorker
import timber.log.Timber

class AndroidListenBrainzCredentialStore(
    private val context: Context
) : ListenBrainzCredentialStore {

    private val prefs: SharedPreferences = createCredentialPrefs()

    override fun read(): ListenBrainzCredentials = ListenBrainzCredentials(
        token = prefs.getString(KEY_TOKEN, null),
        userName = prefs.getString(KEY_USER_NAME, null),
        authInvalid = prefs.getBoolean(KEY_AUTH_INVALID, false),
        serverUrl = prefs.getString(KEY_SERVER_URL, null)
    )

    override fun saveConnection(token: String, userName: String, serverUrl: String?) {
        prefs.edit {
            putString(KEY_TOKEN, token)
            putString(KEY_USER_NAME, userName)
            putBoolean(KEY_AUTH_INVALID, false)
            if (serverUrl != null) {
                putString(KEY_SERVER_URL, serverUrl)
            } else {
                remove(KEY_SERVER_URL)
            }
        }
    }

    override fun markAuthInvalid() {
        prefs.edit { putBoolean(KEY_AUTH_INVALID, true) }
    }

    override fun clear() {
        prefs.edit {
            remove(KEY_TOKEN)
            remove(KEY_USER_NAME)
            remove(KEY_AUTH_INVALID)
            remove(KEY_SERVER_URL)
        }
    }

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

    private companion object {
        private const val TAG = "ListenBrainzCreds"
        private const val PREFS_NAME = "listenbrainz_prefs"
        private const val KEY_TOKEN = "token"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_AUTH_INVALID = "auth_invalid"
        private const val KEY_SERVER_URL = "server_url"
    }
}

class WorkManagerScrobbleFlushScheduler(
    private val workManager: WorkManager
) : ScrobbleFlushScheduler {

    override fun scheduleFlush() {
        workManager.enqueueUniqueWork(
            ScrobbleFlushWorker.WORK_NAME,
            ExistingWorkPolicy.KEEP,
            ScrobbleFlushWorker.request()
        )
    }

    override fun scheduleFlushAfter(delaySeconds: Long) {
        workManager.enqueueUniqueWork(
            ScrobbleFlushWorker.WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            ScrobbleFlushWorker.request(initialDelaySeconds = delaySeconds)
        )
    }
}
