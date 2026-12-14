@file:OptIn(ExperimentalMaterial3Api::class)

package com.hitarashi.multibox.shared.ui.components.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.size.Size
import com.hitarashi.multibox.core.playback.PlaybackRepeatMode
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.components.ArtistLineWithOfflineBadge
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_save
import multibox.shared.generated.resources.cd_clear_search
import multibox.shared.generated.resources.cd_close
import multibox.shared.generated.resources.presentation_batch_b_select_all
import multibox.shared.generated.resources.presentation_batch_e_cd_sleep_timer
import multibox.shared.generated.resources.presentation_batch_e_cd_toggle_repeat
import multibox.shared.generated.resources.presentation_batch_e_cd_toggle_shuffle
import multibox.shared.generated.resources.presentation_batch_e_deselect_all
import multibox.shared.generated.resources.presentation_batch_e_enter_playlist_name
import multibox.shared.generated.resources.presentation_batch_e_n_songs_selected
import multibox.shared.generated.resources.presentation_batch_e_next_up
import multibox.shared.generated.resources.presentation_batch_e_no_songs_match_query
import multibox.shared.generated.resources.presentation_batch_e_playlist_name_label
import multibox.shared.generated.resources.presentation_batch_e_queue_source_fallback
import multibox.shared.generated.resources.presentation_batch_e_queue_subtitle_empty
import multibox.shared.generated.resources.presentation_batch_e_queue_tracks_lined_up
import multibox.shared.generated.resources.presentation_batch_e_save_as_format
import multibox.shared.generated.resources.presentation_batch_e_save_as_playlist_sheet_title
import multibox.shared.generated.resources.presentation_batch_e_search_songs_to_include_placeholder
import multibox.shared.generated.resources.setcat_playback_speed
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QueueToolbarMenuButton(
    text: String,
    symbol: MaterialSymbol,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current

    Surface(
        modifier = modifier
            .widthIn(min = 184.dp, max = 260.dp)
            .heightIn(min = 48.dp)
            .wrapContentWidth()
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        tonalElevation = 8.dp,
        shadowElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SymbolIcon(
                symbol = symbol,
                contentDescription = text,
                tint = contentColor
            )
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor
            )
        }
    }
}

@Composable
internal fun QueueHeaderSection(
    queueSourceName: String,
    queueCount: Int,
    topPadding: Dp,
    @Suppress("UNUSED_PARAMETER") colorScheme: ColorScheme? = null,
    onLocateCurrentSong: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = 12.dp)
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = 2.dp, bottom = 14.dp)
                .width(42.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(colors.onSurface.copy(alpha = 0.14f))
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            QueueHeader(
                queueSourceName = queueSourceName,
                queueCount = queueCount,
                modifier = Modifier.fillMaxWidth(),
                onLocateCurrentSong = onLocateCurrentSong
            )
        }
    }
}

@Composable
internal fun QueueHeader(
    queueSourceName: String,
    queueCount: Int,
    modifier: Modifier = Modifier,
    onLocateCurrentSong: () -> Unit = {},
    onClose: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                modifier = Modifier.clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onLocateCurrentSong()
                },
                text = stringResource(Res.string.presentation_batch_e_next_up),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = when {
                    queueCount <= 0 -> stringResource(Res.string.presentation_batch_e_queue_subtitle_empty)
                    else -> pluralStringResource(
                        Res.plurals.presentation_batch_e_queue_tracks_lined_up,
                        queueCount,
                        queueCount
                    )
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            QueueSourceBadge(
                queueSourceName = queueSourceName
            )
            if (onClose != null) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(36.dp)
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Close,
                        contentDescription = stringResource(Res.string.cd_close),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun QueueSourceBadge(
    queueSourceName: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.widthIn(max = 190.dp),
        shape = CircleShape,
        color = colors.surfaceContainerHighest.copy(alpha = 0.88f),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SymbolIcon(
                symbol = MaterialSymbols.QueueMusic,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.onSurfaceVariant
            )
            Text(
                text = queueSourceName.ifBlank { stringResource(Res.string.presentation_batch_e_queue_source_fallback) },
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurfaceVariant,
                overflow = TextOverflow.Ellipsis,
                maxLines = 1
            )
        }
    }
}

internal val QueueToolbarButtonSize = 48.dp
internal val QueueToolbarMinEdgeMargin = 8.dp

