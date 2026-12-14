package com.hitarashi.multibox.data.telegram

import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage

sealed interface CatalogSyncScope {
    data object Singleton : CatalogSyncScope
    data class PerChannel(val chatId: Long, val title: String) : CatalogSyncScope
}

data class CatalogSyncSlot(
    val adapterId: String,
    val scope: CatalogSyncScope
)

data class CatalogUploadSummarySpec(
    val title: String,
    val body: String,
    val dedupeKey: String,
    val titleKey: String? = null,
    val episodeKey: String? = null,
    val isMovie: Boolean = false,
    val songId: String? = null,
    val albumId: Long? = null,
    val seriesKey: String? = null,
    val chapterKey: String? = null
)

interface CatalogSyncAdapter {
    val id: String
    fun handles(purpose: TelegramChannelPurpose): Boolean
    fun syncScope(channel: TelegramAssignedChannel): CatalogSyncScope
    suspend fun syncInitialOrEmpty(channels: List<TelegramAssignedChannel>)
    suspend fun syncIncremental(channels: List<TelegramAssignedChannel>, scope: CatalogSyncScope)
    suspend fun ingestIncoming(
        scope: CatalogSyncScope,
        messages: List<TelegramIncomingChannelMessage>
    ): Boolean
    suspend fun applyMutation(mutation: TelegramChannelMutation)
    suspend fun snapshotItemKeys(): Set<String>?
    suspend fun buildOpenSyncSummary(beforeKeys: Set<String>): TelegramUploadUiEvent?
    suspend fun resolveLivePostSpec(
        channel: TelegramAssignedChannel,
        message: TelegramIncomingChannelMessage
    ): CatalogUploadSummarySpec?
    suspend fun clearRemoteIndex()
}
