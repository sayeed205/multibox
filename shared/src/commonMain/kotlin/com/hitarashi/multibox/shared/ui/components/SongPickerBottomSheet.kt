@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.model.StorageFilter
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.screens.music.TabAnimation
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import kotlinx.collections.immutable.toImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.cd_clear_search
import multibox.shared.generated.resources.cd_confirm_add_songs
import multibox.shared.generated.resources.library_storage_filter_offline
import multibox.shared.generated.resources.library_storage_filter_online
import multibox.shared.generated.resources.song_picker_action_add
import multibox.shared.generated.resources.song_picker_filter_favorites
import multibox.shared.generated.resources.song_picker_search_label
import multibox.shared.generated.resources.song_picker_title
import org.jetbrains.compose.resources.stringResource

@Composable
fun SongPickerBottomSheet(
    initiallySelectedSongIds: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    playerViewModel: SharedPlayerViewModel
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val selectedSongIds = remember {
        mutableStateMapOf<String, Boolean>().apply {
            initiallySelectedSongIds.forEach { put(it, true) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxSize()
    ) {
        SongPickerContent(
            selectedSongIds = selectedSongIds,
            onConfirm = onConfirm,
            playerViewModel = playerViewModel
        )
    }
}

@Composable
fun SongPickerContent(
    selectedSongIds: MutableMap<String, Boolean>,
    onConfirm: (Set<String>) -> Unit,
    playerViewModel: SharedPlayerViewModel
) {
    val allSongs by playerViewModel.allSongs.collectAsStateWithLifecycle()
    val hasCloudSongs = remember(allSongs) { allSongs.any { it.isTelegramTrack } }
    var storageFilter by remember { mutableStateOf(StorageFilter.OFFLINE) }

    LaunchedEffect(hasCloudSongs) {
        if (!hasCloudSongs && storageFilter != StorageFilter.OFFLINE) {
            storageFilter = StorageFilter.OFFLINE
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    stringResource(Res.string.song_picker_title),
                    style = MaterialTheme.typography.displaySmall,
                    fontFamily = RoundedSans
                )
            }
        },
        bottomBar = {
            if (hasCloudSongs) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val tabs = listOf(
                        StorageFilter.OFFLINE to Res.string.library_storage_filter_offline,
                        StorageFilter.ONLINE to Res.string.library_storage_filter_online
                    )
                    val selectedTabIndex = tabs.indexOfFirst { it.first == storageFilter }.coerceAtLeast(0)

                    PrimaryTabRow(
                        selectedTabIndex = selectedTabIndex,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(5.dp),
                        containerColor = Color.Transparent,
                        divider = {},
                        indicator = {}
                    ) {
                        tabs.forEachIndexed { index, (filter, labelRes) ->
                            TabAnimation(
                                index = index,
                                selectedIndex = selectedTabIndex,
                                onClick = { storageFilter = filter },
                                transformOrigin = if (index == 0) TransformOrigin(0f, 0.5f) else TransformOrigin(1f, 0.5f)
                            ) {
                                Text(
                                    text = stringResource(labelRes),
                                    fontFamily = RoundedSans,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                            }
                        }
                    }

                    FilledIconButton(
                        onClick = { onConfirm(selectedSongIds.filterValues { it }.keys) },
                        modifier = Modifier.size(56.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Check,
                            contentDescription = stringResource(Res.string.cd_confirm_add_songs),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                ) {
                    LargeExtendedFloatingActionButton(
                        onClick = { onConfirm(selectedSongIds.filterValues { it }.keys) },
                        modifier = Modifier.align(Alignment.CenterEnd),
                        shape = RoundedCornerShape(20.dp),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ) {
                        SymbolIcon(
                            symbol = MaterialSymbols.Check,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(Res.string.song_picker_action_add),
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        var searchQuery by remember { mutableStateOf("") }
        var favoritesOnly by remember { mutableStateOf(false) }
        val favoriteIds by playerViewModel.favoriteSongIds.collectAsStateWithLifecycle()

        val filteredSongs = remember(allSongs, storageFilter, favoritesOnly, favoriteIds, searchQuery, hasCloudSongs) {
            val q = searchQuery.trim().lowercase()
            allSongs.asSequence()
                .filter { song ->
                    if (!hasCloudSongs) true
                    else when (storageFilter) {
                        StorageFilter.OFFLINE -> song.isPlayableOffline
                        StorageFilter.ONLINE -> song.isTelegramTrack
                        StorageFilter.ALL -> true
                    }
                }
                .filter { song -> !favoritesOnly || song.id in favoriteIds }
                .filter { song ->
                    q.isEmpty() ||
                        song.title.lowercase().contains(q) ||
                        song.displayArtist.lowercase().contains(q) ||
                        song.album.lowercase().contains(q)
                }
                .toImmutableList()
        }

        val albumShape = remember {
            AbsoluteSmoothCornerShape(cornerRadius = 12.dp, smoothnessAsPercent = 60)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
        ) {
            OutlinedTextField(
                value = searchQuery,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent
                ),
                onValueChange = { searchQuery = it },
                label = { Text(stringResource(Res.string.song_picker_search_label)) },
                leadingIcon = { SymbolIcon(MaterialSymbols.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            SymbolIcon(MaterialSymbols.Close, contentDescription = stringResource(Res.string.cd_clear_search))
                        }
                    }
                },
                shape = CircleShape,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = favoritesOnly,
                    onClick = { favoritesOnly = !favoritesOnly },
                    label = {
                        Text(
                            text = stringResource(Res.string.song_picker_filter_favorites),
                            fontFamily = RoundedSans,
                            fontWeight = if (favoritesOnly) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    shape = if (favoritesOnly) ShapeCache.smooth12 else ShapeCache.smoothPill,
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = favoritesOnly,
                        borderColor = Color.Transparent,
                        selectedBorderColor = Color.Transparent,
                        borderWidth = 0.dp,
                        selectedBorderWidth = 0.dp
                    ),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    leadingIcon = {
                        SymbolIcon(
                            symbol = if (favoritesOnly) MaterialSymbols.Favorite else MaterialSymbols.FavoriteBorder,
                            contentDescription = null,
                            filled = favoritesOnly,
                            modifier = Modifier.size(FilterChipDefaults.IconSize)
                        )
                    }
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = if (hasCloudSongs) 120.dp else 128.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filteredSongs, key = { _, song -> song.id }) { _, song ->
                    val checked = selectedSongIds[song.id] == true
                    val containerColor by animateColorAsState(
                        targetValue = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                        label = "PickerRowContainer"
                    )
                    Surface(
                        shape = ShapeCache.smooth16,
                        color = containerColor,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(ShapeCache.smooth16)
                            .clickable { selectedSongIds[song.id] = !checked }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SmartImage(
                                model = song.albumArtUriString,
                                contentDescription = song.title,
                                shape = albumShape,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(44.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                ArtistLineWithOfflineBadge(
                                    text = song.displayArtist,
                                    isDownloaded = song.isOfflineDownloaded,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    badgeTint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { selectedSongIds[song.id] = it }
                            )
                        }
                    }
                }
            }
        }
    }
}
