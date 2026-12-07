package com.hitarashi.multibox.core.model.telegram

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale

/**
 * TDLib-agnostic authentication states surfaced to onboarding, settings, and offline guards.
 */
sealed interface TelegramAuthState {
    data object Initializing : TelegramAuthState

    /**
     * Build-time TG_API_ID / TG_API_HASH were omitted and no runtime override has been saved yet.
     */
    data class WaitingForApiCredentials(val message: String? = null) : TelegramAuthState

    data object WaitingForPhoneNumber : TelegramAuthState

    data class WaitingForCode(
        val codeHint: String? = null,
        val deliveryLabel: String? = null,
        val phoneNumber: String? = null,
        val codeLength: Int = 5,
        val timeoutSeconds: Int = 0
    ) : TelegramAuthState

    data class WaitingForPassword(
        val passwordHint: String = "",
        val hasRecoveryEmail: Boolean = false
    ) : TelegramAuthState

    data object Ready : TelegramAuthState

    data object LoggingOut : TelegramAuthState

    data object Closed : TelegramAuthState
}

/**
 * API credentials used to initialize TDLib Parameters when build-time keys are absent or overridden.
 */
data class TelegramApiCredentials(
    val apiId: Int,
    val apiHash: String
) {
    val isValid: Boolean
        get() = apiId > 0 && apiHash.isNotBlank()
}

/**
 * Authenticated Telegram account summary for display on Setup and Settings screens.
 */
