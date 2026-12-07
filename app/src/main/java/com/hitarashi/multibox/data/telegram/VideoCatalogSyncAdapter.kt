package com.hitarashi.multibox.data.telegram

import com.hitarashi.multibox.core.model.media.VideoMediaType
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import kotlinx.coroutines.flow.first
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class VideoCatalogSyncAdapter @Inject constructor(
    private val videoCatalogRepository: VideoCatalogRepository
) : CatalogSyncAdapter {
    override val id: String = "video"

    override fun handles(purpose: TelegramChannelPurpose): Boolean = purpose.isVideoMediaCatalog

    override fun syncScope(channel: TelegramAssignedChannel): CatalogSyncScope = CatalogSyncScope.Singleton

    override suspend fun syncInitialOrEmpty(channels: List<TelegramAssignedChannel>) {
        if (channels.isNotEmpty()) {
            videoCatalogRepository.syncAssignedVideoChannels()
        }
    }

    override suspend fun syncIncremental(
        channels: List<TelegramAssignedChannel>,
        scope: CatalogSyncScope
    ) {
        runCatching {
            videoCatalogRepository.syncIncrementalVideoChannels()
        }.onFailure { err ->
            Timber.d(err, "Foreground video catalog sync failed")
        }
    }

    override suspend fun ingestIncoming(
        scope: CatalogSyncScope,
        messages: List<TelegramIncomingChannelMessage>
    ): Boolean {
        val direct = messages.mapNotNull { it.mediaMessage }
        if (direct.isNotEmpty()) {
            runCatching {
                videoCatalogRepository.ingestIncomingMediaMessages(direct)
            }.onFailure { err ->
                Timber.d(err, "Direct incoming video ingest failed")
            }
        }
        return direct.size < messages.size
    }

    override suspend fun applyMutation(mutation: TelegramChannelMutation) {
        videoCatalogRepository.applyChannelMutation(mutation)
    }

    override suspend fun snapshotItemKeys(): Set<String>? {
        val titles = runCatching { videoCatalogRepository.observeCatalogTitles().first() }.getOrNull()
            ?: return null
        return titles.flatMapTo(HashSet()) { media ->
            media.episodes
                .filter { ep ->
                    ep.videoStreams.isNotEmpty() || ep.audioStreams.isNotEmpty() || ep.subtitleStreams.isNotEmpty()
                }
                .map { it.episode.episodeKey }
        }
    }

    override suspend fun buildOpenSyncSummary(beforeKeys: Set<String>): TelegramUploadUiEvent? {
        val afterTitles = runCatching { videoCatalogRepository.observeCatalogTitles().first() }.getOrNull()
            ?: return null
        val newlyAdded = afterTitles.flatMap { media ->
            media.episodes
                .filter { ep ->
                    ep.episode.episodeKey !in beforeKeys &&
                        (ep.videoStreams.isNotEmpty() || ep.audioStreams.isNotEmpty() || ep.subtitleStreams.isNotEmpty())
                }
                .map { ep -> media.title to ep.episode }
        }
        if (newlyAdded.isEmpty()) return null

        val distinctTitles = newlyAdded.map { it.first.titleKey }.distinct()
        if (newlyAdded.size == 1) {
            val (titleEntity, episodeEntity) = newlyAdded.first()
            val isMovie = titleEntity.mediaType == VideoMediaType.MOVIE.wireValue
            val detail = if (isMovie) {
                "New movie ready"
            } else {
                "S${episodeEntity.seasonNumber} E${episodeEntity.episodeNumber}" +
                    (episodeEntity.episodeTitle?.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty())
            }
            return TelegramUploadUiEvent(
                id = 0L,
                title = titleEntity.title,
                body = detail,
                titleKey = titleEntity.titleKey,
                episodeKey = episodeEntity.episodeKey,
                isMovie = isMovie
            )
        }
        if (distinctTitles.size == 1) {
            val titleEntity = newlyAdded.first().first
            val isMovie = titleEntity.mediaType == VideoMediaType.MOVIE.wireValue
            return TelegramUploadUiEvent(
                id = 0L,
                title = titleEntity.title,
                body = "${newlyAdded.size} new ${if (isMovie) "items" else "episodes"} ready",
                titleKey = titleEntity.titleKey,
                isMovie = isMovie
            )
        }
        return TelegramUploadUiEvent(
            id = 0L,
            title = "${distinctTitles.size} new titles",
            body = "${newlyAdded.size} new uploads synced"
        )
    }

    override suspend fun resolveLivePostSpec(
        channel: TelegramAssignedChannel,
        message: TelegramIncomingChannelMessage
    ): CatalogUploadSummarySpec? {
        val summary = runCatching {
            videoCatalogRepository.resolveNotificationSummary(
                chatId = channel.chatId,
                messageId = message.messageId,
                rawCaption = message.rawCaption,
                fileName = message.fileName
            )
        }.getOrNull()
        if (summary != null) {
            return CatalogUploadSummarySpec(
                title = summary.title,
                body = summary.body,
                dedupeKey = summary.titleKey ?: "${channel.chatId}:${message.messageId}",
                titleKey = summary.titleKey,
                episodeKey = summary.episodeKey,
                isMovie = summary.isMovie
            )
        }
        val preview = message.fileName?.trim()?.takeIf { it.isNotEmpty() }
            ?: message.previewText.trim().takeIf { it.isNotEmpty() }
            ?: return null
        return CatalogUploadSummarySpec(
            title = preview,
            body = "Ready in ${channel.title}",
            dedupeKey = "${channel.chatId}:${message.messageId}"
        )
    }

    override suspend fun clearRemoteIndex() {
        videoCatalogRepository.clearRemoteIndex()
    }
}