@Composable
internal fun QueueControlsToolbar(
    isShuffleOn: Boolean,
    repeatMode: Int,
    isTimerActive: State<Boolean>,
    isSpeedModified: State<Boolean>,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onTimerClick: () -> Unit,
    onSpeedClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    )
    val inactiveColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Surface(
        modifier = modifier.fillMaxHeight(),
        shape = AbsoluteSmoothCornerShape(
            cornerRadiusTR = 8.dp,
            smoothnessAsPercentTR = 60,
            cornerRadiusTL = 50.dp,
            smoothnessAsPercentTL = 60,
            cornerRadiusBR = 8.dp,
            smoothnessAsPercentBR = 60,
            cornerRadiusBL = 50.dp,
            smoothnessAsPercentBL = 60
        ),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shadowElevation = 0.dp
    ) {
        BoxWithConstraints(propagateMinConstraints = true) {
            val gap = ((maxWidth - QueueToolbarMinEdgeMargin * 2 - QueueToolbarButtonSize * 4) / 5)
                .coerceIn(0.dp, 12.dp)
            Row(
                modifier = Modifier.padding(horizontal = gap, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                FilledTonalIconButton(
                    onClick = onToggleShuffle,
                    colors = if (isShuffleOn) activeColors else inactiveColors,
                    modifier = Modifier.size(QueueToolbarButtonSize)
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Shuffle,
                        contentDescription = stringResource(Res.string.presentation_batch_e_cd_toggle_shuffle),
                    )
                }
                Spacer(modifier = Modifier.width(gap))
                FilledTonalIconButton(
                    onClick = onToggleRepeat,
                    colors = if (repeatMode != PlaybackRepeatMode.OFF.code) activeColors else inactiveColors,
                    modifier = Modifier.size(QueueToolbarButtonSize)
                ) {
                    val repeatSymbol = when (repeatMode) {
                        PlaybackRepeatMode.ONE.code -> MaterialSymbols.RepeatOne
                        else -> MaterialSymbols.Repeat
                    }
                    SymbolIcon(
                        symbol = repeatSymbol,
                        contentDescription = stringResource(Res.string.presentation_batch_e_cd_toggle_repeat),
                    )
                }
                Spacer(modifier = Modifier.width(gap))
                FilledTonalIconButton(
                    onClick = onTimerClick,
                    colors = if (isTimerActive.value) activeColors else inactiveColors,
                    modifier = Modifier.size(QueueToolbarButtonSize)
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Timer,
                        contentDescription = stringResource(Res.string.presentation_batch_e_cd_sleep_timer),
                    )
                }
                Spacer(modifier = Modifier.width(gap))
                FilledTonalIconButton(
                    onClick = onSpeedClick,
                    colors = if (isSpeedModified.value) activeColors else inactiveColors,
                    modifier = Modifier.size(QueueToolbarButtonSize)
                ) {
                    SymbolIcon(
                        symbol = MaterialSymbols.Speed,
                        contentDescription = stringResource(Res.string.setcat_playback_speed),
                    )
                }
            }
        }
    }
}

