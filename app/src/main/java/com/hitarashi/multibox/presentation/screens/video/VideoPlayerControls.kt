@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.screens.video

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeMute
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.hitarashi.multibox.core.model.media.MediaSegment
import com.hitarashi.multibox.core.model.media.MediaSegmentKind
import com.hitarashi.multibox.data.database.TelegramMediaStreamEntity
import com.hitarashi.multibox.data.video.VideoCatalogRepository
import com.hitarashi.multibox.presentation.components.rememberModalSheetState
import java.util.Date
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.Chapter
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Full-screen gesture surface for the video player:
 * - Single tap: toggle controls (or flash unlock prompt when locked)
 * - Double tap left/center/right: -10s / play-pause / +10s
 * - Long press: 2.0x temporary speed boost while held
 * - Vertical drag left/right: brightness & volume pill HUD
 * - Horizontal drag: interactive scrub seek preview with delta badge
 */
@Composable
fun BoxScope.VideoPlayerGestureSurface(
    isLocked: Boolean,
    durationMs: Long,
    currentPositionProvider: () -> Long,
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (deltaMs: Long) -> Unit,
    onDoubleTapTogglePlay: () -> Unit,
    onLongPressSpeedChange: (active: Boolean) -> Unit,
    onHorizontalScrubStart: (startPosMs: Long) -> Unit,
    onHorizontalScrubUpdate: (targetPosMs: Long, deltaMs: Long) -> Unit,
    onHorizontalScrubEnd: (targetPosMs: Long) -> Unit,
    onBrightnessDragDelta: (fractionDelta: Float) -> Unit,
    onVolumeDragDelta: (fractionDelta: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var surfaceWidthPx by remember { mutableFloatStateOf(1f) }
    var surfaceHeightPx by remember { mutableFloatStateOf(1f) }
    var isHoldingSpeed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                surfaceWidthPx = size.width.coerceAtLeast(1).toFloat()
                surfaceHeightPx = size.height.coerceAtLeast(1).toFloat()
            }
            .pointerInput(isLocked) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = { offset ->
                        if (isLocked) {
                            onSingleTap()
                            return@detectTapGestures
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val relX = offset.x / surfaceWidthPx
                        when {
                            relX < 0.35f -> onDoubleTapSeek(-10_000L)
                            relX > 0.65f -> onDoubleTapSeek(10_000L)
                            else -> onDoubleTapTogglePlay()
                        }
                    },
                    onLongPress = {
                        if (!isLocked) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isHoldingSpeed = true
                            onLongPressSpeedChange(true)
                        }
                    },
                    onPress = {
                        try {
                            awaitRelease()
                        } finally {
                            if (isHoldingSpeed) {
                                isHoldingSpeed = false
                                onLongPressSpeedChange(false)
                            }
                        }
                    }
                )
            }
            .pointerInput(isLocked, durationMs) {
                if (isLocked) return@pointerInput
                var startPos = 0L
                var accumX = 0f
                detectHorizontalDragGestures(
                    onDragStart = {
                        startPos = currentPositionProvider().coerceAtLeast(0L)
                        accumX = 0f
                        onHorizontalScrubStart(startPos)
                    },
                    onDragEnd = {
                        val deltaMs = ((accumX / surfaceWidthPx) * 90_000f).toLong()
                        val target = (startPos + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
                        onHorizontalScrubEnd(target)
                    },
                    onDragCancel = {
                        onHorizontalScrubEnd(startPos)
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        accumX += dragAmount
                        val maxDur = durationMs.coerceAtLeast(0L)
                        val deltaMs = ((accumX / surfaceWidthPx) * 90_000f).toLong()
                        val target = (startPos + deltaMs).coerceIn(0L, maxDur)
                        onHorizontalScrubUpdate(target, target - startPos)
                    }
                )
            }
            .pointerInput(isLocked) {
                if (isLocked) return@pointerInput
                var isLeftSide = true
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        isLeftSide = offset.x < surfaceWidthPx * 0.5f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val deltaFraction = -dragAmount / (surfaceHeightPx * 0.65f)
                        if (isLeftSide) {
                            onBrightnessDragDelta(deltaFraction)
                        } else {
                            onVolumeDragDelta(deltaFraction)
                        }
                    }
                )
            }
    )
}

