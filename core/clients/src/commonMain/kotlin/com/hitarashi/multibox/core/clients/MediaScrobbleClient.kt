package com.hitarashi.multibox.core.clients

import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.hitarashi.multibox.core.model.media.VideoMediaType
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

enum class TrackerAuthMethod {
    BROWSER_OAUTH,
    DEVICE_CODE,
    PASSWORD,
    CREDENTIALS_OAUTH
}

enum class TrackerLibraryStatus(val wireValue: String, val displayLabel: String) {
    CURRENT("current", "Watching / Reading"),
    COMPLETED("completed", "Completed"),
    PAUSED("paused", "On Hold"),
    DROPPED("dropped", "Dropped"),
    PLANNED("planned", "Plan to Watch / Read"),
    REPEATING("repeating", "Rewatching / Rereading");

    companion object {
        fun fromWire(raw: String?): TrackerLibraryStatus? =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) }
    }
}

data class TrackerCapabilities(
    val supportsScrobble: Boolean = true,
    val supportsWatchedPush: Boolean = true,
    val supportsTwoWayWatchedPull: Boolean = true,
    val supportsWatchlistSync: Boolean = true,
    val supportsRatingSync: Boolean = true,
    val supportsPublicRatings: Boolean = false,
    val supportsDeviceCodeAuth: Boolean = false,
    val supportsBrowserOAuth: Boolean = true,
    val supportsPasswordAuth: Boolean = false,
    val supportsCredentialsOAuth: Boolean = false,
    val supportsVideo: Boolean = true,
    val supportsReadings: Boolean = false,
    val supportsReadingVolumePush: Boolean = false
) {
    val primaryAuthMethod: TrackerAuthMethod
        get() = when {
            supportsCredentialsOAuth -> TrackerAuthMethod.CREDENTIALS_OAUTH
            supportsPasswordAuth -> TrackerAuthMethod.PASSWORD
            supportsBrowserOAuth -> TrackerAuthMethod.BROWSER_OAUTH
            supportsDeviceCodeAuth -> TrackerAuthMethod.DEVICE_CODE
            else -> TrackerAuthMethod.BROWSER_OAUTH
        }
}