@Composable
fun SaveQueueAsPlaylistSheet(
    songs: ImmutableList<Song>,
    defaultName: String,
    onDismiss: () -> Unit,
    onConfirm: (String, Set<String>) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val animatedAlbumCornerRadius = 60.dp
    val albumShape = remember(animatedAlbumCornerRadius) {
        AbsoluteSmoothCornerShape(
            cornerRadiusTL = animatedAlbumCornerRadius,
            smoothnessAsPercentTR = 60,
            cornerRadiusTR = animatedAlbumCornerRadius,
            smoothnessAsPercentBR = 60,
            cornerRadiusBL = animatedAlbumCornerRadius,
            smoothnessAsPercentBL = 60,
            cornerRadiusBR = animatedAlbumCornerRadius,
            smoothnessAsPercentTL = 60
        )
    }

    var playlistName by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(defaultName, selection = TextRange(defaultName.length)))
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val selectedSongIds = remember(songs) {
        mutableStateMapOf<String, Boolean>().apply {
            songs.forEach { put(it.id, true) }
        }
    }

    val filteredSongs = remember(searchQuery, songs) {
        if (searchQuery.isBlank()) songs
        else songs.filter {
            it.title.contains(searchQuery, true) || it.artist.contains(searchQuery, true)
        }
    }

    val hasSelection by remember {
        derivedStateOf { selectedSongIds.any { it.value } }
    }
    val allSelected by remember {
        derivedStateOf { selectedSongIds.isNotEmpty() && selectedSongIds.all { it.value } }
    }

    LaunchedEffect(Unit) {
        delay(250)
        focusRequester.requestFocus()
    }

    PlatformBackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false
        )
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                Column {
                    MediumTopAppBar(
                        title = {
                            Text(
                                modifier = Modifier.padding(start = 4.dp),
                                text = stringResource(Res.string.presentation_batch_e_save_as_playlist_sheet_title),
                                style = MaterialTheme.typography.headlineMedium,
                                fontFamily = RoundedSans,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        navigationIcon = {
                            FilledTonalIconButton(
                                modifier = Modifier.padding(start = 8.dp),
                                onClick = onDismiss,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Close,
                                    contentDescription = stringResource(Res.string.cd_close)
                                )
                            }
                        },
                        actions = {
                            val animatedContainerColor by animateColorAsState(
                                targetValue = if (allSelected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                label = "selectBtnContainer"
                            )
                            val animatedContentColor by animateColorAsState(
                                targetValue = if (allSelected) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurface,
                                label = "selectBtnContent"
                            )
                            val animatedCornerPercent by animateIntAsState(
                                targetValue = if (allSelected) 50 else 15,
                                label = "selectBtnShape"
                            )

                            Surface(
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .height(40.dp)
                                    .clickable {
                                        if (allSelected) {
                                            selectedSongIds.keys.forEach {
                                                selectedSongIds[it] = false
                                            }
                                        } else {
                                            selectedSongIds.keys.forEach {
                                                selectedSongIds[it] = true
                                            }
                                        }
                                    },
                                shape = RoundedCornerShape(animatedCornerPercent),
                                color = animatedContainerColor,
                                contentColor = animatedContentColor
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SymbolIcon(
                                        symbol = if (allSelected) MaterialSymbols.RemoveDone else MaterialSymbols.DoneAll,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = animatedContentColor
                                    )
                                    Text(
                                        text = if (allSelected) {
                                            stringResource(Res.string.presentation_batch_e_deselect_all)
                                        } else {
                                            stringResource(Res.string.presentation_batch_b_select_all)
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = playlistName,
                            onValueChange = { playlistName = it },
                            label = { Text(stringResource(Res.string.presentation_batch_e_playlist_name_label)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                                unfocusedIndicatorColor = Color.Transparent,
                            )
                        )

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(Res.string.presentation_batch_e_search_songs_to_include_placeholder)) },
                            leadingIcon = {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Search,
                                    contentDescription = null
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        SymbolIcon(
                                            symbol = MaterialSymbols.Clear,
                                            contentDescription = stringResource(Res.string.cd_clear_search)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = CircleShape,
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            )
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )
                }
            },
            bottomBar = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.ime)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(16.dp)
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        tonalElevation = 6.dp,
                        shadowElevation = 4.dp,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 12.dp)
                            ) {
                                Text(
                                    text = pluralStringResource(
                                        Res.plurals.presentation_batch_e_n_songs_selected,
                                        selectedSongIds.count { it.value },
                                        selectedSongIds.count { it.value }
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = if (playlistName.text.isNotBlank()) {
                                        stringResource(
                                            Res.string.presentation_batch_e_save_as_format,
                                            playlistName.text
                                        )
                                    } else {
                                        stringResource(Res.string.presentation_batch_e_enter_playlist_name)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                )
                            }

                            Button(
                                onClick = {
                                    if (hasSelection) {
                                        val finalName = playlistName.text.ifBlank { defaultName }
                                        val chosenIds = selectedSongIds
                                            .filterValues { it }
                                            .keys
                                        onConfirm(finalName, chosenIds)
                                        onDismiss()
                                    }
                                },
                                enabled = hasSelection,
                                modifier = Modifier.height(48.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 20.dp)
                            ) {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.action_save))
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding()
                    )
                    .consumeWindowInsets(innerPadding)
                    .imePadding(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (filteredSongs.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SymbolIcon(
                                symbol = MaterialSymbols.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f),
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = stringResource(
                                    Res.string.presentation_batch_e_no_songs_match_query,
                                    searchQuery
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredSongs, key = { it.id }) { song ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(CircleShape)
                                .clickable {
                                    val currentSelection = selectedSongIds[song.id] ?: false
                                    selectedSongIds[song.id] = !currentSelection
                                }
                                .background(
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    shape = CircleShape
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = selectedSongIds[song.id] ?: false,
                                onCheckedChange = { isChecked ->
                                    selectedSongIds[song.id] = isChecked
                                }
                            )
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(
                                        MaterialTheme.colorScheme.surfaceVariant,
                                        CircleShape
                                    )
                            ) {
                                SmartImage(
                                    model = song.albumArtUriString,
                                    contentDescription = song.title,
                                    shape = albumShape,
                                    targetSize = Size(168, 168),
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                ArtistLineWithOfflineBadge(
                                    text = song.displayArtist,
                                    isDownloaded = song.isOfflineDownloaded,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    iconSize = 13.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
