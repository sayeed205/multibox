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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import com.hitarashi.multibox.data.video.MediaSeasonSummary
import com.hitarashi.multibox.data.video.MediaTitleWithStreams
import com.hitarashi.multibox.data.video.ResolvedPlaybackBundle
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.data.video.VideoDownloadManager
import com.hitarashi.multibox.presentation.viewmodel.VideoDetailUiState
import com.hitarashi.multibox.presentation.viewmodel.VideoDetailViewModel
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

private data class TrackDropdownOption(
    val key: String,
    val label: String,
    val selected: Boolean,
    val supportingText: String? = null,
    val sizeLabel: String? = null,
    val isSecondary: Boolean = false
)

private data class TrackSelectorRowSpec(
    val label: String,
    val icon: ImageVector,
    val options: List<TrackDropdownOption>,
    val onSelect: (String) -> Unit
)

/**
 * Video quality, audio track, and subtitle M3E segmented dropdown selectors shared by detail screens (movies, shows, anime, and episodes).
 */
@Composable
fun EpisodicTrackSelectorsSection(
    episode: MediaEpisodeGroup,
    bundle: ResolvedPlaybackBundle?,
    onSelectVideoQuality: ((String) -> Unit)? = null,
    onSelectAudioLang: (String) -> Unit,
    onSelectSubLang: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val videoStreams = remember(episode.videoStreams) {
        episode.videoStreams.distinctBy { it.telegramMessageId }
    }
    val audioStreams = remember(episode.audioStreams) {
        episode.audioStreams.distinctBy { it.telegramMessageId }
    }
    val subStreams = remember(episode.subtitleStreams) {
        episode.subtitleStreams.distinctBy { it.telegramMessageId }
    }
    if (videoStreams.size <= 1 && audioStreams.size <= 1 && subStreams.isEmpty()) return

    val rows = buildList {
        if (videoStreams.size > 1 && onSelectVideoQuality != null) {
            val videoOptions = videoStreams.map { stream ->
                val spec = VideoCatalogRepository.presentVideoStream(stream)
                TrackDropdownOption(
                    key = stream.qualityLabel,
                    label = spec.primaryLabel,
                    selected = bundle?.videoStream?.telegramMessageId == stream.telegramMessageId,
                    supportingText = spec.supportingText,
                    sizeLabel = spec.sizeLabel
                )
            }
            add(
                TrackSelectorRowSpec(
                    label = "Video Version",
                    icon = Icons.Rounded.HighQuality,
                    options = videoOptions,
                    onSelect = onSelectVideoQuality
                )
            )
        }
        if (audioStreams.size > 1) {
            val audioOptions = audioStreams.map { stream ->
                val spec = VideoCatalogRepository.presentAudioStream(stream)
                TrackDropdownOption(
                    key = VideoCatalogRepository.trackPreferenceKey(stream),
                    label = spec.primaryLabel,
                    selected = bundle?.audioStream?.telegramMessageId == stream.telegramMessageId ||
                        (bundle?.audioStream?.lang != null && audioStreams.size == 1 && bundle.audioStream.lang == stream.lang),
                    supportingText = spec.supportingText,
                    sizeLabel = spec.sizeLabel,
                    isSecondary = spec.isSecondary
                )
            }
            add(
                TrackSelectorRowSpec(
                    label = "Audio Track",
                    icon = Icons.Rounded.Audiotrack,
                    options = audioOptions,
                    onSelect = onSelectAudioLang
                )
            )
        }
        if (subStreams.isNotEmpty()) {
            val subOptions = buildList {
                add(
                    TrackDropdownOption(
                        key = VideoCatalogRepository.SUB_OFF_SENTINEL,
                        label = "Off",
                        selected = bundle?.subtitleStream == null,
                        supportingText = "No subtitles"
                    )
                )
                subStreams.forEach { stream ->
                    val spec = VideoCatalogRepository.presentSubtitleStream(stream)
                    add(
                        TrackDropdownOption(
                            key = VideoCatalogRepository.trackPreferenceKey(stream),
                            label = spec.primaryLabel,
                            selected = bundle?.subtitleStream?.telegramMessageId == stream.telegramMessageId ||
                                (bundle?.subtitleStream?.lang != null && subStreams.size == 1 && bundle.subtitleStream.lang == stream.lang),
                            supportingText = spec.supportingText,
                            sizeLabel = spec.sizeLabel,
                            isSecondary = spec.isSecondary
                        )
                    )
                }
            }
            add(
                TrackSelectorRowSpec(
                    label = "Subtitles",
                    icon = Icons.Rounded.Subtitles,
                    options = subOptions,
                    onSelect = onSelectSubLang
                )
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        rows.forEachIndexed { index, row ->
            ExpressiveTrackDropdownRow(
                label = row.label,
                icon = row.icon,
                options = row.options,
                index = index,
                count = rows.size,
                onSelect = row.onSelect
            )
        }
    }
}

@Composable
private fun ExpressiveTrackDropdownRow(
    label: String,
    icon: ImageVector,
    options: List<TrackDropdownOption>,
    index: Int,
    count: Int,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorWidthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val activeOption = options.firstOrNull { it.selected } ?: options.firstOrNull() ?: return
    val minPopupWidth = with(density) { anchorWidthPx.toDp() }
    val primaryGroup = options.filterNot { it.isSecondary }
    val secondaryGroup = options.filter { it.isSecondary }
    // M3E guideline: keep a single group inside scrollable menus, split into gapped groups when short.
    val groups = if (primaryGroup.isNotEmpty() && secondaryGroup.isNotEmpty() && options.size <= 6) {
        listOf(primaryGroup, secondaryGroup)
    } else {
        listOf(options)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { anchorWidthPx = it.size.width }
    ) {
        SegmentedListItem(
            selected = expanded,
            onClick = { expanded = true },
            shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
            colors = ListItemDefaults.segmentedColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                overlineContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                trailingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                selectedContentColor = MaterialTheme.colorScheme.onSurface,
                selectedTrailingContentColor = MaterialTheme.colorScheme.primary
            ),
            verticalAlignment = Alignment.CenterVertically,
            leadingContent = {
                Surface(
                    shape = AbsoluteSmoothCornerShape(12.dp, 60),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            overlineContent = {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall
                )
            },
            supportingContent = activeOption.supportingText?.let { supporting ->
                {
                    Text(
                        text = supporting,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            trailingContent = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    activeOption.sizeLabel?.let { size ->
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest
                        ) {
                            Text(
                                text = size,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            content = {
                Text(
                    text = activeOption.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        )

        val scheme = MaterialTheme.colorScheme
        DropdownMenuPopup(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            MaterialTheme(colorScheme = scheme) {
                val widthModifier = if (anchorWidthPx > 0) {
                    Modifier.widthIn(min = minPopupWidth)
                } else {
                    Modifier
                }
                if (groups.size == 1) {
                    DropdownMenuGroup(
                        shapes = MenuDefaults.groupShape(index = 0, count = 1),
                        containerColor = scheme.surfaceContainerHigh
                    ) {
                        Column(
                            modifier = widthModifier
                                .heightIn(max = 320.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            TrackDropdownOptionItems(
                                options = groups.first(),
                                onOptionClick = { key ->
                                    expanded = false
                                    onSelect(key)
                                }
                            )
                        }
                    }
                } else {
                    groups.forEachIndexed { groupIndex, groupOptions ->
                        if (groupIndex > 0) {
                            Spacer(modifier = Modifier.height(MenuDefaults.GroupSpacing))
                        }
                        DropdownMenuGroup(
                            shapes = MenuDefaults.groupShape(index = groupIndex, count = groups.size),
                            containerColor = scheme.surfaceContainerHigh
                        ) {
                            Column(modifier = widthModifier) {
                                TrackDropdownOptionItems(
                                    options = groupOptions,
                                    onOptionClick = { key ->
                                        expanded = false
                                        onSelect(key)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackDropdownOptionItems(
    options: List<TrackDropdownOption>,
    onOptionClick: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val itemColors = MenuDefaults.selectableItemColors(
        textColor = scheme.onSurface,
        containerColor = Color.Transparent,
        leadingIconColor = scheme.onSurfaceVariant,
        trailingContentColor = scheme.onSurfaceVariant,
        selectedTextColor = scheme.onPrimaryContainer,
        selectedContainerColor = scheme.primaryContainer,
        selectedLeadingIconColor = scheme.onPrimaryContainer,
        selectedTrailingContentColor = scheme.onPrimaryContainer
    )
    options.forEachIndexed { index, option ->
        SelectableDropdownMenuItem(
            selected = option.selected,
            onClick = { onOptionClick(option.key) },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = option.label,
                        fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    option.sizeLabel?.let { size ->
                        Text(
                            text = size,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (option.selected) {
                                scheme.onPrimaryContainer.copy(alpha = 0.85f)
                            } else {
                                scheme.onSurfaceVariant
                            }
                        )
                    }
                }
            },
            supportingText = option.supportingText?.let { subtitle ->
                {
                    Text(
                        text = subtitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            },
            selectedLeadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                )
            },
            shapes = MenuDefaults.itemShape(index = index, count = options.size).copy(
                selectedShape = CircleShape
            ),
            colors = itemColors
        )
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
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                ) {
                    qualities.forEachIndexed { index, q ->
                        val selected = chosenQuality == q
                        val sample = remember(targetEpisodes, q) {
                            targetEpisodes.asSequence()
                                .flatMap { it.videoStreams.asSequence() }
                                .firstOrNull { it.qualityLabel == q }
                        }
                        val spec = sample?.let { VideoCatalogRepository.presentVideoStream(it) }
                        val qBytes = remember(targetEpisodes, q) {
                            targetEpisodes.sumOf { ep ->
                                ep.videoStreams.firstOrNull { it.qualityLabel == q }?.fileSizeBytes ?: 0L
                            }
                        }
                        val qSize = VideoCatalogRepository.formatStreamFileSize(qBytes)
                        SegmentedListItem(
                            selected = selected,
                            onClick = { chosenQuality = q },
                            shapes = ListItemDefaults.segmentedShapes(index = index, count = qualities.size),
                            colors = ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                trailingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedSupportingContentColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                selectedTrailingContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            supportingContent = spec?.supportingText?.let { supporting ->
                                {
                                    Text(
                                        text = supporting,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            trailingContent = if (qSize != null || selected) {
                                {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (qSize != null) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                                }
                                            ) {
                                                Text(
                                                    text = qSize,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            content = {
                                Text(
                                    text = spec?.primaryLabel ?: q,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
            }

            if (audioLangs.isNotEmpty()) {
                Text("Audio Tracks", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    audioLangs.forEach { lang ->
                        val active = lang in chosenAudio
                        val aBytes = remember(targetEpisodes, lang) {
                            targetEpisodes.sumOf { ep ->
                                ep.audioStreams.filter { it.lang?.lowercase() == lang }.sumOf { it.fileSizeBytes }
                            }
                        }
                        val aSize = VideoCatalogRepository.formatStreamFileSize(aBytes)
                        val labelText = if (aSize != null) "${lang.uppercase()} • $aSize" else lang.uppercase()
                        FilterChip(
                            selected = active,
                            onClick = {
                                chosenAudio = if (active) chosenAudio - lang else chosenAudio + lang
                            },
                            label = {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        )
                    }
                }
            }

            if (subLangs.isNotEmpty()) {
                Text("Subtitles", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subLangs.forEach { lang ->
                        val active = lang in chosenSubs
                        val sBytes = remember(targetEpisodes, lang) {
                            targetEpisodes.sumOf { ep ->
                                ep.subtitleStreams.filter { it.lang?.lowercase() == lang }.sumOf { it.fileSizeBytes }
                            }
                        }
                        val sSize = VideoCatalogRepository.formatStreamFileSize(sBytes)
                        val labelText = if (sSize != null) "${lang.uppercase()} • $sSize" else lang.uppercase()
                        FilterChip(
                            selected = active,
                            onClick = {
                                chosenSubs = if (active) chosenSubs - lang else chosenSubs + lang
                            },
                            label = {
                                Text(
                                    text = labelText,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                )
                            }
                        )
                    }
                }
            }

            val sizeText = VideoCatalogRepository.formatStreamFileSize(estimatedBytes)
                ?.let { " • $it" }
                .orEmpty()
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
    season: MediaSeasonSummary? = null,
    onSelectArtwork: (MediaArtworkKind, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val availableKinds = remember(season) {
        if (season != null) listOf(MediaArtworkKind.POSTER, MediaArtworkKind.BANNER)
        else MediaArtworkKind.entries
    }
    var activeKind by remember(season) { mutableStateOf(MediaArtworkKind.POSTER) }
    var customUrl by remember(activeKind) { mutableStateOf("") }

    val currentUrlForKind = if (season != null) {
        when (activeKind) {
            MediaArtworkKind.POSTER -> season.posterUrl
            MediaArtworkKind.BANNER, MediaArtworkKind.BACKDROP -> season.bannerUrl
            else -> null
        }
    } else {
        when (activeKind) {
            MediaArtworkKind.POSTER -> media.title.posterUrl
            MediaArtworkKind.BANNER -> media.title.bannerUrl
            MediaArtworkKind.BACKDROP -> media.title.backdropUrl
            MediaArtworkKind.LOGO -> media.title.logoUrl
            MediaArtworkKind.THUMB -> media.title.thumbUrl
        }
    }

    val candidates = remember(media.artworkOptions, season?.artworkOptions, media.title, activeKind) {
        buildList {
            if (season != null) {
                season.artworkOptions.filter { it.kind == activeKind }.forEach { add(it) }
                if (activeKind == MediaArtworkKind.BANNER) {
                    season.artworkOptions.filter { it.kind == MediaArtworkKind.BACKDROP }.forEach { alt ->
                        if (none { it.url == alt.url }) add(alt.copy(kind = activeKind))
                    }
                }
            }
            media.artworkOptions.filter { it.kind == activeKind }.forEach { opt ->
                if (none { it.url == opt.url }) add(opt)
            }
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
                text = if (season != null) "${season.label} Artwork" else "Customize Artwork",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(availableKinds, key = { it.name }) { kind ->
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
                BrandTonalPillButton(
                    label = item.scoreText,
                    brandColor = spec.brandColor,
                    iconRes = spec.iconRes,
                    fallbackIcon = Icons.Rounded.Star,
                    fallbackTint = spec.accentTextColor,
                    contentDescription = spec.displayName,
                    enabled = !targetUrl.isNullOrBlank(),
                    onClick = {
                        if (!targetUrl.isNullOrBlank()) {
                            runCatching { uriHandler.openUri(targetUrl) }
                        }
                    }
                )
            }
        }
    }
}

@Composable
internal fun BrandTonalPillButton(
    label: String,
    brandColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconRes: Int? = null,
    iconUrl: String? = null,
    fallbackIcon: ImageVector = Icons.Rounded.Star,
    fallbackTint: Color = brandColor,
    contentDescription: String? = label
) {
    val context = LocalContext.current
    var remoteIconFailed by remember(iconUrl) { mutableStateOf(false) }

    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = brandColor.copy(alpha = 0.16f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = brandColor.copy(alpha = 0.16f),
            disabledContentColor = MaterialTheme.colorScheme.onSurface
        ),
        contentPadding = PaddingValues(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        modifier = modifier.defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
    ) {
        if (!iconUrl.isNullOrBlank() && !remoteIconFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(iconUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onError = { remoteIconFailed = true },
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
        } else if (iconRes != null) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = contentDescription,
                tint = fallbackTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
    }
}

internal data class ProviderVisualSpec(
    val displayName: String,
    val iconRes: Int?,
    val brandColor: Color,
    val accentTextColor: Color
)

internal fun providerVisualSpec(provider: String): ProviderVisualSpec =
    when (provider.lowercase(Locale.ROOT)) {
        "imdb" -> ProviderVisualSpec("IMDb", R.drawable.ic_provider_imdb, Color(0xFFF5C518), Color(0xFFF5C518))
        "tmdb" -> ProviderVisualSpec("TMDb", R.drawable.ic_provider_tmdb, Color(0xFF01B4E4), Color(0xFF01B4E4))
        "trakt" -> ProviderVisualSpec("Trakt", R.drawable.ic_provider_trakt, Color(0xFF6438D0), Color(0xFF9F7AEA))
        "instagram" -> ProviderVisualSpec("Instagram", R.drawable.ic_provider_instagram, Color(0xFFE1306C), Color(0xFFE1306C))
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
        "mangadex" -> ProviderVisualSpec("MangaDex", R.drawable.ic_provider_mangadex, Color(0xFFFF6740), Color(0xFFFF6740))
        "mangaupdates" -> ProviderVisualSpec("MangaUpdates", R.drawable.ic_provider_mangaupdates, Color(0xFF4E8CC2), Color(0xFF64B5F6))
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

@Composable
fun EpisodicMediaDialogsAndSheets(
    currentMedia: MediaTitleWithStreams,
    uiState: VideoDetailUiState,
    viewModel: VideoDetailViewModel,
    downloadFocusEpisode: MediaEpisodeGroup?,
    showDownloadSheet: Boolean,
    showArtworkSheet: Boolean = false,
    artworkForSelectedSeason: Boolean = false,
    onDismissDownloadSheet: () -> Unit,
    onDismissArtworkSheet: () -> Unit = {}
) {
    if (showDownloadSheet) {
        EpisodicDownloadOptionsSheet(
            media = currentMedia,
            selectedSeason = uiState.selectedSeason,
            focusEpisode = downloadFocusEpisode,
            defaultAudioLang = uiState.primaryBundle?.audioStream?.lang,
            defaultSubLang = uiState.primaryBundle?.subtitleStream?.lang,
            onConfirmDownload = { eps, quality, audios, subs ->
                viewModel.enqueueDownload(eps, quality, audios, subs)
            },
            onDismiss = onDismissDownloadSheet
        )
    }

    if (showArtworkSheet) {
        val targetSeason = uiState.selectedSeasonSummary
        EpisodicArtworkPickerSheet(
            media = currentMedia,
            season = if (artworkForSelectedSeason) targetSeason else null,
            onSelectArtwork = { kind, url ->
                if (artworkForSelectedSeason && targetSeason != null) {
                    viewModel.updateSeasonArtwork(targetSeason.seasonNumber, kind, url)
                } else {
                    viewModel.updateArtwork(kind, url)
                }
            },
            onDismiss = onDismissArtworkSheet
        )
    }
}