data class TelegramSessionUser(
    val id: Long,
    val firstName: String,
    val lastName: String,
    val username: String?,
    val phoneNumber: String?,
    val avatarPath: String? = null
) {
    val displayName: String
        get() = listOf(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { username?.let { "@$it" } ?: phoneNumber ?: "Telegram User" }
}

/**
 * Deep seam hiding TDLib initialization, state machine updates, and session auth from feature UI.
 */
interface TelegramAuthGateway {
    val authState: StateFlow<TelegramAuthState>
    val currentUser: StateFlow<TelegramSessionUser?>
    val authErrors: SharedFlow<String>
    val hasBuildCredentials: Boolean

    suspend fun ensureInitialized(overrideCredentials: TelegramApiCredentials? = null)
    suspend fun saveRuntimeCredentials(credentials: TelegramApiCredentials): Result<Unit>
    suspend fun sendPhoneNumber(phoneNumber: String): Result<Unit>
    suspend fun checkAuthenticationCode(code: String): Result<Unit>
    suspend fun resendAuthenticationCode(): Result<Unit> =
        Result.failure(UnsupportedOperationException("Resending code is unavailable."))
    suspend fun checkAuthenticationPassword(password: String): Result<Unit>
    suspend fun logout(): Result<Unit>
    suspend fun fetchUserAvatarPath(userId: Long): String? = null
}

data class TelegramChatSummary(
    val chatId: Long,
    val title: String,
    val isChannel: Boolean
)

data class TelegramCatalogAudioMessage(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val uniqueFileId: String,
    val fileName: String,
    val mimeType: String?,
    val fileSizeBytes: Long,
    val durationSec: Int,
    val caption: String,
    val dateEpochSec: Long
)

@Serializable
enum class TelegramChannelPurpose(val wireValue: String, val displayLabel: String) {
    MUSIC("music", "Music"),
    VIDEO("video", "Video"),
    AUDIO("audio", "Audio"),
    SUBTITLE("subtitle", "Subtitles"),
    MOVIE_VIDEO("movie_video", "Movie Video"),
    MOVIE_AUDIO("movie_audio", "Movie Audio"),
    MOVIE_SUBTITLE("movie_subtitle", "Movie Subtitles"),
    SHOW_VIDEO("show_video", "Show Video"),
    SHOW_AUDIO("show_audio", "Show Audio"),
    SHOW_SUBTITLE("show_subtitle", "Show Subtitles"),
    ANIME_VIDEO("anime_video", "Anime Video"),
    ANIME_AUDIO("anime_audio", "Anime Audio"),
    ANIME_SUBTITLE("anime_subtitle", "Anime Subtitles"),
    READINGS("readings", "Readings");

    val isMusicCatalog: Boolean
        get() = this == MUSIC

    val isVideoMediaCatalog: Boolean
        get() = this != MUSIC && this != READINGS

    val notificationPrefix: String
        get() = when (this) {
            MUSIC -> "New music in"
            READINGS -> "New reading in"
            VIDEO, MOVIE_VIDEO, SHOW_VIDEO, ANIME_VIDEO -> "New video in"
            AUDIO, MOVIE_AUDIO, SHOW_AUDIO, ANIME_AUDIO -> "New audio track in"
            SUBTITLE, MOVIE_SUBTITLE, SHOW_SUBTITLE, ANIME_SUBTITLE -> "New subtitle in"
        }

    companion object {
        fun fromWire(raw: String?): TelegramChannelPurpose? =
            when (raw?.trim()?.lowercase(Locale.ROOT)) {
                "music" -> MUSIC
                "video", "videos" -> VIDEO
                "audio", "audios" -> AUDIO
                "subtitle", "subtitles", "sub", "subs" -> SUBTITLE
                "movie_video", "movies_video" -> MOVIE_VIDEO
                "movie_audio", "movies_audio" -> MOVIE_AUDIO
                "movie_subtitle", "movie_subtitles", "movie_sub", "movie_subs", "movies_subtitle" -> MOVIE_SUBTITLE
                "show_video", "shows_video" -> SHOW_VIDEO
                "show_audio", "shows_audio" -> SHOW_AUDIO
                "show_subtitle", "show_subtitles", "show_sub", "show_subs", "shows_subtitle" -> SHOW_SUBTITLE
                "anime_video" -> ANIME_VIDEO
                "anime_audio" -> ANIME_AUDIO
                "anime_subtitle", "anime_subtitles", "anime_sub", "anime_subs" -> ANIME_SUBTITLE
                "readings", "reading", "manga", "manhwa", "manhua", "webtoon", "novel", "light_novel" -> READINGS
                else -> null
            }
    }
}

data class TelegramCatalogMediaMessage(
    val chatId: Long,
    val messageId: Long,
    val fileId: Int,
    val uniqueFileId: String,
    val fileName: String,
    val mimeType: String?,
    val fileSizeBytes: Long,
    val durationSec: Int,
    val width: Int = 0,
    val height: Int = 0,
    val thumbnailFileId: Int? = null,
    val thumbnailWidth: Int = 0,
    val thumbnailHeight: Int = 0,
    val caption: String,
    val dateEpochSec: Long
)

data class TelegramMediaScanResult(
    val messages: List<TelegramCatalogMediaMessage>,
    val reachedHistoryEnd: Boolean,
    val oldestScannedMessageId: Long? = null
)

@Serializable
data class TelegramBotSummary(
    val botUserId: Long,
    val chatId: Long? = null,
    val title: String,
    val username: String? = null
)

@Serializable
data class TelegramAssignedChannel(
    val chatId: Long,
    val purpose: TelegramChannelPurpose,
    val title: String
)

data class TelegramIncomingChannelMessage(
    val chatId: Long,
    val messageId: Long,
    val previewText: String,
    val rawCaption: String? = null,
    val fileName: String? = null,
    val audioMessage: TelegramCatalogAudioMessage? = null,
    val mediaMessage: TelegramCatalogMediaMessage? = null
)

/**
 * Live mutation observed from TDLib for an existing channel post (caption/content edit or
 * permanent server-side deletion).
 */
sealed interface TelegramChannelMutation {
    val chatId: Long

    data class Deleted(
        override val chatId: Long,
        val messageIds: List<Long>
    ) : TelegramChannelMutation

    data class Edited(
        override val chatId: Long,
        val messageId: Long,
        val audioMessage: TelegramCatalogAudioMessage?,
        val mediaMessage: TelegramCatalogMediaMessage? = null
    ) : TelegramChannelMutation
}

data class TelegramAudioScanResult(
    val messages: List<TelegramCatalogAudioMessage>,
    val reachedHistoryEnd: Boolean,
    val oldestScannedMessageId: Long? = messages.minOfOrNull { it.messageId }
)

data class TelegramFileStreamState(
    val fileId: Int,
    val totalSize: Long,
    val localPath: String?,
    val downloadOffset: Long,
    val downloadedPrefixSize: Long,
    val isDownloadingCompleted: Boolean
) {
    fun availableBytesFrom(position: Long): Long {
        if (localPath.isNullOrBlank()) return 0L
        if (isDownloadingCompleted) {
            return if (totalSize > 0L) (totalSize - position).coerceAtLeast(0L) else Long.MAX_VALUE
        }
        if (downloadedPrefixSize <= 0L) return 0L
        val prefixEnd = downloadOffset + downloadedPrefixSize
        return if (position in downloadOffset until prefixEnd) {
            (prefixEnd - position).coerceAtLeast(0L)
        } else {
            0L
        }
    }
}

sealed interface BotHandshakeOutcome {
    data class Connected(
        val bot: TelegramBotSummary,
        val channels: List<TelegramAssignedChannel>,
        val joinedCount: Int,
        val folderUpdated: Boolean,
        val mutedCount: Int,
        val folderWarning: String? = null
    ) : BotHandshakeOutcome

    data class Unauthorized(
        val bot: TelegramBotSummary,
        val message: String,
        val userId: Long? = null,
        val username: String? = null
    ) : BotHandshakeOutcome

    data class EmptyChannels(
        val bot: TelegramBotSummary,
        val message: String
    ) : BotHandshakeOutcome

    data class TimedOut(
        val bot: TelegramBotSummary,
        val message: String
    ) : BotHandshakeOutcome
}

data class ParsedBotConnectReply(
    val channels: List<TelegramAssignedChannel>,
    val inviteLinks: List<String>,
    val isUnauthorized: Boolean,
    val isEmptyChannels: Boolean
)

object BotHandshakeConfigParser {
    private val lenientJson = Json { isLenient = true; ignoreUnknownKeys = true }
    private val inviteRegex = Regex("https?://(?:t\\.me|telegram\\.me)/\\+[A-Za-z0-9_-]+")
    private const val CONFIG_MARKER = "MULTIBOX_CONFIG:"

    fun parseReply(text: String): ParsedBotConnectReply? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null

        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower.contains("access denied") || lower.contains("no admin is set yet")) {
            return ParsedBotConnectReply(
                channels = emptyList(),
                inviteLinks = emptyList(),
                isUnauthorized = true,
                isEmptyChannels = false
            )
        }

        if (lower.contains("no channels are registered") || lower.contains("not configured any media channels")) {
            return ParsedBotConnectReply(
                channels = emptyList(),
                inviteLinks = emptyList(),
                isUnauthorized = false,
                isEmptyChannels = true
            )
        }

        val markerIdx = trimmed.indexOf(CONFIG_MARKER)
        if (markerIdx < 0) return null

        val afterMarker = trimmed.substring(markerIdx + CONFIG_MARKER.length).trim()
        val braceStart = afterMarker.indexOf('{')
        val braceEnd = afterMarker.lastIndexOf('}')
        if (braceStart < 0 || braceEnd <= braceStart) return null

        val jsonCandidate = afterMarker.substring(braceStart, braceEnd + 1)
        val root = runCatching { lenientJson.parseToJsonElement(jsonCandidate) as? JsonObject }
            .getOrNull() ?: return null

        val channelsArr = root["channels"] as? JsonArray ?: return null
        val channels = channelsArr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
            val purpose = TelegramChannelPurpose.fromWire(obj["purpose"]?.jsonPrimitive?.contentOrNull)
                ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { "${purpose.displayLabel} Channel" }
            TelegramAssignedChannel(chatId = id, purpose = purpose, title = title)
        }

        val links = inviteRegex.findAll(trimmed).map { it.value }.distinct().toList()
        return ParsedBotConnectReply(
            channels = channels,
            inviteLinks = links,
            isUnauthorized = false,
            isEmptyChannels = channels.isEmpty()
        )
    }
}

