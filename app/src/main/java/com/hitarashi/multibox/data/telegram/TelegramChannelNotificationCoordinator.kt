package com.hitarashi.multibox.data.telegram

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.hitarashi.multibox.MainActivity
import com.hitarashi.multibox.MainActivityIntentContract
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramAuthState
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

private sealed interface TelegramCoordinatorEvent {
    data class ChannelPost(
        val channel: TelegramAssignedChannel,
        val message: TelegramIncomingChannelMessage
    ) : TelegramCoordinatorEvent

    data class BotSyncSignal(
        val bot: TelegramBotSummary,
        val messageId: Long
    ) : TelegramCoordinatorEvent

    data class ChannelMutation(
        val mutation: TelegramChannelMutation
    ) : TelegramCoordinatorEvent
}

internal data class RichChannelNotificationSpec(
    val title: String,
    val subText: String?,
    val body: String,
    val largeIconUrl: String? = null,
    val bigPictureUrl: String? = null,
    val titleKey: String? = null,
    val episodeKey: String? = null,
    val isMovie: Boolean = false,
    val songId: String? = null,
    val albumId: Long? = null
)

/**
 * Watches TDLib `UpdateNewMessage` events for private channels assigned to Multibox and the
 * Multibox bot DM (`MULTIBOX_SYNC_NEEDED`). Because assigned channels are muted in Telegram,
 * Multibox surfaces clean local notifications and keeps both synced channels and the main music
 * library up to date automatically.
 */
