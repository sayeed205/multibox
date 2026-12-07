package com.hitarashi.multibox.data.telegram

data class TelegramPageScanOutcome(
    val scannedMessages: Int,
    val parsedItems: Int,
    val oldestScannedMessageId: Long?,
    val newestScannedMessageId: Long?,
    val reachedHistoryEnd: Boolean
)

enum class TelegramBackfillPhase {
    IDLE,
    SCANNING,
    ENRICHING,
    PAUSED,
    CAUGHT_UP,
    ERROR
}

data class TelegramChannelBackfillItem(
    val chatId: Long,
    val title: String,
    val purposeLabel: String,
    val scannedMessages: Int,
    val completed: Boolean
)

data class TelegramBackfillProgress(
    val phase: TelegramBackfillPhase = TelegramBackfillPhase.IDLE,
    val completedChannels: Int = 0,
    val totalChannels: Int = 0,
    val scannedMessages: Int = 0,
    val currentChannelTitle: String? = null,
    val currentChannelPurpose: String? = null,
    val hydratedCount: Int = 0,
    val pendingHydrationTotal: Int = 0,
    val errorMessage: String? = null,
    val channelDetails: List<TelegramChannelBackfillItem> = emptyList()
) {
    val isPaused: Boolean
        get() = phase == TelegramBackfillPhase.PAUSED

    val isActive: Boolean
        get() = phase == TelegramBackfillPhase.SCANNING || phase == TelegramBackfillPhase.ENRICHING

    val isBannerVisible: Boolean
        get() = phase != TelegramBackfillPhase.IDLE && phase != TelegramBackfillPhase.CAUGHT_UP

    val statusHeadline: String
        get() = when (phase) {
            TelegramBackfillPhase.IDLE -> "Catalog ready"
            TelegramBackfillPhase.SCANNING -> buildString {
                append("Syncing ")
                append(currentChannelTitle ?: "Telegram catalog")
                if (totalChannels > 0) {
                    append(" (")
                    append(completedChannels.coerceAtMost(totalChannels))
                    append('/')
                    append(totalChannels)
                    append(')')
                }
            }
            TelegramBackfillPhase.ENRICHING -> if (pendingHydrationTotal > 0) {
                "Enriching metadata · $hydratedCount/$pendingHydrationTotal"
            } else {
                "Enriching metadata…"
            }
            TelegramBackfillPhase.PAUSED -> "Catalog sync paused"
            TelegramBackfillPhase.CAUGHT_UP -> "Library caught up"
            TelegramBackfillPhase.ERROR -> "Sync paused · ${errorMessage ?: "retry needed"}"
        }

    val statusSubtitle: String
        get() = when (phase) {
            TelegramBackfillPhase.SCANNING -> if (scannedMessages > 0) {
                "$scannedMessages messages indexed · browsing works normally"
            } else {
                "Indexing latest posts first"
            }
            TelegramBackfillPhase.ENRICHING -> "Fetching artwork, posters, and episode info"
            TelegramBackfillPhase.PAUSED -> "$scannedMessages messages indexed · resume anytime"
            TelegramBackfillPhase.ERROR -> "$scannedMessages messages indexed · tap Resume to retry"
            TelegramBackfillPhase.IDLE, TelegramBackfillPhase.CAUGHT_UP -> "$scannedMessages messages indexed"
        }
}
