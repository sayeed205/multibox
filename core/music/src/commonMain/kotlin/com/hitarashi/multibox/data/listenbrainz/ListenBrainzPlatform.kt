package com.hitarashi.multibox.data.listenbrainz

data class ListenBrainzCredentials(
    val token: String? = null,
    val userName: String? = null,
    val authInvalid: Boolean = false,
    val serverUrl: String? = null
)

interface ListenBrainzCredentialStore {
    fun read(): ListenBrainzCredentials
    fun saveConnection(token: String, userName: String, serverUrl: String?)
    fun markAuthInvalid()
    fun clear()
}

interface ScrobbleFlushScheduler {
    fun scheduleFlush()
    fun scheduleFlushAfter(delaySeconds: Long)
}