@Singleton
class TelegramChannelNotificationCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val telegramAuthGateway: TelegramAuthGateway,
    private val telegramGateway: TelegramMediaCatalogGateway,
    private val tokenStore: AppleMusicTokenStore,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val videoCatalogRepository: VideoCatalogRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val imageLoader: ImageLoader
) {
    private var started = false
    @Volatile
    private var isAppInForeground = false
    @Volatile
    private var desiredMonitorChannelCount = 0
    private val botSyncMutex = Mutex()
    private val videoSyncStateMutex = Mutex()
    private var inFlightVideoSync: CompletableDeferred<Unit>? = null
    private val musicSyncStateMutex = Mutex()
    private val inFlightMusicSyncs = mutableMapOf<Long, CompletableDeferred<Unit>>()
    private val debounceMutex = Mutex()
    private var debouncedVideoSyncJob: Job? = null
    private val debouncedMusicSyncJobs = mutableMapOf<Long, Job>()

    fun onAppForeground() {
        isAppInForeground = true
        val count = desiredMonitorChannelCount
        if (count > 0 && !TelegramChannelMonitorService.isRunning) {
            TelegramChannelMonitorService.start(context, count)
        }
    }

    fun onAppBackground() {
        isAppInForeground = false
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true

        scope.launch {
            combine(
                tokenStore.observeBotBinding(),
                userPreferencesRepository.telegramBackgroundMonitorEnabledFlow
            ) { binding, enabled ->
                val count = binding?.channels?.size ?: 0
                if (enabled && count > 0) count else 0
            }
                .distinctUntilChanged()
                .collect { activeChannelCount ->
                    desiredMonitorChannelCount = activeChannelCount
                    if (activeChannelCount > 0) {
                        TelegramChannelMonitorService.start(context, activeChannelCount)
                    } else {
                        TelegramChannelMonitorService.stop(context)
                    }
                }
        }

        scope.launch {
            runCatching { appleCatalogRepository.refreshMusicLibraryProjection() }
                .onFailure { err -> Timber.w(err, "Initial Telegram library projection failed") }

            tokenStore.observeBotBinding()
                .distinctUntilChanged()
                .flatMapLatest { binding ->
                    if (binding == null) {
                        emptyFlow()
                    } else {
                        runCatching { telegramAuthGateway.ensureInitialized() }
                            .onFailure { err -> Timber.w(err, "Failed initializing TDLib for channel notifications") }
                        telegramAuthGateway.authState
                            .map { it is TelegramAuthState.Ready }
                            .distinctUntilChanged()
                            .flatMapLatest { isReady ->
                                if (!isReady) {
                                    emptyFlow()
                                } else {
                                    val chatIds = (binding.channels.map { it.chatId } + listOfNotNull(binding.bot.chatId))
                                        .distinct()
                                    telegramGateway.warmChats(chatIds)

                                    binding.bot.chatId?.let { botChatId ->
                                        val pendingSignalIds = telegramGateway.fetchRecentIncomingTexts(botChatId, 10)
                                            .filter { (_, text) -> text.startsWith(SYNC_NEEDED_SIGNAL) }
                                            .map { it.first }
                                            .toLongArray()
                                        if (pendingSignalIds.isNotEmpty()) {
                                            reconcileBotChannels(binding.bot, pendingSignalIds)
                                        }
                                    }

                                    val byChatId = binding.channels.associateBy { it.chatId }
                                    val musicChatIds = binding.channels
                                        .filter { it.purpose == TelegramChannelPurpose.MUSIC }
                                        .mapTo(HashSet()) { it.chatId }
                                    val videoMediaChatIds = binding.channels
                                        .filter { it.purpose.isVideoMediaCatalog }
                                        .mapTo(HashSet()) { it.chatId }
                                    val botChatId = binding.bot.chatId
                                    merge(
                                        telegramGateway.incomingNewMessages.mapNotNull { msg ->
                                            if (botChatId != null &&
                                                msg.chatId == botChatId &&
                                                msg.previewText.startsWith(SYNC_NEEDED_SIGNAL)
                                            ) {
                                                TelegramCoordinatorEvent.BotSyncSignal(binding.bot, msg.messageId)
                                            } else {
                                                val channel = byChatId[msg.chatId] ?: return@mapNotNull null
                                                TelegramCoordinatorEvent.ChannelPost(channel, msg)
                                            }
                                        },
                                        telegramGateway.channelMutations.mapNotNull { mutation ->
                                            if (mutation.chatId in musicChatIds || mutation.chatId in videoMediaChatIds) {
                                                TelegramCoordinatorEvent.ChannelMutation(mutation)
                                            } else {
                                                null
                                            }
                                        }
                                    )
                                }
                            }
                    }
                }
                .collect { event ->
                    when (event) {
                        is TelegramCoordinatorEvent.BotSyncSignal -> {
                            scope.launch {
                                reconcileBotChannels(event.bot, longArrayOf(event.messageId))
                            }
                        }
                        is TelegramCoordinatorEvent.ChannelPost -> {
                            scope.launch {
                                handleIncomingChannelPost(scope, event.channel, event.message)
                            }
                        }
                        is TelegramCoordinatorEvent.ChannelMutation -> {
                            val chatId = event.mutation.chatId
                            val bindingChannels = tokenStore.observeBotBinding().first()?.channels.orEmpty()
                            val purpose = bindingChannels.firstOrNull { it.chatId == chatId }?.purpose
                            runCatching {
                                when {
                                    purpose == TelegramChannelPurpose.MUSIC ->
                                        appleCatalogRepository.applyChannelMutation(event.mutation)
                                    purpose?.isVideoMediaCatalog == true ->
                                        videoCatalogRepository.applyChannelMutation(event.mutation)
                                }
                            }.onFailure { err ->
                                Timber.w(err, "Failed reconciling channel mutation")
                            }
                        }
                    }
                }
        }
    }

    private suspend fun handleIncomingChannelPost(
        scope: CoroutineScope,
        channel: TelegramAssignedChannel,
        msg: TelegramIncomingChannelMessage
    ) {
        Timber.d(
            "Telegram channel post: chat=%d msg=%d purpose=%s preview=%s",
            channel.chatId,
            msg.messageId,
            channel.purpose,
            msg.previewText
        )
        if (isAppInForeground) {
            Timber.d(
                "Suppressing upload notification while app is in foreground (chat=%d msg=%d)",
                channel.chatId,
                msg.messageId
            )
            scheduleCatalogSync(scope, channel)
            return
        }

        // Resolve locally from Room first so upload alerts fire instantaneously even during bursts.
        var spec = buildRichNotificationSpec(channel, msg)
        var syncedForMiss = false
        if (channel.purpose == TelegramChannelPurpose.MUSIC &&
            spec.songId.isNullOrBlank() &&
            spec.albumId == null
        ) {
            syncedForMiss = withTimeoutOrNull(COLD_MISS_SYNC_TIMEOUT_MS) {
                syncMusicChat(channel.chatId, channel.title)
                true
            } ?: false
            if (syncedForMiss) {
                spec = buildRichNotificationSpec(channel, msg)
            }
        } else if (channel.purpose.isVideoMediaCatalog && spec.titleKey.isNullOrBlank()) {
            syncedForMiss = withTimeoutOrNull(COLD_MISS_SYNC_TIMEOUT_MS) {
                syncVideoCatalog()
                true
            } ?: false
            if (syncedForMiss) {
                spec = buildRichNotificationSpec(channel, msg)
            }
        }

        val largeIcon = loadNotificationBitmap(spec.largeIconUrl)
        val bigPicture = if (spec.bigPictureUrl != null && spec.bigPictureUrl == spec.largeIconUrl) {
            largeIcon
        } else {
            loadNotificationBitmap(spec.bigPictureUrl) ?: largeIcon
        }
        postNotification(
            spec = spec,
            largeIcon = largeIcon,
            bigPicture = bigPicture,
            notificationId = (channel.chatId xor msg.messageId).toInt()
        )

        if (!syncedForMiss) {
            scheduleCatalogSync(scope, channel)
        }
    }

    private suspend fun scheduleCatalogSync(scope: CoroutineScope, channel: TelegramAssignedChannel) {
        debounceMutex.withLock {
            if (channel.purpose == TelegramChannelPurpose.MUSIC) {
                debouncedMusicSyncJobs.remove(channel.chatId)?.cancel()
                debouncedMusicSyncJobs[channel.chatId] = scope.launch {
                    delay(CATALOG_SYNC_DEBOUNCE_MS)
                    syncMusicChat(channel.chatId, channel.title)
                }
            } else if (channel.purpose.isVideoMediaCatalog) {
                debouncedVideoSyncJob?.cancel()
                debouncedVideoSyncJob = scope.launch {
                    delay(CATALOG_SYNC_DEBOUNCE_MS)
                    syncVideoCatalog()
                }
            }
        }
    }

    private suspend fun syncVideoCatalog() {
        val existing = videoSyncStateMutex.withLock { inFlightVideoSync }
        if (existing != null) {
            existing.await()
            return
        }
        val deferred = CompletableDeferred<Unit>()
        val owner = videoSyncStateMutex.withLock {
            val current = inFlightVideoSync
            if (current != null) {
                current to false
            } else {
                inFlightVideoSync = deferred
                deferred to true
            }
        }
        if (!owner.second) {
            owner.first.await()
            return
        }
        try {
            runCatching {
                videoCatalogRepository.syncAssignedVideoChannels()
            }.onFailure { err ->
                Timber.w(err, "Auto video catalog refresh failed after incoming post")
            }
        } finally {
            videoSyncStateMutex.withLock {
                if (inFlightVideoSync === deferred) {
                    inFlightVideoSync = null
                }
            }
            deferred.complete(Unit)
        }
    }

    private suspend fun syncMusicChat(chatId: Long, channelTitle: String) {
        val existing = musicSyncStateMutex.withLock { inFlightMusicSyncs[chatId] }
        if (existing != null) {
            existing.await()
            return
        }
        val deferred = CompletableDeferred<Unit>()
        val owner = musicSyncStateMutex.withLock {
            val current = inFlightMusicSyncs[chatId]
            if (current != null) {
                current to false
            } else {
                inFlightMusicSyncs[chatId] = deferred
                deferred to true
            }
        }
        if (!owner.second) {
            owner.first.await()
            return
        }
        try {
            runCatching {
                appleCatalogRepository.syncTelegramChat(chatId, channelTitle)
            }.onFailure { err ->
                Timber.w(err, "Auto catalog refresh failed after incoming music post")
            }
        } finally {
            musicSyncStateMutex.withLock {
                if (inFlightMusicSyncs[chatId] === deferred) {
                    inFlightMusicSyncs.remove(chatId)
                }
            }
            deferred.complete(Unit)
        }
    }

    internal suspend fun buildRichNotificationSpec(
        channel: TelegramAssignedChannel,
        msg: TelegramIncomingChannelMessage
    ): RichChannelNotificationSpec {
        if (channel.purpose == TelegramChannelPurpose.MUSIC) {
            val summary = runCatching {
                appleCatalogRepository.resolveNotificationSummary(
                    chatId = channel.chatId,
                    messageId = msg.messageId,
                    rawCaption = msg.rawCaption,
                    fallbackPreview = msg.previewText
                )
            }.getOrNull()
            if (summary != null) {
                return RichChannelNotificationSpec(
                    title = summary.title,
                    subText = channel.purpose.displayLabel,
                    body = summary.body,
                    largeIconUrl = summary.artworkUrl,
                    bigPictureUrl = summary.artworkUrl,
                    songId = summary.songId,
                    albumId = summary.albumId
                )
            }
        } else if (channel.purpose.isVideoMediaCatalog) {
            val summary = runCatching {
                videoCatalogRepository.resolveNotificationSummary(
                    chatId = channel.chatId,
                    messageId = msg.messageId,
                    rawCaption = msg.rawCaption,
                    fileName = msg.fileName
                )
            }.getOrNull()
            if (summary != null) {
                return RichChannelNotificationSpec(
                    title = summary.title,
                    subText = "New ${channel.purpose.displayLabel}",
                    body = summary.body,
                    largeIconUrl = summary.largeIconUrl,
                    bigPictureUrl = summary.bigPictureUrl,
                    titleKey = summary.titleKey,
                    episodeKey = summary.episodeKey,
                    isMovie = summary.isMovie
                )
            }
        }

        val titlePrefix = channel.purpose.notificationPrefix
        return RichChannelNotificationSpec(
            title = "$titlePrefix ${channel.title}",
            subText = channel.purpose.displayLabel,
            body = msg.previewText
        )
    }

    private suspend fun loadNotificationBitmap(url: String?): Bitmap? {
        val target = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                withTimeoutOrNull(4_000L) {
                    val request = ImageRequest.Builder(context)
                        .data(target)
                        .allowHardware(false)
                        .size(720)
                        .build()
                    val result = imageLoader.execute(request) as? SuccessResult ?: return@withTimeoutOrNull null
                    (result.drawable as? BitmapDrawable)?.bitmap
                }
            }.getOrNull()
        }
    }

    private suspend fun reconcileBotChannels(bot: TelegramBotSummary, signalMessageIds: LongArray) {
        botSyncMutex.withLock {
            Timber.d("Bot signaled channel update; reconciling bot=%s", bot.username ?: bot.botUserId)
            val outcome = appleCatalogRepository.connectAndConfigureBot(bot).getOrNull()
            bot.chatId?.let { botChatId ->
                telegramGateway.deleteChatMessages(botChatId, signalMessageIds)
            }
            if (outcome is BotHandshakeOutcome.Connected) {
                val chatIds = (outcome.channels.map { it.chatId } + listOfNotNull(outcome.bot.chatId))
                    .distinct()
                telegramGateway.warmChats(chatIds)
                val monitorEnabled = runCatching {
                    userPreferencesRepository.telegramBackgroundMonitorEnabledFlow.first()
                }.getOrDefault(false)
                if (monitorEnabled && outcome.channels.isNotEmpty()) {
                    desiredMonitorChannelCount = outcome.channels.size
                    TelegramChannelMonitorService.start(context, outcome.channels.size)
                }
                postNotification(
                    spec = RichChannelNotificationSpec(
                        title = "Library updated",
                        subText = null,
                        body = "${outcome.channels.size} channels connected"
                    ),
                    notificationId = ("bot_sync_${bot.botUserId}".hashCode())
                )
            }
        }
    }

    private fun buildContentIntent(spec: RichChannelNotificationSpec): Intent {
        return Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            when {
                !spec.titleKey.isNullOrBlank() -> {
                    action = MainActivityIntentContract.ACTION_OPEN_VIDEO_DETAIL
                    putExtra(MainActivityIntentContract.EXTRA_TITLE_KEY, spec.titleKey)
                    spec.episodeKey?.let { putExtra(MainActivityIntentContract.EXTRA_EPISODE_KEY, it) }
                }
                spec.albumId != null -> {
                    action = MainActivityIntentContract.ACTION_OPEN_ALBUM
                    putExtra(MainActivityIntentContract.EXTRA_ALBUM_ID, spec.albumId)
                }
                !spec.songId.isNullOrBlank() -> {
                    action = ACTION_PLAY_SONG
                    putExtra("song_id", spec.songId)
                    putExtra("ACTION_SHOW_PLAYER", true)
                }
            }
        }
    }

    private fun buildPrimaryAction(
        spec: RichChannelNotificationSpec,
        notificationId: Int
    ): NotificationCompat.Action? {
        val actionIntent: Intent
        val label: String
        when {
            !spec.titleKey.isNullOrBlank() && !spec.episodeKey.isNullOrBlank() -> {
                label = if (spec.isMovie) "Watch Now" else "Watch Episode"
                actionIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    action = MainActivityIntentContract.ACTION_PLAY_VIDEO
                    putExtra(MainActivityIntentContract.EXTRA_TITLE_KEY, spec.titleKey)
                    putExtra(MainActivityIntentContract.EXTRA_EPISODE_KEY, spec.episodeKey)
                }
            }
            !spec.songId.isNullOrBlank() -> {
                label = "Play Track"
                actionIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    action = ACTION_PLAY_SONG
                    putExtra("song_id", spec.songId)
                    putExtra("ACTION_SHOW_PLAYER", true)
                }
            }
            else -> return null
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId xor 0x1A2B,
            actionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Action.Builder(0, label, pi).build()
    }

    @SuppressLint("MissingPermission")
    private fun postNotification(
        spec: RichChannelNotificationSpec,
        notificationId: Int,
        largeIcon: Bitmap? = null,
        bigPicture: Bitmap? = null
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Timber.d("Skipping notification (%s): POST_NOTIFICATIONS not granted", spec.title)
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Media updates",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
        ) {
            Timber.d("Skipping notification (%s): system/channel notifications disabled", spec.title)
            return
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            buildContentIntent(spec),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.monochrome_player)
            .setContentTitle(spec.title)
            .setContentText(spec.body)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
        if (!spec.subText.isNullOrBlank()) {
            builder.setSubText(spec.subText)
        }
        if (largeIcon != null) {
            builder.setLargeIcon(largeIcon)
        }
        val style = if (bigPicture != null) {
            NotificationCompat.BigPictureStyle()
                .bigPicture(bigPicture)
                .bigLargeIcon(null as Bitmap?)
                .setSummaryText(spec.body)
        } else {
            NotificationCompat.BigTextStyle().bigText(spec.body)
        }
        builder.setStyle(style)
        buildPrimaryAction(spec, notificationId)?.let(builder::addAction)

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())
    }

    private companion object {
        const val CHANNEL_ID = "multibox_telegram_updates"
        const val SYNC_NEEDED_SIGNAL = "MULTIBOX_SYNC_NEEDED"
        const val ACTION_PLAY_SONG = "com.hitarashi.multibox.ACTION_PLAY_SONG"
        const val CATALOG_SYNC_DEBOUNCE_MS = 1_200L
        const val COLD_MISS_SYNC_TIMEOUT_MS = 6_000L
    }
}