enum class MediaTrackerProvider(
    val id: String,
    val displayName: String,
    val websiteUrl: String,
    val capabilities: TrackerCapabilities
) {
    TRAKT(
        id = "trakt",
        displayName = "Trakt",
        websiteUrl = "https://trakt.tv",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = false,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = true,
            supportsVideo = true,
            supportsReadings = false
        )
    ),
    SIMKL(
        id = "simkl",
        displayName = "Simkl",
        websiteUrl = "https://simkl.com",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = true,
            supportsBrowserOAuth = true,
            supportsVideo = true,
            supportsReadings = false
        )
    ),
    MDBLIST(
        id = "mdblist",
        displayName = "MDBList",
        websiteUrl = "https://mdblist.com",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = true,
            supportsBrowserOAuth = true,
            supportsVideo = true,
            supportsReadings = false
        )
    ),
    ANILIST(
        id = "anilist",
        displayName = "AniList",
        websiteUrl = "https://anilist.co",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = true,
            supportsVideo = true,
            supportsReadings = true,
            supportsReadingVolumePush = true
        )
    ),
    MAL(
        id = "mal",
        displayName = "MyAnimeList",
        websiteUrl = "https://myanimelist.net",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = true,
            supportsVideo = true,
            supportsReadings = true,
            supportsReadingVolumePush = true
        )
    ),
    KITSU(
        id = "kitsu",
        displayName = "Kitsu",
        websiteUrl = "https://kitsu.app",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = false,
            supportsPasswordAuth = true,
            supportsVideo = true,
            supportsReadings = true,
            supportsReadingVolumePush = false
        )
    ),
    MANGAUPDATES(
        id = "mangaupdates",
        displayName = "MangaUpdates",
        websiteUrl = "https://www.mangaupdates.com",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = false,
            supportsPasswordAuth = true,
            supportsVideo = false,
            supportsReadings = true,
            supportsReadingVolumePush = true
        )
    ),
    SHIKIMORI(
        id = "shikimori",
        displayName = "Shikimori",
        websiteUrl = "https://shikimori.one",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = true,
            supportsVideo = true,
            supportsReadings = true,
            supportsReadingVolumePush = true
        )
    ),
    BANGUMI(
        id = "bangumi",
        displayName = "Bangumi",
        websiteUrl = "https://bgm.tv",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = true,
            supportsVideo = true,
            supportsReadings = true,
            supportsReadingVolumePush = true
        )
    ),
    MANGADEX(
        id = "mangadex",
        displayName = "MangaDex",
        websiteUrl = "https://mangadex.org",
        capabilities = TrackerCapabilities(
            supportsScrobble = true,
            supportsWatchedPush = true,
            supportsTwoWayWatchedPull = true,
            supportsWatchlistSync = true,
            supportsRatingSync = true,
            supportsPublicRatings = true,
            supportsDeviceCodeAuth = false,
            supportsBrowserOAuth = false,
            supportsPasswordAuth = false,
            supportsCredentialsOAuth = true,
            supportsVideo = false,
            supportsReadings = true,
            supportsReadingVolumePush = false
        )
    );

    companion object {
        fun fromId(id: String?): MediaTrackerProvider? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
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

data class TrackerPasswordCredentials(
    val username: String,
    val password: String,
    val clientId: String = "",
    val clientSecret: String = ""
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

/**
 * Provides the registered AniList OAuth Client ID.
 */
fun interface AniListClientIdProvider {
    fun getClientId(): String
}

/**
 * Provides the registered MyAnimeList v2 OAuth PKCE Client ID.
 */
fun interface MalClientIdProvider {
    fun getClientId(): String
}

data class ProviderOAuthCredentials(
    val clientId: String,
    val clientSecret: String
)

fun interface ShikimoriOAuthCredentialsProvider {
    fun getCredentials(): ProviderOAuthCredentials
}

fun interface BangumiOAuthCredentialsProvider {
    fun getCredentials(): ProviderOAuthCredentials
}

object MultiboxClientDefaults {
    const val TRAKT_REDIRECT_URI = "multibox://oauth/callback/trakt"
    const val SIMKL_REDIRECT_URI = "multibox://oauth/callback/simkl"
    const val MDBLIST_REDIRECT_URI = "multibox://oauth/callback/mdblist"
    const val ANILIST_REDIRECT_URI = "multibox://oauth/callback/anilist"
    const val MAL_REDIRECT_URI = "multibox://oauth/callback/mal"
    const val SHIKIMORI_REDIRECT_URI = "multibox://oauth/callback/shikimori"
    const val BANGUMI_REDIRECT_URI = "multibox://oauth/callback/bangumi"
}

@OptIn(ExperimentalTime::class)
data class TrackerTokenBundle(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtEpochSec: Long? = null,
    val username: String? = null,
    val avatarUrl: String? = null,
    val userId: String? = null,
    val clientId: String? = null,
    val clientSecret: String? = null
) {
    fun isExpired(nowEpochSec: Long = Clock.System.now().toEpochMilliseconds() / 1000L): Boolean {
        val exp = expiresAtEpochSec ?: return false
        return nowEpochSec >= (exp - 60L)
    }
}

@OptIn(ExperimentalTime::class)
data class MediaScrobbleEvent(
    val type: VideoMediaType,
    val ids: MediaExternalIds,
    val seasonNumber: Int = 0,
    val episodeNumber: Int = 0,
    val progressPercent: Float = 100f,
    val watchedAtEpochSec: Long = Clock.System.now().toEpochMilliseconds() / 1000L,
    val isCompleted: Boolean = progressPercent >= 80f,
    val isPaused: Boolean = false
)

@OptIn(ExperimentalTime::class)
data class ReadingScrobbleEvent(
    val type: ReadingMediaType,
    val ids: MediaExternalIds,
    val chapterNumber: Float,
    val volumeNumber: Int? = null,
    val progressPercent: Float = 100f,
    val readAtEpochSec: Long = Clock.System.now().toEpochMilliseconds() / 1000L,
    val isCompleted: Boolean = progressPercent >= 80f,
    val totalChapters: Int? = null
)

data class RemoteWatchedEntry(
    val ids: MediaExternalIds,
    val type: VideoMediaType,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val watchedAtEpochSec: Long
)

data class RemoteReadEntry(
    val ids: MediaExternalIds,
    val type: ReadingMediaType,
    val chaptersRead: Float,
    val volumesRead: Int? = null,
    val status: TrackerLibraryStatus = TrackerLibraryStatus.CURRENT,
    val scoreOutOfTen: Int? = null,
    val updatedAtEpochSec: Long = 0L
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
 * Deep seam for authenticated media tracking / scrobbling adapters across Video (`Trakt`, `Simkl`,
 * `MDBList`, `AniList`, `MyAnimeList`, `Kitsu`, `Shikimori`, `Bangumi`) and Readings (`AniList`,
 * `MyAnimeList`, `Kitsu`, `MangaUpdates`, `Shikimori`, `Bangumi`, `MangaDex`).
 */
interface MediaScrobbleClient {
    val provider: MediaTrackerProvider
    val authState: StateFlow<TrackerAuthState>

    suspend fun createAuthorizeUrl(config: TrackerOAuthClientConfig): String
    suspend fun completeAuthorization(callbackUriOrCode: String, config: TrackerOAuthClientConfig): Result<TrackerAuthState>

    suspend fun signInWithPassword(credentials: TrackerPasswordCredentials): Result<TrackerAuthState> =
        Result.failure(UnsupportedOperationException("${provider.displayName} does not support credential sign-in."))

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

    suspend fun scrobbleReading(event: ReadingScrobbleEvent): Result<Unit> = Result.success(Unit)

    suspend fun pullReadingHistory(): Result<List<RemoteReadEntry>> = Result.success(emptyList())

    suspend fun pushReadingHistory(entries: List<RemoteReadEntry>): Result<Int> = Result.success(0)

    suspend fun syncReadingPlan(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        planned: Boolean
    ): Result<Unit> = Result.success(Unit)

    suspend fun pushReadingRating(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        ratingOutOfTen: Int?
    ): Result<Unit> = Result.success(Unit)

    suspend fun fetchPublicRatings(
        type: VideoMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> = emptyList()

    suspend fun fetchPublicReadingRatings(
        type: ReadingMediaType,
        ids: MediaExternalIds
    ): List<MediaProviderRating> = emptyList()
}