@Composable
fun VerticalMeterPill(
    visible: Boolean,
    fraction: Float,
    icon: ImageVector,
    label: String,
    alignStart: Boolean,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    val animatedFill by animateFloatAsState(targetValue = clamped, label = "player_meter_fill")

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInHorizontally { if (alignStart) -it / 2 else it / 2 },
        exit = fadeOut() + slideOutHorizontally { if (alignStart) -it / 2 else it / 2 },
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.Black.copy(alpha = 0.72f),
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
                Box(
                    modifier = Modifier
                        .width(10.dp)
                        .height(116.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(animatedFill)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun PlayerHudPill(
    label: String,
    icon: ImageVector? = null,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
        } else {
            Color.White.copy(alpha = 0.14f)
        },
        contentColor = if (highlighted) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            Color.White
        },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun PlayerTransientBadge(
    text: String,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.76f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                letterSpacing = 0.2.sp
            )
        }
    }
}

@Composable
fun DoubleTapSeekIndicator(
    deltaMs: Long,
    modifier: Modifier = Modifier
) {
    val isForward = deltaMs >= 0L
    val seconds = abs(deltaMs / 1000L)
    PlayerTransientBadge(
        text = if (isForward) "+${seconds}s" else "-${seconds}s",
        icon = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoQualityPickerSheet(
    streams: List<TelegramMediaStreamEntity>,
    activeMessageId: Long?,
    onSelectQuality: (TelegramMediaStreamEntity) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PickerSheetHeader(
                icon = Icons.Rounded.HighQuality,
                title = "Video Quality",
                countLabel = "${streams.size} ${if (streams.size == 1) "source" else "sources"}"
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                itemsIndexed(streams, key = { idx, s -> "${s.telegramMessageId}_$idx" }) { index, stream ->
                    val selected = stream.telegramMessageId == activeMessageId
                    val spec = VideoCatalogRepository.presentVideoStream(stream)
                    SegmentedSheetOptionRow(
                        label = spec.primaryLabel,
                        supportingText = spec.supportingText,
                        sizeLabel = spec.sizeLabel,
                        selected = selected,
                        index = index,
                        count = streams.size,
                        onClick = { onSelectQuality(stream) }
                    )
                }
            }
        }
    }
}