interface TelegramMediaCatalogGateway {
    val incomingNewMessages: Flow<TelegramIncomingChannelMessage>
        get() = emptyFlow()

    val channelMutations: Flow<TelegramChannelMutation>
        get() = emptyFlow()

    val fileStreamUpdates: Flow<TelegramFileStreamState>
        get() = emptyFlow()

    suspend fun listChats(limit: Int = 50): Result<List<TelegramChatSummary>>
    suspend fun scanChatAudioMessages(chatId: Long, maxMessages: Int = 200): Result<List<TelegramCatalogAudioMessage>>

    suspend fun scanChatAudioHistory(chatId: Long, maxMessages: Int = 2_000): Result<TelegramAudioScanResult> =
        scanChatAudioMessages(chatId, maxMessages).map { messages ->
            TelegramAudioScanResult(
                messages = messages,
                reachedHistoryEnd = messages.size < maxMessages
            )
        }

    suspend fun scanChatAudioSince(
        chatId: Long,
        afterMessageId: Long,
        maxMessages: Int = 200
    ): Result<TelegramAudioScanResult> =
        scanChatAudioHistory(chatId, maxMessages).map { scan ->
            val newer = scan.messages.filter { it.messageId > afterMessageId }
            scan.copy(messages = newer)
        }

    suspend fun scanChatMediaHistory(chatId: Long, maxMessages: Int = 2_000): Result<TelegramMediaScanResult> =
        Result.success(TelegramMediaScanResult(messages = emptyList(), reachedHistoryEnd = true))

