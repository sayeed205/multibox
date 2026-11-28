package com.hitarashi.multibox.data.telegram

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hitarashi.multibox.MainActivity
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.AppleMusicTokenStore
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/**
 * Watches TDLib `UpdateNewMessage` events for private channels assigned to Multibox and the
 * Multibox bot DM (`MULTIBOX_SYNC_NEEDED`). Because assigned channels are muted in Telegram,
 * Multibox surfaces clean local notifications and keeps both synced channels and the main music
 * library up to date automatically.
 */
@Singleton
class TelegramChannelNotificationCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val telegramGateway: TelegramMediaCatalogGateway,
    private val tokenStore: AppleMusicTokenStore,
    private val appleCatalogRepository: AppleCatalogRepository,
    private val videoCatalogRepository: VideoCatalogRepository
) {
    private var started = false
    private val botSyncMutex = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        if (started) return
        started = true

        scope.launch {
            runCatching { appleCatalogRepository.refreshMusicLibraryProjection() }
                .onFailure { err -> Timber.w(err, "Initial Telegram library projection failed") }

            tokenStore.observeBotBinding()
                .distinctUntilChanged()
                .flatMapLatest { binding ->
                    if (binding == null) {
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
                .collect { event ->
                    when (event) {
                        is TelegramCoordinatorEvent.BotSyncSignal -> {
                            reconcileBotChannels(event.bot, longArrayOf(event.messageId))
                        }
                        is TelegramCoordinatorEvent.ChannelPost -> {
                            handleIncomingChannelPost(event.channel, event.message)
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
        if (channel.purpose == TelegramChannelPurpose.MUSIC) {
            runCatching {
                appleCatalogRepository.syncTelegramChat(channel.chatId, channel.title)
            }.onFailure { err ->
                Timber.w(err, "Auto catalog refresh failed after incoming music post")
            }
        } else if (channel.purpose.isVideoMediaCatalog) {
            runCatching {
                videoCatalogRepository.syncAssignedVideoChannels()
            }.onFailure { err ->
                Timber.w(err, "Auto video catalog refresh failed after incoming post")
            }
        }
        val titlePrefix = when (channel.purpose) {
            TelegramChannelPurpose.MUSIC -> "New music in"
            TelegramChannelPurpose.VIDEO -> "New video in"
            TelegramChannelPurpose.AUDIO -> "New audio track in"
            TelegramChannelPurpose.SUBTITLE -> "New subtitle in"
            TelegramChannelPurpose.COMICS -> "New comic in"
        }
        postNotification(
            title = "$titlePrefix ${channel.title}",
            body = msg.previewText,
            notificationId = (channel.chatId xor msg.messageId).toInt()
        )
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
                postNotification(
                    title = "Multibox channels synced",
                    body = "Connected ${outcome.channels.size} channel(s) and updated your Multibox folder.",
                    notificationId = ("bot_sync_${bot.botUserId}".hashCode())
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun postNotification(
        title: String,
        body: String,
        notificationId: Int
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            Timber.d("Skipping notification (%s): POST_NOTIFICATIONS not granted", title)
            return
        }

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Multibox Media Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
        ) {
            Timber.d("Skipping notification (%s): system/channel notifications disabled", title)
            return
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.monochrome_player)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    private companion object {
        const val CHANNEL_ID = "multibox_telegram_updates"
        const val SYNC_NEEDED_SIGNAL = "MULTIBOX_SYNC_NEEDED"
    }
}
