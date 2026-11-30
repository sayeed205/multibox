@file:OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalLayoutApi::class,
    ExperimentalMaterial3ExpressiveApi::class
)

package com.hitarashi.multibox.presentation.screens.video

import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hitarashi.multibox.R
import com.hitarashi.multibox.core.model.media.MediaArtworkKind
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExtraCategory
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.data.database.MediaTitleEntity
import com.hitarashi.multibox.data.video.MediaEpisodeGroup
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val END_TIME_12H = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val END_TIME_24H = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)

fun formatEndsAtSubtitle(
    remainingMinutes: Int?,
    is24Hour: Boolean
): String? {
    val mins = remainingMinutes?.takeIf { it > 0 } ?: return null
    val endTime = LocalTime.now().plusMinutes(mins.toLong())
    val formatted = endTime.format(if (is24Hour) END_TIME_24H else END_TIME_12H).lowercase(Locale.ENGLISH)
    return "Ends at $formatted"
}

/**
 * Reefin-matched Episode Bottom Sheet shown when tapping any episode row.
 */
@Composable
fun EpisodicEpisodeDetailSheet(
    showTitle: String,
    episode: MediaEpisodeGroup,
    bundle: ResolvedPlaybackBundle?,
    fallbackArtworkUrl: String? = null,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onToggleWatched: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenDownloadSheet: () -> Unit,
    onDeleteDownload: () -> Unit,
    onSelectAudioLang: (String) -> Unit,
    onSelectSubLang: (String) -> Unit,
    onWatchNow: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ep = episode.episode
    val isWatched = episode.progress?.isWatched == true
    val isFavorite = ep.isFavorite
    val sheetState = rememberModalBottomSheetState()

    val durationMs = episode.progress?.durationMs?.takeIf { it > 0L }
        ?: ((ep.runtimeMinutes ?: 0) * 60_000L)
    val posMs = episode.progress?.positionMs ?: 0L
    val remainingMins = when {
        durationMs > posMs && posMs > 0L && !isWatched -> ((durationMs - posMs) / 60_000L).toInt().coerceAtLeast(1)
        ep.runtimeMinutes != null && ep.runtimeMinutes!! > 0 -> ep.runtimeMinutes
        else -> null
    }
    val endsAt = remember(remainingMins) {
        formatEndsAtSubtitle(remainingMins, DateFormat.is24HourFormat(context))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = showTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitleText = if (ep.isExtra) {
                    buildList {
                        if (ep.seasonNumber > 0) add("Season ${ep.seasonNumber}")
                        MediaExtraCategory.fromWire(ep.extraCategory)?.displayLabel?.let(::add)
                        ep.episodeTitle?.takeIf { it.isNotBlank() }?.let(::add)
                    }.joinToString(" · ")
                } else {
                    "S%d:E%d - %s".format(
                        ep.seasonNumber,
                        ep.episodeNumber,
                        ep.episodeTitle ?: "Episode ${ep.episodeNumber}"
                    )
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.77f)
                    .clip(AbsoluteSmoothCornerShape(18.dp, 60))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                val art = remember(ep.stillUrl, ep.isExtra, fallbackArtworkUrl) {
                    val still = ep.stillUrl?.takeIf { it.isNotBlank() }
                    when {
                        still != null && still.startsWith("/") -> File(still).takeIf { it.exists() }
                        still != null -> still
                        ep.isExtra -> fallbackArtworkUrl?.takeIf { it.isNotBlank() }
                        else -> null
                    }
                }
                if (art != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(art).crossfade(true).build(),
                        contentDescription = ep.episodeTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
                if (downloadProgress != null) {
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    )
                }
            }

            val formattedDate = remember(ep.airDate) { formatEpisodicDate(ep.airDate) }
            val ratingText = ep.rating?.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f", it) }
            val runtimeText = ep.runtimeMinutes?.takeIf { it > 0 }?.let { "${it}min" }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (ratingText != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(0xFFF5C518)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = ratingText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )
                        }
                    }
                }
                val dateAndRuntime = listOfNotNull(formattedDate, runtimeText).joinToString("  •  ")
                if (dateAndRuntime.isNotEmpty()) {
                    Text(
                        text = if (ratingText != null) "•  $dateAndRuntime" else dateAndRuntime,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ep.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                EpisodicOverviewBox(text = overview, maxCollapsedLines = 3)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                if (!ep.isExtra) {
                    ReefinCircularAction(
                        icon = Icons.Rounded.Check,
                        label = "Watched",
                        active = isWatched,
                        onClick = onToggleWatched
                    )
                }
                ReefinCircularAction(
                    icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = "Favorite",
                    active = isFavorite,
                    onClick = onToggleFavorite
                )
                ReefinCircularAction(
                    icon = when {
                        isDownloaded -> Icons.Rounded.DeleteOutline
                        downloadProgress != null -> Icons.Rounded.DownloadDone
                        else -> Icons.Rounded.Download
                    },
                    label = when {
                        isDownloaded -> "Remove DL"
                        downloadProgress != null -> "${(downloadProgress * 100).toInt()}%"
                        else -> "Download"
                    },
                    active = isDownloaded || downloadProgress != null,
                    onClick = {
                        if (isDownloaded) onDeleteDownload() else onOpenDownloadSheet()
                    }
                )
            }

            val audioStreams = episode.audioStreams
            val subStreams = episode.subtitleStreams
            if (audioStreams.size > 1 || subStreams.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (audioStreams.size > 1) {
                        Text("Audio Track", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            audioStreams.distinctBy { it.telegramMessageId }.forEach { stream ->
                                val key = VideoCatalogRepository.trackPreferenceKey(stream)
                                FilterChip(
                                    selected = bundle?.audioStream?.telegramMessageId == stream.telegramMessageId ||
                                        (bundle?.audioStream?.lang != null && audioStreams.size == 1 && bundle.audioStream.lang == stream.lang),
                                    onClick = { onSelectAudioLang(key) },
                                    label = { Text(VideoCatalogRepository.formatAudioChipLabel(stream)) }
                                )
                            }
                        }
                    }
                    if (subStreams.isNotEmpty()) {
                        Text("Subtitles", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = bundle?.subtitleStream == null,
                                onClick = { onSelectSubLang(VideoCatalogRepository.SUB_OFF_SENTINEL) },
                                label = { Text("Off") }
                            )
                            subStreams.distinctBy { it.telegramMessageId }.forEach { stream ->
                                val packGroup = stream.fontTitle?.takeIf {
                                    it.isNotBlank() && !it.contains("subs,", ignoreCase = true)
                                }
                                val chipLabel = if (packGroup != null && !stream.qualityLabel.contains(packGroup, ignoreCase = true)) {
                                    "$packGroup · ${stream.qualityLabel}"
                                } else {
                                    stream.qualityLabel
                                }
                                val key = VideoCatalogRepository.trackPreferenceKey(stream)
                                FilterChip(
                                    selected = bundle?.subtitleStream?.telegramMessageId == stream.telegramMessageId ||
                                        (bundle?.subtitleStream?.lang != null && subStreams.size == 1 && bundle.subtitleStream.lang == stream.lang),
                                    onClick = { onSelectSubLang(key) },
                                    label = { Text(chipLabel) }
                                )
                            }
                        }
                    }
                }
            }

            val watchLabel = if (posMs > 60_000L && !isWatched) "Resume" else "Watch Now"
            ReefinPillCtaButton(
                label = watchLabel,
                subtitle = endsAt,
                enabled = bundle != null,
                onClick = onWatchNow,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

private enum class DownloadScopeOption(val label: String) {
    SINGLE("Current Episode"),
    SEASON_UNWATCHED("Unwatched in Season"),
    SEASON_ALL("Entire Season"),
    ALL_SEASONS("All Seasons")
}

/**
 * Interactive Download dialog/sheet asking what scope, video quality, audio, and subtitle tracks to download.
 */
@Composable
fun EpisodicDownloadOptionsSheet(
    media: MediaTitleWithStreams,
    selectedSeason: Int?,
    focusEpisode: MediaEpisodeGroup?,
    defaultAudioLang: String?,
    defaultSubLang: String?,
    onConfirmDownload: (
        episodes: List<MediaEpisodeGroup>,
        qualityLabel: String?,
        audioLangs: Set<String>,
        subLangs: Set<String>
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val initialScope = if (focusEpisode != null) DownloadScopeOption.SINGLE else DownloadScopeOption.SEASON_ALL
    var scope by remember { mutableStateOf(initialScope) }

    val targetEpisodes = remember(media, selectedSeason, focusEpisode, scope) {
        when (scope) {
            DownloadScopeOption.SINGLE -> listOfNotNull(focusEpisode ?: media.episodes.firstOrNull())
            DownloadScopeOption.SEASON_UNWATCHED -> media.episodes.filter { ep ->
                (selectedSeason == null || ep.episode.seasonNumber == selectedSeason) &&
                    ep.progress?.isWatched != true
            }
            DownloadScopeOption.SEASON_ALL -> media.episodes.filter { ep ->
                selectedSeason == null || ep.episode.seasonNumber == selectedSeason
            }
            DownloadScopeOption.ALL_SEASONS -> media.episodes
        }.filter { it.videoStreams.isNotEmpty() }
    }

    val qualities = remember(targetEpisodes) {
        targetEpisodes.flatMap { it.videoStreams }
            .mapNotNull { it.qualityLabel.takeIf(String::isNotBlank) }
            .distinct()
    }
    val audioLangs = remember(targetEpisodes) {
        targetEpisodes.flatMap { it.audioStreams }
            .mapNotNull { it.lang?.lowercase()?.takeIf(String::isNotBlank) }
            .distinct()
    }
    val subLangs = remember(targetEpisodes) {
        targetEpisodes.flatMap { it.subtitleStreams }
            .mapNotNull { it.lang?.lowercase()?.takeIf(String::isNotBlank) }
            .distinct()
    }

    var chosenQuality by remember(qualities) { mutableStateOf(qualities.firstOrNull()) }
    var chosenAudio by remember(audioLangs) {
        mutableStateOf(
            defaultAudioLang?.lowercase()?.takeIf { it in audioLangs }?.let(::setOf)
                ?: audioLangs.firstOrNull()?.let(::setOf)
                ?: emptySet()
        )
    }
    var chosenSubs by remember(subLangs) {
        mutableStateOf(
            defaultSubLang?.lowercase()?.takeIf { it in subLangs }?.let(::setOf)
                ?: subLangs.firstOrNull()?.let(::setOf)
                ?: emptySet()
        )
    }

    val estimatedBytes = remember(targetEpisodes, chosenQuality, chosenAudio, chosenSubs) {
        targetEpisodes.sumOf { ep ->
            val vidSize = chosenQuality?.let { q ->
                ep.videoStreams.firstOrNull { it.qualityLabel == q }?.fileSizeBytes
            } ?: ep.videoStreams.maxOfOrNull { it.fileSizeBytes } ?: 0L
            val audSize = ep.audioStreams
                .filter { it.lang?.lowercase() in chosenAudio }
                .sumOf { it.fileSizeBytes }
            val subSize = ep.subtitleStreams
                .filter { it.lang?.lowercase() in chosenSubs }
                .sumOf { it.fileSizeBytes }
            vidSize + audSize + subSize
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Download Options",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Text("What to download", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DownloadScopeOption.entries.forEach { opt ->
                    if (opt == DownloadScopeOption.SINGLE && focusEpisode == null) return@forEach
                    val label = when (opt) {
                        DownloadScopeOption.SINGLE ->
                            "S%d:E%d".format(
                                focusEpisode!!.episode.seasonNumber,
                                focusEpisode.episode.episodeNumber
                            )
                        DownloadScopeOption.SEASON_UNWATCHED ->
                            selectedSeason?.let { "Unwatched S$it" } ?: opt.label
                        DownloadScopeOption.SEASON_ALL ->
                            selectedSeason?.let { "Season $it" } ?: opt.label
                        DownloadScopeOption.ALL_SEASONS -> "All Seasons"
                    }
                    FilterChip(
                        selected = scope == opt,
                        onClick = { scope = opt },
                        label = { Text(label) }
                    )
                }
            }

            if (qualities.size > 1) {
                Text("Stream Variant", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    qualities.forEach { q ->
                        FilterChip(
                            selected = chosenQuality == q,
                            onClick = { chosenQuality = q },
                            label = { Text(q) }
                        )
                    }
                }
            }

            if (audioLangs.isNotEmpty()) {
                Text("Audio Tracks", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    audioLangs.forEach { lang ->
                        val active = lang in chosenAudio
                        FilterChip(
                            selected = active,
                            onClick = {
                                chosenAudio = if (active) chosenAudio - lang else chosenAudio + lang
                            },
                            label = { Text(lang.uppercase()) }
                        )
                    }
                }
            }

            if (subLangs.isNotEmpty()) {
                Text("Subtitles", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    subLangs.forEach { lang ->
                        val active = lang in chosenSubs
                        FilterChip(
                            selected = active,
                            onClick = {
                                chosenSubs = if (active) chosenSubs - lang else chosenSubs + lang
                            },
                            label = { Text(lang.uppercase()) }
                        )
                    }
                }
            }

            val sizeText = if (estimatedBytes > 0L) {
                " • ${Formatter.formatShortFileSize(context, estimatedBytes)}"
            } else {
                ""
            }
            Button(
                onClick = {
                    onConfirmDownload(targetEpisodes, chosenQuality, chosenAudio, chosenSubs)
                    onDismiss()
                },
                enabled = targetEpisodes.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Download ${targetEpisodes.size} Episode${if (targetEpisodes.size == 1) "" else "s"}$sizeText",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * 3-dot Artwork Picker bottom sheet for choosing Primary Poster, Banner, Backdrop, Logo, or Thumb.
 */
@Composable
fun EpisodicArtworkPickerSheet(
    media: MediaTitleWithStreams,
    onSelectArtwork: (MediaArtworkKind, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var activeKind by remember { mutableStateOf(MediaArtworkKind.POSTER) }
    var customUrl by remember(activeKind) { mutableStateOf("") }

    val currentUrlForKind = when (activeKind) {
        MediaArtworkKind.POSTER -> media.title.posterUrl
        MediaArtworkKind.BANNER -> media.title.bannerUrl
        MediaArtworkKind.BACKDROP -> media.title.backdropUrl
        MediaArtworkKind.LOGO -> media.title.logoUrl
        MediaArtworkKind.THUMB -> media.title.thumbUrl
    }

    val candidates = remember(media.artworkOptions, media.title, activeKind) {
        buildList {
            media.artworkOptions.filter { it.kind == activeKind }.forEach { add(it) }
            currentUrlForKind?.takeIf { u -> none { it.url == u } }?.let { url ->
                add(MediaArtworkOption(activeKind, "Current", url))
            }
            // Also offer Backdrop / Banner cross-fallbacks for Thumb or Banner when specialized thumbs aren't provided
            if (activeKind == MediaArtworkKind.THUMB || activeKind == MediaArtworkKind.BANNER) {
                media.artworkOptions.filter {
                    it.kind == MediaArtworkKind.BACKDROP || it.kind == MediaArtworkKind.BANNER
                }.forEach { alt ->
                    if (none { it.url == alt.url }) {
                        add(alt.copy(kind = activeKind))
                    }
                }
            }
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Customize Artwork",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MediaArtworkKind.entries, key = { it.name }) { kind ->
                    FilterChip(
                        selected = activeKind == kind,
                        onClick = { activeKind = kind },
                        label = { Text(kind.displayLabel) }
                    )
                }
            }

            if (candidates.isEmpty()) {
                Text(
                    text = "No fetched ${activeKind.displayLabel.lowercase()} candidates yet. Refresh metadata or paste a custom URL below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val aspect = when (activeKind) {
                    MediaArtworkKind.POSTER -> 0.67f
                    MediaArtworkKind.BANNER -> 2.8f
                    MediaArtworkKind.LOGO -> 2.4f
                    MediaArtworkKind.BACKDROP, MediaArtworkKind.THUMB -> 1.77f
                }
                val itemWidth = if (activeKind == MediaArtworkKind.POSTER) 118.dp else 220.dp
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(candidates, key = { "${it.source}:${it.url}" }) { option ->
                        val selected = option.url == currentUrlForKind
                        Surface(
                            onClick = { onSelectArtwork(activeKind, option.url) },
                            shape = AbsoluteSmoothCornerShape(14.dp, 60),
                            border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.width(itemWidth)
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(aspect)
                                        .background(
                                            if (activeKind == MediaArtworkKind.LOGO) Color(0xFF181818)
                                            else MaterialTheme.colorScheme.surfaceContainer
                                        )
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context).data(option.url).crossfade(true).build(),
                                        contentDescription = option.source,
                                        contentScale = if (activeKind == MediaArtworkKind.LOGO) ContentScale.Fit else ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(if (activeKind == MediaArtworkKind.LOGO) 8.dp else 0.dp)
                                    )
                                    if (selected) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier
                                                    .padding(3.dp)
                                                    .size(12.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = option.source,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = customUrl,
                    onValueChange = { customUrl = it },
                    label = { Text("Custom ${activeKind.displayLabel} URL") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        onSelectArtwork(activeKind, customUrl)
                        customUrl = ""
                    },
                    enabled = customUrl.isNotBlank()
                ) {
                    Text("Apply")
                }
            }

            if (activeKind == MediaArtworkKind.LOGO && !media.title.logoUrl.isNullOrBlank()) {
                TextButton(onClick = { onSelectArtwork(MediaArtworkKind.LOGO, null) }) {
                    Text("Hide clearlogo (show title text)")
                }
            }
        }
    }
}

/**
 * Multi-provider ratings footer: brand icon + score only, colored from the logo palette, clickable to open provider page.
 */
@Composable
fun EpisodicProviderRatingsSection(
    title: MediaTitleEntity,
    providerRatings: List<MediaProviderRating>,
    fallbackScore: Float?
) {
    val uriHandler = LocalUriHandler.current
    val ratingsToShow = if (providerRatings.isNotEmpty()) {
        providerRatings
    } else if (fallbackScore != null && fallbackScore > 0f) {
        listOf(
            MediaProviderRating(
                provider = "score",
                scoreText = String.format(Locale.US, "%.1f", fallbackScore),
                normalizedTenScale = fallbackScore
            )
        )
    } else {
        emptyList()
    }
    if (ratingsToShow.isEmpty()) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Ratings",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ratingsToShow.forEach { item ->
                val spec = providerVisualSpec(item.provider)
                val targetUrl = remember(item, title) { resolveProviderPageUrl(item, title) }
                FilledTonalButton(
                    onClick = {
                        if (!targetUrl.isNullOrBlank()) {
                            runCatching { uriHandler.openUri(targetUrl) }
                        }
                    },
                    enabled = !targetUrl.isNullOrBlank(),
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = spec.brandColor.copy(alpha = 0.16f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        disabledContainerColor = spec.brandColor.copy(alpha = 0.16f),
                        disabledContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                    modifier = Modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
                ) {
                    if (spec.iconRes != null) {
                        Image(
                            painter = painterResource(spec.iconRes),
                            contentDescription = spec.displayName,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = spec.displayName,
                            tint = spec.accentTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = item.scoreText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private data class ProviderVisualSpec(
    val displayName: String,
    val iconRes: Int?,
    val brandColor: Color,
    val accentTextColor: Color
)

private fun providerVisualSpec(provider: String): ProviderVisualSpec =
    when (provider.lowercase(Locale.ROOT)) {
        "imdb" -> ProviderVisualSpec("IMDb", R.drawable.ic_provider_imdb, Color(0xFFF5C518), Color(0xFFF5C518))
        "tmdb" -> ProviderVisualSpec("TMDb", R.drawable.ic_provider_tmdb, Color(0xFF01B4E4), Color(0xFF01B4E4))
        "trakt" -> ProviderVisualSpec("Trakt", R.drawable.ic_provider_trakt, Color(0xFF6438D0), Color(0xFF9F7AEA))
        "anilist" -> ProviderVisualSpec("AniList", R.drawable.ic_provider_anilist, Color(0xFF02A9FF), Color(0xFF02A9FF))
        "mal" -> ProviderVisualSpec("MyAnimeList", R.drawable.ic_provider_mal, Color(0xFF2E51A2), Color(0xFF5B82E6))
        "tvdb" -> ProviderVisualSpec("TVDB", R.drawable.ic_provider_tvdb, Color(0xFF6CD591), Color(0xFF6CD591))
        "tvmaze" -> ProviderVisualSpec("TVmaze", R.drawable.ic_provider_tvmaze, Color(0xFF3C948B), Color(0xFF4FD1C5))
        "kitsu" -> ProviderVisualSpec("Kitsu", R.drawable.ic_provider_kitsu, Color(0xFFF75239), Color(0xFFF75239))
        "rotten_tomatoes" -> ProviderVisualSpec(
            "Rotten Tomatoes",
            R.drawable.ic_provider_rotten_tomatoes,
            Color(0xFFFA320A),
            Color(0xFFFA320A)
        )
        "metacritic" -> ProviderVisualSpec("Metacritic", R.drawable.ic_provider_metacritic, Color(0xFFFFCC34), Color(0xFFFFCC34))
        "simkl" -> ProviderVisualSpec("Simkl", R.drawable.ic_provider_simkl, Color(0xFF424242), Color(0xFFFFFFFF))
        "mdblist" -> ProviderVisualSpec("MDBList", R.drawable.ic_provider_mdblist, Color(0xFF4084C8), Color(0xFF64B5F6))
        "letterboxd" -> ProviderVisualSpec("Letterboxd", R.drawable.ic_provider_letterboxd, Color(0xFF00E054), Color(0xFF00E054))
        "bangumi" -> ProviderVisualSpec("Bangumi", R.drawable.ic_provider_bangumi, Color(0xFFF09199), Color(0xFFF09199))
        "shikimori" -> ProviderVisualSpec("Shikimori", R.drawable.ic_provider_shikimori, Color(0xFF545B64), Color(0xFFADB5BD))
        else -> ProviderVisualSpec("Rating", null, Color(0xFFFFD54F), Color(0xFFFFD54F))
    }

private fun resolveProviderPageUrl(
    rating: MediaProviderRating,
    title: MediaTitleEntity
): String? {
    rating.pageUrl?.takeIf { it.isNotBlank() }?.let { return it }
    val isMovie = title.mediaType == "movie"
    val slugTitle = title.title.trim().replace(" ", "%20")
    return when (rating.provider.lowercase(Locale.ROOT)) {
        "imdb" -> title.imdbId?.let { "https://www.imdb.com/title/$it/" }
        "tmdb" -> title.tmdbId?.let { "https://www.themoviedb.org/${if (isMovie) "movie" else "tv"}/$it" }
        "trakt" -> title.imdbId?.let { "https://trakt.tv/${if (isMovie) "movies" else "shows"}/$it" }
        "anilist" -> title.anilistId?.let { "https://anilist.co/anime/$it" }
        "mal" -> title.malId?.let { "https://myanimelist.net/anime/$it" }
        "tvdb" -> title.tvdbId?.let { "https://thetvdb.com/dereferrer/series/$it" }
        "tvmaze" -> "https://www.tvmaze.com/search?q=$slugTitle"
        "kitsu" -> "https://kitsu.io/anime?text=$slugTitle"
        "simkl" -> title.imdbId?.let { "https://simkl.com/search/?q=$it" } ?: "https://simkl.com/search/?q=$slugTitle"
        "mdblist" -> title.imdbId?.let { "https://mdblist.com/${if (isMovie) "movie" else "show"}/$it" }
        "letterboxd" -> title.imdbId?.let { "https://letterboxd.com/imdb/$it" } ?: "https://letterboxd.com/search/$slugTitle/"
        "bangumi" -> "https://bgm.tv/subject_search/$slugTitle"
        "shikimori" -> title.malId?.let { "https://shikimori.one/animes/$it" } ?: "https://shikimori.one/animes?search=$slugTitle"
        "rotten_tomatoes" -> "https://www.rottentomatoes.com/search?search=$slugTitle"
        "metacritic" -> "https://www.metacritic.com/search/$slugTitle/"
        else -> null
    }
}
