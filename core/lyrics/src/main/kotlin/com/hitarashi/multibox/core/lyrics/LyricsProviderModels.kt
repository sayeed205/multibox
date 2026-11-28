package com.hitarashi.multibox.core.lyrics

/**
 * Online lyrics providers supported by Multibox. Ordered in [defaultPriorityOrder] from
 * highest word-synced TTML fidelity down to broad line/plain fallbacks.
 */
enum class LyricsProviderId(
    val storageKey: String,
    val displayName: String,
    val websiteUrl: String?,
    val description: String
) {
    BETTER_LYRICS(
        storageKey = "betterlyrics",
        displayName = "BetterLyrics",
        websiteUrl = "https://betterlyrics.org",
        description = "Word-synced TTML lyrics (boidu API)"
    ),
    YOULY_PLUS(
        storageKey = "youlyplus",
        displayName = "YouLyPlus",
        websiteUrl = "https://lyricsplus.binimum.org",
        description = "Multi-mirror TTML & syllable-synced lyrics"
    ),
    BINIMUM(
        storageKey = "binimum",
        displayName = "Binimum Lyrics",
        websiteUrl = "https://lyrics-api.binimum.org",
        description = "Word-timed TTML index"
    ),
    LRC_RED(
        storageKey = "lrcred",
        displayName = "lrc.red",
        websiteUrl = "https://lrc.red",
        description = "ISRC & duration-matched TTML"
    ),
    LRCLIB(
        storageKey = "lrclib",
        displayName = "LRCLIB",
        websiteUrl = "https://lrclib.net",
        description = "Open synced & plain lyrics database"
    ),
    KUGOU(
        storageKey = "kugou",
        displayName = "KuGou",
        websiteUrl = "https://www.kugou.com",
        description = "LRC/KRC lyrics (strong CJK & anime coverage)"
    ),
    UNISON(
        storageKey = "unison",
        displayName = "Unison",
        websiteUrl = "https://unison.betterlyrics.org",
        description = "Community-synced lyrics with attribution"
    ),
    BETTER_LYRICS_PORTATO(
        storageKey = "betterlyrics_portato",
        displayName = "BetterLyrics (QQ)",
        websiteUrl = "https://betterlyrics.org",
        description = "QQ Music mirror via BetterLyrics"
    );

    companion object {
        fun defaultPriorityOrder(): List<LyricsProviderId> = listOf(
            BETTER_LYRICS,
            YOULY_PLUS,
            BINIMUM,
            LRC_RED,
            LRCLIB,
            KUGOU,
            UNISON,
            BETTER_LYRICS_PORTATO
        )

        fun defaultEnabledSet(): Set<LyricsProviderId> = defaultPriorityOrder().toSet()

        fun fromStorageKey(key: String?): LyricsProviderId? =
            entries.firstOrNull { it.storageKey.equals(key?.trim(), ignoreCase = true) }

        fun parseOrderCsv(csv: String?): List<LyricsProviderId> {
            val parsed = csv
                ?.split(",")
                ?.mapNotNull { fromStorageKey(it) }
                .orEmpty()
            return (parsed + defaultPriorityOrder()).distinct()
        }

        fun serializeOrderCsv(order: List<LyricsProviderId>): String =
            order.distinct().joinToString(",") { it.storageKey }

        fun parseEnabledCsv(csv: String?): Set<LyricsProviderId> {
            if (csv == null) return defaultEnabledSet()
            if (csv.isBlank()) return emptySet()
            return csv.split(",").mapNotNull { fromStorageKey(it) }.toSet()
        }

        fun serializeEnabledCsv(enabled: Set<LyricsProviderId>): String =
            defaultPriorityOrder().filter { it in enabled }.joinToString(",") { it.storageKey }
    }
}

enum class LyricsTimingTier(val tierValue: Int, val label: String) {
    NONE(0, "None"),
    PLAIN(1, "Plain"),
    LINE_SYNCED(2, "Synced"),
    WORD_SYNCED(3, "Word Synced");

    companion object {
        fun fromTierValue(value: Int): LyricsTimingTier =
            entries.firstOrNull { it.tierValue == value } ?: NONE
    }
}

data class LyricsTrackQuery(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Int = -1,
    val isrc: String? = null
)

data class RemoteLyricsCandidate(
    val providerId: LyricsProviderId,
    val providerDisplayName: String = providerId.displayName,
    val rawLyrics: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationSeconds: Int? = null,
    val providerUrl: String? = providerId.websiteUrl,
    val author: String? = null,
    val authorUrl: String? = null,
    val timingHint: LyricsTimingTier? = null,
    val matchScore: Int = 0
)

/**
 * Pure JVM provider contract for fetching candidate lyrics from one online backend.
 * Implementations throw [java.io.IOException] on transient network failures and return
 * `emptyList()` when the backend conclusively has no matching track.
 */
interface RemoteLyricsProvider {
    val id: LyricsProviderId

    suspend fun fetchCandidates(
        query: LyricsTrackQuery,
        limit: Int = 4
    ): List<RemoteLyricsCandidate>
}
