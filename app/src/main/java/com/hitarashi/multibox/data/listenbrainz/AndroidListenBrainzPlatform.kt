package com.hitarashi.multibox.data.listenbrainz

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import com.hitarashi.multibox.data.worker.ScrobbleFlushWorker
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
private data class EncryptedListenBrainzPayload(
    val token: String? = null,
    val userName: String? = null,
    val authInvalid: Boolean = false,
    val serverUrl: String? = null
)

class AndroidListenBrainzCredentialStore(
    context: Context
) : ListenBrainzCredentialStore {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    override fun read(): ListenBrainzCredentials {
        val encrypted = prefs.getString(KEY_PAYLOAD, null) ?: return ListenBrainzCredentials()
        return runCatching {
            val plaintext = decrypt(encrypted)
            val payload = json.decodeFromString<EncryptedListenBrainzPayload>(plaintext)
            ListenBrainzCredentials(
                token = payload.token,
                userName = payload.userName,
                authInvalid = payload.authInvalid,
                serverUrl = payload.serverUrl
            )
        }.getOrElse { error ->
            Timber.w(error, "$TAG: Failed to decrypt ListenBrainz credentials; clearing stale payload")
            clear()
            ListenBrainzCredentials()
        }
    }

    override fun saveConnection(token: String, userName: String, serverUrl: String?) {
        writePayload(
            EncryptedListenBrainzPayload(
                token = token,
                userName = userName,
                authInvalid = false,
                serverUrl = serverUrl
            )
        )
    }

    override fun markAuthInvalid() {
        val current = read()
        writePayload(
            EncryptedListenBrainzPayload(
                token = current.token,
                userName = current.userName,
                authInvalid = true,
                serverUrl = current.serverUrl
            )
        )
    }

    override fun clear() {
        prefs.edit { remove(KEY_PAYLOAD) }
    }

    private fun writePayload(payload: EncryptedListenBrainzPayload) {
        val serialized = json.encodeToString(EncryptedListenBrainzPayload.serializer(), payload)
        val encrypted = runCatching { encrypt(serialized) }.getOrNull()
        if (encrypted != null) {
            prefs.edit { putString(KEY_PAYLOAD, encrypted) }
        }
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        iv.copyInto(combined, destinationOffset = 1)
        ciphertext.copyInto(combined, destinationOffset = 1 + iv.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String {
        val combined = Base64.decode(encoded, Base64.NO_WRAP)
        val ivLength = combined[0].toInt() and 0xFF
        val iv = combined.copyOfRange(1, 1 + ivLength)
        val ciphertext = combined.copyOfRange(1 + ivLength, combined.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private companion object {
        private const val TAG = "ListenBrainzCreds"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "multibox_listenbrainz_aes_gcm_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "listenbrainz_prefs_v1"
        private const val KEY_PAYLOAD = "encrypted_payload"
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