    suspend fun scanChatMediaSince(
        chatId: Long,
        afterMessageId: Long,
        maxMessages: Int = 200
    ): Result<TelegramMediaScanResult> =
        scanChatMediaHistory(chatId, maxMessages).map { scan ->
            val newer = scan.messages.filter { it.messageId > afterMessageId }
            scan.copy(messages = newer)
        }

    suspend fun listKnownBots(limit: Int = 60): Result<List<TelegramBotSummary>> = Result.success(emptyList())

    suspend fun searchBotByUsername(username: String): Result<TelegramBotSummary> =
        Result.failure(UnsupportedOperationException("Bot search is unavailable."))

    suspend fun connectBot(bot: TelegramBotSummary): Result<BotHandshakeOutcome> =
        Result.failure(UnsupportedOperationException("Bot handshake is unavailable."))

    suspend fun warmChats(chatIds: List<Long>) {}

    suspend fun fetchRecentIncomingTexts(chatId: Long, limit: Int = 10): List<Pair<Long, String>> =
        emptyList()

    suspend fun deleteChatMessages(chatId: Long, messageIds: LongArray): Boolean = false

    suspend fun ensureLocalFile(
        fileId: Int,
        chatId: Long? = null,
        messageId: Long? = null
    ): Result<String> = Result.failure(UnsupportedOperationException("File download is unavailable."))

    suspend fun downloadMessageThumbnail(
        chatId: Long,
        messageId: Long,
        fileId: Int
    ): String? = null

    suspend fun resolvePlayableFileId(
        fileId: Int,
        chatId: Long? = null,
        messageId: Long? = null
    ): Result<Int> = Result.success(fileId)

    suspend fun requestFileStream(
        fileId: Int,
        offset: Long
    ): Result<TelegramFileStreamState> =
        Result.failure(UnsupportedOperationException("Progressive file streaming is unavailable."))

    suspend fun cancelFileDownload(fileId: Int): Boolean = false

    suspend fun addProfileAudio(fileId: Int): Result<Unit> =
        Result.failure(UnsupportedOperationException("Telegram profile audio is unavailable."))

    suspend fun removeProfileAudio(fileId: Int): Result<Unit> =
        Result.failure(UnsupportedOperationException("Telegram profile audio is unavailable."))

    suspend fun awaitFileBytes(
        fileId: Int,
        position: Long,
        timeoutMs: Long = 20_000L
    ): Result<TelegramFileStreamState> =
        Result.failure(UnsupportedOperationException("Progressive file streaming is unavailable."))
}