@Composable
fun VideoSpeedPickerSheet(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val speeds = remember { listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Playback Speed", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                speeds.forEach { speed ->
                    val selected = abs(currentSpeed - speed) < 0.01f
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectSpeed(speed) },
                        label = {
                            Text(
                                text = if (speed == 1.0f) "1.0× (Normal)" else "${speed}×",
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun VideoAudioPickerSheet(
    streams: List<TelegramMediaStreamEntity>,
    activeMessageId: Long?,
    onSelectAudio: (TelegramMediaStreamEntity) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PickerSheetHeader(
                icon = Icons.Rounded.Audiotrack,
                title = "Audio Track",
                countLabel = "${streams.size} ${if (streams.size == 1) "track" else "tracks"}"
            )
            if (streams.isEmpty()) {
                Text(
                    text = "No audio tracks available",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val primaryTracks = remember(streams) {
                    streams.filterNot { VideoCatalogRepository.isCommentaryStream(it) }
                }
                val commentaryTracks = remember(streams) {
                    streams.filter { VideoCatalogRepository.isCommentaryStream(it) }
                }
                val hasSplitGroups = primaryTracks.isNotEmpty() && commentaryTracks.isNotEmpty()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                ) {
                    if (hasSplitGroups) {
                        itemsIndexed(primaryTracks, key = { idx, s -> "p_${s.telegramMessageId}_$idx" }) { index, stream ->
                            val spec = VideoCatalogRepository.presentAudioStream(stream)
                            SegmentedSheetOptionRow(
                                label = spec.primaryLabel,
                                supportingText = spec.supportingText,
                                sizeLabel = spec.sizeLabel,
                                selected = stream.telegramMessageId == activeMessageId,
                                index = index,
                                count = primaryTracks.size,
                                onClick = { onSelectAudio(stream) }
                            )
                        }
                        item(key = "audio_commentary_header") {
                            Text(
                                text = "Commentary",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 4.dp)
                            )
                        }
                        itemsIndexed(commentaryTracks, key = { idx, s -> "c_${s.telegramMessageId}_$idx" }) { index, stream ->
                            val spec = VideoCatalogRepository.presentAudioStream(stream)
                            SegmentedSheetOptionRow(
                                label = spec.primaryLabel,
                                supportingText = spec.supportingText,
                                sizeLabel = spec.sizeLabel,
                                selected = stream.telegramMessageId == activeMessageId,
                                index = index,
                                count = commentaryTracks.size,
                                onClick = { onSelectAudio(stream) }
                            )
                        }
                    } else {
                        itemsIndexed(streams, key = { idx, s -> "a_${s.telegramMessageId}_$idx" }) { index, stream ->
                            val spec = VideoCatalogRepository.presentAudioStream(stream)
                            SegmentedSheetOptionRow(
                                label = spec.primaryLabel,
                                supportingText = spec.supportingText,
                                sizeLabel = spec.sizeLabel,
                                selected = stream.telegramMessageId == activeMessageId,
                                index = index,
                                count = streams.size,
                                onClick = { onSelectAudio(stream) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VideoSubtitlePickerSheet(
    subtitleSources: List<TelegramMediaStreamEntity>,
    activeSourceMessageId: Long?,
    embeddedTracks: List<PlayerSubtitleTrack>,
    subtitleScaleIndex: Int,
    onSelectSource: (TelegramMediaStreamEntity) -> Unit,
    onDisableSubtitles: () -> Unit,
    onSelectEmbeddedTrack: (PlayerSubtitleTrack) -> Unit,
    onSelectSubtitleScale: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sizeLabels = remember { listOf("S", "M", "L") }
    val subEnabled = activeSourceMessageId != null &&
        (embeddedTracks.isEmpty() || embeddedTracks.any { it.isSelected })

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.ClosedCaption, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Subtitles", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    sizeLabels.forEachIndexed { idx, tag ->
                        FilterChip(
                            selected = subtitleScaleIndex == idx,
                            onClick = { onSelectSubtitleScale(idx) },
                            label = { Text(tag, fontWeight = FontWeight.SemiBold) },
                            shape = CircleShape
                        )
                    }
                }
            }

            val isMultiTrackContainer = embeddedTracks.size > 1
            if (isMultiTrackContainer && subtitleSources.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subtitleSources.forEach { src ->
                        val selected = src.telegramMessageId == activeSourceMessageId
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSource(src) },
                            label = {
                                Text(
                                    text = friendlySubPackName(src),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }
                }
            }
            val activeSource = subtitleSources.firstOrNull { it.telegramMessageId == activeSourceMessageId }
                ?: subtitleSources.firstOrNull()
            if (isMultiTrackContainer && activeSource != null && activeSource.qualityLabel.isNotBlank()) {
                val activeSize = VideoCatalogRepository.formatStreamFileSize(activeSource.fileSizeBytes)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = activeSource.qualityLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeSize != null) {
                        SizeBadgePill(text = activeSize, selected = false)
                    }
                }
            }

            val listCount = when {
                isMultiTrackContainer && activeSourceMessageId != null -> 1 + embeddedTracks.size
                subtitleSources.isNotEmpty() -> 1 + subtitleSources.size
                else -> 1
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                item(key = "sub_off") {
                    SegmentedSheetOptionRow(
                        label = "Off",
                        supportingText = "Disable subtitles",
                        selected = !subEnabled,
                        index = 0,
                        count = listCount,
                        onClick = onDisableSubtitles
                    )
                }
                if (isMultiTrackContainer && activeSourceMessageId != null) {
                    itemsIndexed(embeddedTracks, key = { idx, t -> "emb_${t.trackIndex}_$idx" }) { index, track ->
                        SegmentedSheetOptionRow(
                            label = track.label,
                            selected = track.isSelected,
                            index = index + 1,
                            count = listCount,
                            onClick = { onSelectEmbeddedTrack(track) }
                        )
                    }
                } else if (subtitleSources.isNotEmpty()) {
                    itemsIndexed(subtitleSources, key = { idx, s -> "sub_${s.telegramMessageId}_$idx" }) { index, src ->
                        val spec = VideoCatalogRepository.presentSubtitleStream(src)
                        SegmentedSheetOptionRow(
                            label = spec.primaryLabel,
                            supportingText = spec.supportingText,
                            sizeLabel = spec.sizeLabel,
                            selected = src.telegramMessageId == activeSourceMessageId && subEnabled,
                            index = index + 1,
                            count = listCount,
                            onClick = { onSelectSource(src) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerSheetHeader(
    icon: ImageVector,
    title: String,
    countLabel: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest
        ) {
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun SizeBadgePill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SegmentedSheetOptionRow(
    label: String,
    selected: Boolean,
    index: Int,
    count: Int,
    onClick: () -> Unit,
    supportingText: String? = null,
    sizeLabel: String? = null
) {
    SegmentedListItem(
        selected = selected,
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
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
        supportingContent = supportingText?.takeIf { it.isNotBlank() }?.let { supporting ->
            {
                Text(
                    text = supporting,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        trailingContent = if (!sizeLabel.isNullOrBlank() || selected) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!sizeLabel.isNullOrBlank()) {
                        SizeBadgePill(text = sizeLabel, selected = selected)
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Done,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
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
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    )
}

fun friendlySubPackName(stream: TelegramMediaStreamEntity): String {
    val name = stream.fileName
    val bracketGroup = Regex("""^\[([^\]]+)]""").find(name)?.groupValues?.getOrNull(1)?.trim()
    if (!bracketGroup.isNullOrBlank()) return bracketGroup
    if (name.contains("ZeroBuild", ignoreCase = true) || stream.fontTitle?.contains("ZeroBuild", ignoreCase = true) == true) {
        return "ZeroBuild"
    }
    val cleanFontTitle = stream.fontTitle?.takeIf {
        it.isNotBlank() && !it.contains("subs,", ignoreCase = true)
    }
    return cleanFontTitle ?: stream.lang?.uppercase() ?: stream.qualityLabel
}

fun formatEndsAtLabel(
    context: android.content.Context,
    currentPosMs: Long,
    durationMs: Long,
    playbackSpeed: Float
): String? {
    if (durationMs <= 0L) return null
    val remainingMs = (durationMs - currentPosMs).coerceAtLeast(0L)
    val scaledRemainingMs = (remainingMs / playbackSpeed.coerceAtLeast(0.25f)).toLong()
    val endTimestamp = System.currentTimeMillis() + scaledRemainingMs
    val formatted = android.text.format.DateFormat.getTimeFormat(context).format(Date(endTimestamp))
    return "Ends at $formatted"
}

/**
 * Chapter entry parsed from embedded container metadata (e.g., Matroska / MP4 chapters).
 */
data class VideoChapter(
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long
)

private val SKIPPABLE_CHAPTER_REGEX = Regex(
    """\b(intro|opening|op|recap|outro|ending|ed|credits|preview)\b""",
    RegexOption.IGNORE_CASE
)

fun isSkippableChapter(title: String): Boolean =
    SKIPPABLE_CHAPTER_REGEX.containsMatchIn(title)

data class VideoSkipAction(
    val label: String,
    val seekToMs: Long? = null,
    val advanceToNextEpisode: Boolean = false
)

fun mergeChaptersAndSegments(
    chapters: List<VideoChapter>,
    segments: List<MediaSegment>
): List<VideoChapter> {
    if (segments.isEmpty()) return chapters
    if (chapters.isEmpty()) {
        return segments.map {
            VideoChapter(title = it.type.displayLabel, startTimeMs = it.startMs, endTimeMs = it.endMs)
        }
    }
    val merged = ArrayList<VideoChapter>(chapters.size + segments.size)
    merged.addAll(chapters)
    for (seg in segments) {
        val dup = chapters.any { kotlin.math.abs(it.startTimeMs - seg.startMs) < 3_000L }
        if (!dup) {
            merged.add(VideoChapter(title = seg.type.displayLabel, startTimeMs = seg.startMs, endTimeMs = seg.endMs))
        }
    }
    return merged.sortedBy { it.startTimeMs }
}

fun resolveVideoSkipAction(
    segments: List<MediaSegment>,
    activeChapter: VideoChapter?,
    activeChapterEndMs: Long,
    currentPosMs: Long,
    durationMs: Long,
    hasNextEpisode: Boolean
): VideoSkipAction? {
    val activeSeg = segments.firstOrNull { seg ->
        seg.type.isSkippable &&
            currentPosMs >= seg.startMs &&
            currentPosMs < seg.endMs &&
            seg.endMs > currentPosMs + 1_000L
    }
    if (activeSeg != null) {
        val hasPostCreditsAfter = segments.any {
            it.type == MediaSegmentKind.POST && it.startMs >= activeSeg.endMs - 2_000L
        }
        val reachesEnd = durationMs > 0L && activeSeg.endMs >= durationMs - 2_000L
        if (hasNextEpisode && reachesEnd && !hasPostCreditsAfter &&
            (activeSeg.type == MediaSegmentKind.ED ||
                activeSeg.type == MediaSegmentKind.CREDITS ||
                activeSeg.type == MediaSegmentKind.PREVIEW)
        ) {
            return VideoSkipAction(label = "Next Episode", advanceToNextEpisode = true)
        }
        return VideoSkipAction(label = "Skip ${activeSeg.type.displayLabel}", seekToMs = activeSeg.endMs)
    }

    if (activeChapter != null && isSkippableChapter(activeChapter.title) && activeChapterEndMs > currentPosMs + 1_000L) {
        return VideoSkipAction(label = "Skip ${activeChapter.title}", seekToMs = activeChapterEndMs)
    }
    return null
}

@androidx.annotation.OptIn(UnstableApi::class)
fun extractChaptersFromTracks(tracks: Tracks): List<VideoChapter> {
    val chapters = ArrayList<VideoChapter>()
    val seen = HashSet<Pair<Long, String>>()
    for (group in tracks.groups) {
        for (trackIndex in 0 until group.length) {
            val metadata = group.getTrackFormat(trackIndex).metadata ?: continue
            for (entryIndex in 0 until metadata.length()) {
                val chapter = metadata.get(entryIndex) as? Chapter ?: continue
                if (chapter.isHidden) continue
                val title = chapter.title?.value?.trim().orEmpty()
                if (title.isEmpty()) continue
                val startMs = chapter.startTimeMs.coerceAtLeast(0L)
                if (seen.add(startMs to title)) {
                    chapters.add(
                        VideoChapter(
                            title = title,
                            startTimeMs = startMs,
                            endTimeMs = chapter.endTimeMs.coerceAtLeast(startMs)
                        )
                    )
                }
            }
        }
    }
    return chapters.sortedBy { it.startTimeMs }
}

/**
 * Subtle vertical boundary markers & segment highlights aligned over the seekbar.
 */
@Composable
fun ChapterSeekBarTicks(
    chapters: List<VideoChapter>,
    durationMs: Long,
    segments: List<MediaSegment> = emptyList(),
    modifier: Modifier = Modifier
) {
    if ((chapters.isEmpty() && segments.isEmpty()) || durationMs <= 0L) return
    val segmentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    Canvas(modifier = modifier.padding(horizontal = 10.dp)) {
        val centerY = size.height / 2f
        val halfTickHeight = 5.dp.toPx()
        val strokePx = 2.dp.toPx()
        segments.forEach { seg ->
            val startFrac = (seg.startMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val endFrac = (seg.endMs.toFloat() / durationMs.toFloat()).coerceIn(startFrac, 1f)
            if (endFrac > startFrac) {
                drawLine(
                    color = segmentColor,
                    start = Offset(size.width * startFrac, centerY),
                    end = Offset(size.width * endFrac, centerY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        chapters.forEach { chapter ->
            if (chapter.startTimeMs <= 0L || chapter.startTimeMs >= durationMs) return@forEach
            val fraction = (chapter.startTimeMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val x = size.width * fraction
            drawLine(
                color = Color.White.copy(alpha = 0.78f),
                start = Offset(x, centerY - halfTickHeight),
                end = Offset(x, centerY + halfTickHeight),
                strokeWidth = strokePx,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
fun VideoChaptersSheet(
    chapters: List<VideoChapter>,
    activeChapter: VideoChapter?,
    onSelectChapter: (VideoChapter) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.List,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Chapters",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = "${chapters.size} parts",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                itemsIndexed(chapters) { index, chapter ->
                    val selected = chapter == activeChapter
                    SegmentedListItem(
                        selected = selected,
                        onClick = { onSelectChapter(chapter) },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = chapters.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTrailingContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = {
                            Surface(
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            ) {
                                Text(
                                    text = formatVideoDuration(chapter.startTimeMs),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        },
                        trailingContent = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Done,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        content = {
                            Text(
                                text = chapter.title.ifBlank { "Chapter ${index + 1}" },
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }
        }
    }
}

/**
 * Embedded subtitle track exposed by Media3 from an `.mks`/`.mkv` container.
 */
data class PlayerSubtitleTrack(
    val trackGroup: TrackGroup,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean
)

@androidx.annotation.OptIn(UnstableApi::class)
fun extractSubtitleTracks(tracks: Tracks): List<PlayerSubtitleTrack> {
    val result = ArrayList<PlayerSubtitleTrack>()
    tracks.groups.forEach { group ->
        if (group.type != C.TRACK_TYPE_TEXT) return@forEach
        for (i in 0 until group.length) {
            val format = group.getTrackFormat(i)
            val lang = format.language?.takeIf { it.isNotBlank() && it != C.LANGUAGE_UNDETERMINED }
            val title = format.label?.takeIf { it.isNotBlank() }
                ?: format.labels.firstOrNull()?.value?.takeIf { it.isNotBlank() }
            val label = when {
                title != null && lang != null && !title.contains(lang, ignoreCase = true) ->
                    "${lang.uppercase()} · $title"
                title != null -> title
                lang != null -> lang.uppercase()
                else -> "Track ${result.size + 1}"
            }
            result += PlayerSubtitleTrack(
                trackGroup = group.mediaTrackGroup,
                trackIndex = i,
                label = label,
                language = lang,
                isSelected = group.isTrackSelected(i)
            )
        }
    }
    return result
}

fun volumeIconFor(fraction: Float): ImageVector = when {
    fraction <= 0.01f -> Icons.AutoMirrored.Rounded.VolumeOff
    fraction < 0.35f -> Icons.AutoMirrored.Rounded.VolumeMute
    fraction < 0.7f -> Icons.AutoMirrored.Rounded.VolumeDown
    else -> Icons.AutoMirrored.Rounded.VolumeUp
}

fun brightnessIconFor(fraction: Float): ImageVector = when {
    fraction < 0.33f -> Icons.Rounded.BrightnessLow
    fraction < 0.66f -> Icons.Rounded.BrightnessMedium
    else -> Icons.Rounded.BrightnessHigh
}

fun formatBrightnessPercent(fraction: Float): String = "${(fraction.coerceIn(0f, 1f) * 100f).roundToInt()}%"

fun formatVideoDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return if (hrs > 0L) "%d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
}
