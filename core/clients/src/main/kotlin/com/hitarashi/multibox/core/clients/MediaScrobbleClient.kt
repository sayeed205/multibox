package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.flow.StateFlow

data class TrackerCapabilities(
    val supportsScrobble: Boolean = true,
    val supportsWatchedPush: Boolean = true,
    val supportsTwoWayWatchedPull: Boolean = true,
    val supportsWatchlistSync: Boolean = true,
    val supportsRatingSync: Boolean = true,
    val supportsPublicRatings: Boolean = false,
    val supportsDeviceCodeAuth: Boolean = false,
    val supportsBrowserOAuth: Boolean = true
)

enum class MediaTrackerProvider(
    val id: String,
    val displayName: String,
    val capabilities: TrackerCapabilities
) {
    TRAKT(
        id = "trakt",
        displayName = "Trakt",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = false,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = true
        )
    ),
    SIMKL(
        id = "simkl",
        displayName = "Simkl",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = true,
            supportsBrowserOAuth = true
        )
    ),
    MDBLIST(
        id = "mdblist",
        displayName = "MDBList",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = true,
            supportsBrowserOAuth = true
        )
    ),
    ANILIST(
        id = "anilist",
        displayName = "AniList",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = false,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = true
        )
    )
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

data class TrackerDeviceCodeSession(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val verificationUriComplete: String? = null,
    val intervalSeconds: Int = 5,
    val expiresInSeconds: Int = 900
)

sealed interface TrackerDevicePollResult {
    data class Connected(val state: TrackerAuthState) : TrackerDevicePollResult
    data object Pending : TrackerDevicePollResult
    data object SlowDown : TrackerDevicePollResult
    data object Expired : TrackerDevicePollResult
    data class Failed(val message: String) : TrackerDevicePollResult
}

/**
 * Provides the registered Trakt API v2 application Client ID used for both PKCE OAuth and
 * public metadata requests (`trakt-api-key`).
 */
fun interface TraktClientIdProvider {
    fun getClientId(): String
}

/**
 * Provides the registered Simkl Auth V2 application Client ID (`simkl-api-key`).
 */
fun interface SimklClientIdProvider {
    fun getClientId(): String
}

/**
 * Provides the registered MDBList OAuth Device Code Client ID.
 */
fun interface MdblistClientIdProvider {
    fun getClientId(): String
}

object MultiboxClientDefaults {
    const val TRAKT_REDIRECT_URI = "multibox://oauth/callback/trakt"
    const val SIMKL_REDIRECT_URI = "multibox://oauth/callback/simkl"
    const val MDBLIST_REDIRECT_URI = "multibox://oauth/callback/mdblist"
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
    val isCompleted: Boolean = progressPercent >= 80f,
    val isPaused: Boolean = false
)

data class RemoteWatchedEntry(
    val ids: MediaExternalIds,
    val type: VideoMediaType,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val watchedAtEpochSec: Long
)

data class RemoteWatchlistEntry(
    val ids: MediaExternalIds,
    val type: VideoMediaType,
    val addedAtEpochSec: Long = 0L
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
 * Deep seam for authenticated media tracking / scrobbling adapters (`Trakt`, `Simkl`, `MDBList`, `AniList`).
 */
interface MediaScrobbleClient {
    val provider: MediaTrackerProvider
    val authState: StateFlow<TrackerAuthState>

    suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String
    suspend fun completeAuthorization(callbackUriOrCode: String, config: TrackerOAuthClientConfig): Result<TrackerAuthState>

    suspend fun startDeviceAuthorization(config: TrackerOAuthClientConfig): Result<TrackerDeviceCodeSession> =
        Result.failure(UnsupportedOperationException("${provider.displayName} does not support device-code auth."))

    suspend fun pollDeviceAuthorization(
        session: TrackerDeviceCodeSession,
        config: TrackerOAuthClientConfig
    ): TrackerDevicePollResult = TrackerDevicePollResult.Failed("${provider.displayName} does not support device-code auth.")

    suspend fun logout(): Result<Unit>
    suspend fun scrobble(event: MediaScrobbleEvent): Result<Unit>
    suspend fun pullWatchedHistory(): Result<List<RemoteWatchedEntry>>

    suspend fun pushWatchedHistory(entries: List<RemoteWatchedEntry>): Result<Int> = Result.success(0)

    suspend fun pullWatchlist(): Result<List<RemoteWatchlistEntry>> = Result.success(emptyList())

    suspend fun syncWatchlistItem(
        type: VideoMediaType,
        ids: MediaExternalIds,
        inWatchlist: Boolean
    ): Result<Unit> = Result.success(Unit)

    suspend fun pushRating(
        type: VideoMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = Result.success(Unit)

    suspend fun fetchPublicRatings(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> = emptyList()
}
