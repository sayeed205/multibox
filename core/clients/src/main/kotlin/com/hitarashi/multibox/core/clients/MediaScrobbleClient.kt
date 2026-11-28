package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.flow.StateFlow

enum class MediaTrackerProvider(val id: String, val displayName: String) {
    TRAKT("trakt", "Trakt"),
    ANILIST("anilist", "AniList")
}

sealed interface TrackerAuthState {
    data object Disconnected : TrackerAuthState
    data class Connected(
        val username: String,
        val avatarUrl: String? = null
    ) : TrackerAuthState
}

data class TrackerOAuthClientConfig(
    val clientId: String,
    val clientSecret: String = "",
    val redirectUri: String
)

/**
 * Provides the registered Trakt API v2 application Client ID used for both PKCE OAuth and
 * public metadata requests (`trakt-api-key`).
 */
fun interface TraktClientIdProvider {
    fun getClientId(): String
}

object MultiboxClientDefaults {
    const val TRAKT_REDIRECT_URI = "multibox://oauth/callback/trakt"
}

data class TrackerTokenBundle(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtEpochSec: Long? = null,
    val username: String? = null,
    val avatarUrl: String? = null
) {
    fun isExpired(nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
        val exp = expiresAtEpochSec ?: return false
        return nowEpochSec >= (exp - 60L)
    }
}

data class MediaScrobbleEvent(
    val type: VideoMediaType,
    val ids: MediaExternalIds,
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val progressPercent: Float = 100f,
    val watchedAtEpochSec: Long = System.currentTimeMillis() / 1000L,
    val isCompleted: Boolean = progressPercent >= 80f
)

data class RemoteWatchedEntry(
    val ids: MediaExternalIds,
    val type: VideoMediaType,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val watchedAtEpochSec: Long
)

/**
 * Persistence seam for tracker OAuth tokens & temporary PKCE verifiers.
 */
interface TrackerTokenStore {
    suspend fun loadToken(provider: MediaTrackerProvider): TrackerTokenBundle?
    suspend fun saveToken(provider: MediaTrackerProvider, bundle: TrackerTokenBundle)
    suspend fun clearToken(provider: MediaTrackerProvider)
    suspend fun savePkceVerifier(provider: MediaTrackerProvider, verifier: String)
    suspend fun consumePkceVerifier(provider: MediaTrackerProvider): String?
}

/**
 * Deep seam for authenticated media tracking / scrobbling adapters (`Trakt`, `AniList`).
 */
interface MediaScrobbleClient {
    val provider: MediaTrackerProvider
    val authState: StateFlow<TrackerAuthState>

    suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String
    suspend fun completeAuthorization(callbackUriOrCode: String, config: TrackerOAuthClientConfig): Result<TrackerAuthState>
    suspend fun logout(): Result<Unit>
    suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit>
    suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>>
}
