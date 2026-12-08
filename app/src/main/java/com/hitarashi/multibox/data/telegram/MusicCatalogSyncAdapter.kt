package com.hitarashi.multibox.data.telegram

import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import kotlinx.coroutines.flow.first
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicCatalogSyncAdapter @Inject constructor(
    private val appleCatalogRepository: AppleCatalogRepository
) : CatalogSyncAdapter {
    override val id: String = "music"

    override fun handles(purpose: TelegramChannelPurpose): Boolean = purpose.isMusicCatalog

    override fun syncScope(channel: TelegramAssignedChannel): CatalogSyncScope =
        CatalogSyncScope.PerChannel(chatId = channel.chatId, title = channel.title)

    override suspend fun syncInitialOrEmpty(channels: List<TelegramAssignedChannel>) {
        if (channels.isEmpty()) {
            appleCatalogRepository.refreshMusicLibraryProjection()
        } else {
            channels.distinctBy { it.chatId }.forEach { channel ->
                appleCatalogRepository.syncTelegramChat(channel.chatId, channel.title)
            }
        }
    }

    override suspend fun syncIncremental(
        channels: List<TelegramAssignedChannel>,
        scope: CatalogSyncScope
    ) {
        val target = scope as? CatalogSyncScope.PerChannel ?: return
        runCatching {
            appleCatalogRepository.syncIncrementalTelegramChat(target.chatId, target.title)
        }.onFailure { err ->
            Timber.d(err, "Foreground music catalog sync failed for chatId=${target.chatId}")
        }
    }

    override suspend fun ingestIncoming(
        scope: CatalogSyncScope,
        messages: List<TelegramIncomingChannelMessage>
    ): Boolean {
        val target = scope as? CatalogSyncScope.PerChannel ?: return false
        val direct = messages.mapNotNull { it.audioMessage }
        if (direct.isNotEmpty()) {
            runCatching {
                appleCatalogRepository.ingestIncomingAudioMessages(target.chatId, target.title, direct)
            }.onFailure { err ->
                Timber.d(err, "Direct incoming audio ingest failed for chatId=${target.chatId}")
            }
        }
        // Ignore album .zip archives and other non-music files in Music channels so they never
        // trigger fallback incremental scans or upload banners.
        return messages.any { msg -> msg.audioMessage == null && isLikelyMusicPost(msg) }
    }

    override suspend fun applyMutation(mutation: TelegramChannelMutation) {
        appleCatalogRepository.applyChannelMutation(mutation)
    }

    override suspend fun snapshotItemKeys(): Set<String>? {
        val tracks = runCatching { appleCatalogRepository.observeCatalogTracks().first() }.getOrNull()
            ?: return null
        return tracks
            .filter { it.variants.isNotEmpty() }
            .mapTo(HashSet()) { it.appleTrackId }
    }

    override suspend fun buildOpenSyncSummary(beforeKeys: Set<String>): TelegramUploadUiEvent? {
        val afterTracks = runCatching { appleCatalogRepository.observeCatalogTracks().first() }.getOrNull()
            ?: return null
        val newTracks = afterTracks.filter {
            it.appleTrackId !in beforeKeys && it.variants.isNotEmpty()
        }
        return when {
            newTracks.isEmpty() -> null
            newTracks.size == 1 -> {
                val track = newTracks.first()
                val title = track.metadata?.title
                    ?: track.preferredVariant?.fileName
                    ?: "New track"
                val artist = track.metadata?.artistName?.takeIf { it.isNotBlank() }
                TelegramUploadUiEvent(
                    id = 0L,
                    title = title,
                    body = artist?.let { "New music · $it" } ?: "New music synced",
                    songId = track.appleTrackId,
                    albumId = null
                )
            }
            else -> TelegramUploadUiEvent(
                id = 0L,
                title = "${newTracks.size} new tracks",
                body = "New music synced"
            )
        }
    }

    override suspend fun resolveLivePostSpec(
        channel: TelegramAssignedChannel,
        message: TelegramIncomingChannelMessage
    ): CatalogUploadSummarySpec? {
        if (message.audioMessage == null && !isLikelyMusicPost(message)) {
            return null
        }
        val summary = runCatching {
            appleCatalogRepository.resolveNotificationSummary(
                chatId = channel.chatId,
                messageId = message.messageId,
                rawCaption = message.rawCaption,
                fallbackPreview = message.previewText
            )
        }.getOrNull() ?: return null
        if (summary.songId == null && message.audioMessage == null) {
            return null
        }
        return CatalogUploadSummarySpec(
            title = summary.title,
            body = summary.body,
            dedupeKey = summary.songId ?: "${channel.chatId}:${message.messageId}",
            songId = summary.songId,
            albumId = summary.albumId
        )
    }

    private fun isLikelyMusicPost(message: TelegramIncomingChannelMessage): Boolean {
        if (message.audioMessage != null) return true
        if (com.hitarashi.multibox.core.model.applemusic.MusicChannelFileFilter.isArchiveFile(message.fileName)) {
            return false
        }
        if (com.hitarashi.multibox.core.model.applemusic.MusicChannelFileFilter.isAudioFile(message.fileName)) {
            return true
        }
        return com.hitarashi.multibox.core.model.applemusic.TrackCaptionParser.parse(message.rawCaption) != null
    }

    override suspend fun clearRemoteIndex() {
        appleCatalogRepository.clearRemoteIndex()
    }
}
