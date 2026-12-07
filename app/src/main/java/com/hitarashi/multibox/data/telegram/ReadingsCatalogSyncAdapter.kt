package com.hitarashi.multibox.data.telegram

import com.hitarashi.multibox.core.model.media.ReadingCaptionParser
import com.hitarashi.multibox.core.model.media.canonicalReadingKey
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.data.readings.ReadingsRepository
import kotlinx.coroutines.flow.first
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReadingsCatalogSyncAdapter @Inject constructor(
    private val readingsRepository: ReadingsRepository
) : CatalogSyncAdapter {
    override val id: String = "readings"

    override fun handles(purpose: TelegramChannelPurpose): Boolean =
        purpose == TelegramChannelPurpose.READINGS

    override fun syncScope(channel: TelegramAssignedChannel): CatalogSyncScope = CatalogSyncScope.Singleton

    override suspend fun syncInitialOrEmpty(channels: List<TelegramAssignedChannel>) {
        if (channels.isNotEmpty()) {
            readingsRepository.syncAssignedReadingChannels(channelsOverride = channels)
        }
    }

    override suspend fun syncIncremental(
        channels: List<TelegramAssignedChannel>,
        scope: CatalogSyncScope
    ) {
        runCatching {
            readingsRepository.syncIncrementalReadingChannels(channelsOverride = channels)
        }.onFailure { err ->
            Timber.w(err, "Readings catalog sync failed")
        }
    }

    override suspend fun ingestIncoming(
        scope: CatalogSyncScope,
        messages: List<TelegramIncomingChannelMessage>
    ): Boolean {
        val direct = messages.mapNotNull { it.mediaMessage }
        if (direct.isNotEmpty()) {
            runCatching {
                readingsRepository.ingestIncomingReadingMessages(direct)
            }.onFailure { err ->
                Timber.w(err, "Direct incoming reading ingest failed")
            }
        }
        return direct.size < messages.size
    }

    override suspend fun applyMutation(mutation: TelegramChannelMutation) {
        readingsRepository.applyChannelMutation(mutation)
    }

    override suspend fun snapshotItemKeys(): Set<String>? {
        val series = runCatching { readingsRepository.observeCatalogSeries().first() }.getOrNull()
            ?: return null
        return series.flatMapTo(HashSet()) { item ->
            item.chapters.map { it.entity.chapterKey }
        }
    }

    override suspend fun buildOpenSyncSummary(beforeKeys: Set<String>): TelegramUploadUiEvent? {
        val afterSeries = runCatching { readingsRepository.observeCatalogSeries().first() }.getOrNull()
            ?: return null
        val newlyAdded = afterSeries.flatMap { series ->
            series.chapters
                .filter { ch -> ch.entity.chapterKey !in beforeKeys }
                .map { ch -> series to ch }
        }
        if (newlyAdded.isEmpty()) return null

        val distinctSeries = newlyAdded.map { it.first.entity.seriesKey }.distinct()
        if (newlyAdded.size == 1) {
            val (series, ch) = newlyAdded.first()
            return TelegramUploadUiEvent(
                id = 0L,
                title = series.entity.title,
                body = "${ch.compactRowTitle} ready",
                seriesKey = series.entity.seriesKey,
                chapterKey = ch.entity.chapterKey
            )
        }
        if (distinctSeries.size == 1) {
            val series = newlyAdded.first().first
            return TelegramUploadUiEvent(
                id = 0L,
                title = series.entity.title,
                body = "${newlyAdded.size} new chapters ready",
                seriesKey = series.entity.seriesKey
            )
        }
        return TelegramUploadUiEvent(
            id = 0L,
            title = "${distinctSeries.size} new titles",
            body = "${newlyAdded.size} new chapters ready"
        )
    }

    override suspend fun resolveLivePostSpec(
        channel: TelegramAssignedChannel,
        message: TelegramIncomingChannelMessage
    ): CatalogUploadSummarySpec? {
        val parsed = ReadingCaptionParser.parse(message.rawCaption) ?: return null
        val seriesKey = parsed.ids.canonicalReadingKey(parsed.type)
        val chapterKey = parsed.chapterKey(seriesKey)
        val seriesModel = runCatching { readingsRepository.observeSeries(seriesKey).first() }.getOrNull()
        val title = seriesModel?.entity?.title
            ?: parsed.title
            ?: message.fileName?.substringBeforeLast('.')
            ?: "New Chapter"
        val codeLabel = buildString {
            parsed.volume?.let { v ->
                val vi = v.toInt()
                append("V${if (v == vi.toFloat()) vi else v}")
            }
            parsed.chapter?.let { c ->
                val ci = c.toInt()
                append("C${if (c == ci.toFloat()) ci else c}")
            }
        }.ifBlank { parsed.extraName ?: "New chapter" }
        val syncedChapter = seriesModel?.chapters?.firstOrNull {
            it.entity.telegramChatId == channel.chatId && it.entity.telegramMessageId == message.messageId
        } ?: seriesModel?.chapters?.firstOrNull { it.entity.chapterKey == chapterKey }
        val chapterLabel = syncedChapter?.compactRowTitle
            ?: parsed.title?.takeIf { it.isNotBlank() }?.let { "$codeLabel · $it" }
            ?: codeLabel
        return CatalogUploadSummarySpec(
            title = title,
            body = "$chapterLabel ready",
            dedupeKey = seriesKey,
            seriesKey = seriesKey,
            chapterKey = chapterKey
        )
    }

    override suspend fun clearRemoteIndex() {
        readingsRepository.clearRemoteIndex()
    }
}
