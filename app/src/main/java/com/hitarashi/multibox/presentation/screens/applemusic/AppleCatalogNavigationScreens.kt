@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.screens.applemusic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TwoRowsTopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAlbumSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicChartsResult
import com.hitarashi.multibox.core.model.applemusic.AppleMusicCuratorDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicGenre
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicPlaylistSummary
import com.hitarashi.multibox.core.model.applemusic.AppleMusicStationDetail
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import com.hitarashi.multibox.data.applemusic.AppleCatalogRepository
import com.hitarashi.multibox.data.applemusic.ApplePlaylistDetailBundle
import com.hitarashi.multibox.data.applemusic.TelegramDownloadManager
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.repository.MusicRepository
import com.hitarashi.multibox.presentation.components.ClassicalWorkSectionHeader
import com.hitarashi.multibox.presentation.components.MiniPlayerHeight
import com.hitarashi.multibox.presentation.components.SmartImage
import com.hitarashi.multibox.presentation.components.formatMovementTitle
import com.hitarashi.multibox.presentation.navigation.AppleMusicLinkNavigator
import com.hitarashi.multibox.presentation.navigation.Screen
import com.hitarashi.multibox.presentation.navigation.navigateSafely
import com.hitarashi.multibox.presentation.viewmodel.PlayerViewModel
import com.hitarashi.multibox.ui.theme.ShapeCache
import com.hitarashi.multibox.utils.formatDuration
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// region Playlist Detail

@Immutable
data class ApplePlaylistTrackRow(
    val index: Int,
    val track: AppleMusicTrackMetadata,
    val ownedSong: Song?
)

data class ApplePlaylistScreenUiState(
    val bundle: ApplePlaylistDetailBundle? = null,
    val rows: List<ApplePlaylistTrackRow> = emptyList(),
    val ownedSongs: List<Song> = emptyList(),
    val isImporting: Boolean = false,
    val statusBanner: String? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class ApplePlaylistDetailViewModel @Inject constructor(
    private val appleCatalogRepository: AppleCatalogRepository,
    private val musicRepository: MusicRepository,
    private val telegramDownloadManager: TelegramDownloadManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val playlistId: String = savedStateHandle.get<String>("playlistId")
        ?.let(::decodeRouteArg).orEmpty()
    private val storefront: String? = savedStateHandle.get<String>("storefront")
        ?.let(::decodeRouteArg)?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(ApplePlaylistScreenUiState())
    val uiState: StateFlow<ApplePlaylistScreenUiState> = _uiState.asStateFlow()

    init {
        loadPlaylist(forceRefresh = false)
    }

    fun loadPlaylist(forceRefresh: Boolean = true) {
        if (playlistId.isBlank()) {
            _uiState.update { it.copy(isLoading = false, error = "Invalid playlist link.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            val resolved = appleCatalogRepository.resolvePlaylistDetail(
                playlistId = playlistId,
                preferredStorefront = storefront,
                forceRefresh = forceRefresh
            )
            if (resolved == null) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        error = "This playlist could not be loaded (private playlists require Apple Music)."
                    )
                }
                return@launch
            }
            val matchedSongs = resolved.ownedTrackToSongId.values.map { it.toString() }.distinct()
            combine(
                musicRepository.getAudioFiles(),
                appleCatalogRepository.observeOwnedTrackIds()
            ) { allLibrarySongs, _ ->
                val byId = allLibrarySongs.associateBy { it.id }
                val rows = resolved.detail.tracks.mapIndexed { idx, track ->
                    val songId = resolved.ownedTrackToSongId[track.trackId]?.toString()
                    val song = songId?.let { byId[it] }
                    ApplePlaylistTrackRow(index = idx, track = track, ownedSong = song)
                }
                val playable = rows.mapNotNull { it.ownedSong }.distinctBy { it.id }
                ApplePlaylistScreenUiState(
                    bundle = resolved,
                    rows = rows,
                    ownedSongs = playable,
                    isImporting = _uiState.value.isImporting,
                    statusBanner = _uiState.value.statusBanner,
                    isLoading = false,
                    error = null
                )
            }.collect { next ->
                _uiState.value = next
                if (matchedSongs.isEmpty() && next.ownedSongs.isNotEmpty()) {
                    loadPlaylist(forceRefresh = false)
                }
            }
        }
    }

    fun importPlaylist() {
        val detail = _uiState.value.bundle?.detail ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            val result = runCatching { appleCatalogRepository.importApplePlaylist(detail) }.getOrNull()
            val banner = if (result != null) {
                "Saved \"${detail.playlist.name}\" (${result.matchedCount}/${result.totalCount} playable now; remaining tracks auto-link on Telegram upload)."
            } else {
                "Failed to import playlist."
            }
            _uiState.update { state ->
                state.copy(
                    isImporting = false,
                    statusBanner = banner,
                    bundle = state.bundle?.copy(isImported = result != null)
                )
            }
        }
    }

    fun downloadOwnedTracks() {
        val songIds = _uiState.value.ownedSongs
            .filter { it.isTelegramTrack && !it.isOfflineDownloaded }
            .mapNotNull { it.id.toLongOrNull() }
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            val count = telegramDownloadManager.enqueueBatchDownloadBySongIds(songIds)
            _uiState.update {
                it.copy(statusBanner = if (count > 0) "Queued $count owned track(s) for offline download." else "All owned tracks already offline.")
            }
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun ApplePlaylistDetailScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: ApplePlaylistDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val bundle = uiState.bundle
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TwoRowsTopAppBar(
                title = { expanded ->
                    Text(
                        text = bundle?.detail?.playlist?.name ?: "Apple Music Playlist",
                        style = if (expanded) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (expanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                subtitle = { _ ->
                    val plName = bundle?.detail?.playlist?.curatorName ?: bundle?.detail?.curator?.name
                    val count = uiState.rows.size
                    val subtitleText = listOfNotNull(
                        plName?.takeIf { it.isNotBlank() },
                        count.takeIf { it > 0 }?.let { "$it tracks" }
                    ).joinToString(" · ")
                    if (subtitleText.isNotBlank()) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
                expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight,
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    bundle?.detail?.playlist?.url?.let { externalUrl ->
                        IconButton(
                            onClick = { AppleMusicLinkNavigator.openExternally(context, externalUrl) },
                            shapes = IconButtonDefaults.shapes()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open in browser")
                        }
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        when {
            uiState.isLoading && bundle == null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    ContainedLoadingIndicator()
                }
            }
            uiState.error != null && bundle == null -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(uiState.error!!, style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilledTonalButton(
                                onClick = { viewModel.loadPlaylist(forceRefresh = true) },
                                shapes = ButtonDefaults.shapes()
                            ) {
                                Text("Retry")
                            }
                            bundle?.detail?.playlist?.url?.let { external ->
                                Button(
                                    onClick = { AppleMusicLinkNavigator.openExternally(context, external) },
                                    shapes = ButtonDefaults.shapes()
                                ) {
                                    Text("Open in Browser")
                                }
                            }
                        }
                    }
                }
            }
            bundle != null -> {
                val pl = bundle.detail.playlist
                val rows = uiState.rows
                val ownedSongs = uiState.ownedSongs
                val hasWorkGrouping = rows.any { !it.track.workName.isNullOrBlank() }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = innerPadding.calculateTopPadding() + 8.dp,
                        start = 16.dp,
                        end = 16.dp,
                        bottom = MiniPlayerHeight + innerPadding.calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "pl_hero") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SmartImage(
                                model = pl.artworkUrl(900),
                                contentDescription = pl.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(210.dp)
                                    .clip(MaterialTheme.shapes.extraLarge)
                            )
                            val curatorName = pl.curatorName ?: bundle.detail.curator?.name
                            val curatorId = pl.curatorId ?: bundle.detail.curator?.curatorId
                            if (!curatorName.isNullOrBlank()) {
                                FilledTonalButton(
                                    onClick = {
                                        curatorId?.let { id ->
                                            navController.navigateSafely(
                                                Screen.AppleCuratorDetail.createRoute(id, pl.storefront)
                                            )
                                        }
                                    },
                                    enabled = !curatorId.isNullOrBlank(),
                                    shapes = ButtonDefaults.shapes(),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                    Text(curatorName, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            Text(
                                text = "${ownedSongs.size} of ${rows.size} tracks in your library",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val desc = pl.descriptionStandard ?: pl.descriptionShort
                            if (!desc.isNullOrBlank()) {
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val canDownloadOwned = ownedSongs.any { it.isTelegramTrack && !it.isOfflineDownloaded }
                            val playInteraction = remember { MutableInteractionSource() }
                            val shuffleInteraction = remember { MutableInteractionSource() }
                            val importInteraction = remember { MutableInteractionSource() }
                            val downloadInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                ButtonGroup(
                                    overflowIndicator = { menuState ->
                                        ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                                    },
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                if (ownedSongs.isNotEmpty()) {
                                    customItem(
                                        buttonGroupContent = {
                                            Button(
                                                onClick = { playerViewModel.showAndPlaySong(ownedSongs.first(), ownedSongs, pl.name) },
                                                shapes = ButtonDefaults.shapes(),
                                                interactionSource = playInteraction,
                                                modifier = Modifier.animateWidth(playInteraction)
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                                Text("Play", maxLines = 1)
                                            }
                                        },
                                        menuContent = {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                                                text = { Text("Play") },
                                                onClick = { playerViewModel.showAndPlaySong(ownedSongs.first(), ownedSongs, pl.name) }
                                            )
                                        }
                                    )
                                    customItem(
                                        buttonGroupContent = {
                                            FilledTonalButton(
                                                onClick = { playerViewModel.playSongsShuffled(ownedSongs, pl.name, startAtZero = true) },
                                                shapes = ButtonDefaults.shapes(),
                                                interactionSource = shuffleInteraction,
                                                modifier = Modifier.animateWidth(shuffleInteraction)
                                            ) {
                                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                                Text("Shuffle", maxLines = 1)
                                            }
                                        },
                                        menuContent = {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Shuffle, contentDescription = null) },
                                                text = { Text("Shuffle") },
                                                onClick = { playerViewModel.playSongsShuffled(ownedSongs, pl.name, startAtZero = true) }
                                            )
                                        }
                                    )
                                }
                                customItem(
                                    buttonGroupContent = {
                                        FilledTonalButton(
                                            onClick = { viewModel.importPlaylist() },
                                            enabled = !uiState.isImporting,
                                            shapes = ButtonDefaults.shapes(),
                                            interactionSource = importInteraction,
                                            modifier = Modifier.animateWidth(importInteraction)
                                        ) {
                                            Icon(
                                                imageVector = if (bundle.isImported) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                            Text(if (bundle.isImported) "Sync Playlist" else "Import", maxLines = 1)
                                        }
                                    },
                                    menuContent = {
                                        DropdownMenuItem(
                                            leadingIcon = {
                                                Icon(
                                                    if (bundle.isImported) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                                                    contentDescription = null
                                                )
                                            },
                                            text = { Text(if (bundle.isImported) "Sync Playlist" else "Import") },
                                            onClick = { viewModel.importPlaylist() }
                                        )
                                    }
                                )
                                if (canDownloadOwned) {
                                    customItem(
                                        buttonGroupContent = {
                                            FilledTonalButton(
                                                onClick = { viewModel.downloadOwnedTracks() },
                                                shapes = ButtonDefaults.shapes(),
                                                interactionSource = downloadInteraction,
                                                modifier = Modifier.animateWidth(downloadInteraction)
                                            ) {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                                Text("Download", maxLines = 1)
                                            }
                                        },
                                            menuContent = {
                                                DropdownMenuItem(
                                                    leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null) },
                                                    text = { Text("Download Owned Tracks") },
                                                    onClick = { viewModel.downloadOwnedTracks() }
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                            if (uiState.isImporting) {
                                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            if (bundle.isImported) {
                                TextButtonWithNav(
                                    label = "Open in Playlists Library",
                                    onClick = {
                                        navController.navigateSafely(Screen.PlaylistDetail.createRoute(bundle.localPlaylistId))
                                    }
                                )
                            }
                            uiState.statusBanner?.let { msg ->
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }

                    rows.forEachIndexed { idx, row ->
                        val prevWork = rows.getOrNull(idx - 1)?.track?.workName
                        val workName = row.track.workName
                        if (hasWorkGrouping && !workName.isNullOrBlank() && workName != prevWork) {
                            item(key = "pl_work_${idx}_$workName") {
                                val workOwned = rows.drop(idx)
                                    .takeWhile { it.track.workName == workName }
                                    .mapNotNull { it.ownedSong }
                                ClassicalWorkSectionHeader(
                                    workName = workName,
                                    composerName = row.track.composerName ?: row.track.artistName,
                                    movementCount = row.track.movementCount,
                                    onPlayWork = if (workOwned.isNotEmpty()) {
                                        { playerViewModel.showAndPlaySong(workOwned.first(), workOwned, workName) }
                                    } else null,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                )
                            }
                        }
                        item(key = "pl_track_${idx}_${row.track.trackId}") {
                            val track = row.track
                            val ownedSong = row.ownedSong
                            val displayTitle = formatMovementTitle(track.title, track.movementName, track.movementNumber)
                            SegmentedListItem(
                                onClick = {
                                    if (ownedSong != null) {
                                        playerViewModel.showAndPlaySong(ownedSong, ownedSongs, pl.name)
                                    } else if (!track.albumCatalogId.isNullOrBlank()) {
                                        navController.navigateSafely(
                                            Screen.AlbumDetail.createAppleRoute(
                                                appleAlbumId = track.albumCatalogId!!,
                                                highlightTrackId = track.trackId
                                            )
                                        )
                                    } else {
                                        playerViewModel.sendToast("\"${track.title}\" is not in your library yet")
                                    }
                                },
                                shapes = ListItemDefaults.segmentedShapes(index = idx, count = rows.size),
                                colors = ListItemDefaults.segmentedColors(
                                    containerColor = if (ownedSong != null) {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest
                                    }
                                ),
                                leadingContent = {
                                    SmartImage(
                                        model = track.artworkUrl(300),
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                                    )
                                },
                                supportingContent = {
                                    val sub = listOfNotNull(
                                        track.artistName.takeIf { it.isNotBlank() },
                                        track.durationMs.takeIf { it > 0L }?.let { formatDuration(it) }
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                trailingContent = {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (ownedSong != null) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (ownedSong != null) Icons.Rounded.PlayArrow else Icons.Rounded.CloudOff,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (ownedSong != null) "Play" else "Not in library",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                },
                                content = {
                                    Text(
                                        text = displayTitle,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (ownedSong != null) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                                        },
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
    }
}

@Composable
private fun TextButtonWithNav(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) {
        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

// endregion

// region Curator Detail

@HiltViewModel
class AppleCuratorDetailViewModel @Inject constructor(
    private val appleCatalogRepository: AppleCatalogRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val curatorId = savedStateHandle.get<String>("curatorId")?.let(::decodeRouteArg).orEmpty()
    private val storefront = savedStateHandle.get<String>("storefront")?.let(::decodeRouteArg)?.takeIf { it.isNotBlank() }

    private val _detail = MutableStateFlow<AppleMusicCuratorDetail?>(null)
    val detail: StateFlow<AppleMusicCuratorDetail?> = _detail.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        viewModelScope.launch {
            _isLoading.value = true
            _detail.value = appleCatalogRepository.resolveCuratorDetail(curatorId, storefront)
            _isLoading.value = false
        }
    }
}

@Composable
fun AppleCuratorDetailScreen(
    navController: NavController,
    viewModel: AppleCuratorDetailViewModel = hiltViewModel()
) {
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TwoRowsTopAppBar(
                title = { expanded ->
                    Text(
                        text = detail?.curator?.name ?: "Apple Music Curator",
                        style = if (expanded) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                subtitle = { _ ->
                    val plCount = detail?.playlists?.size ?: 0
                    if (plCount > 0) {
                        Text(
                            text = "$plCount curated playlists",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
                expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight,
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
            detail == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Curator details unavailable.")
            }
            else -> {
                val cur = detail!!.curator
                val playlists = detail!!.playlists
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = padding.calculateTopPadding() + 12.dp,
                        start = 16.dp,
                        end = 16.dp,
                        bottom = MiniPlayerHeight + padding.calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    item(key = "cur_header") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SmartImage(
                                model = cur.artworkUrl(800),
                                contentDescription = cur.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(160.dp).clip(ShapeCache.expressiveAvatar)
                            )
                            val notes = cur.editorialNotesStandard ?: cur.editorialNotesShort
                            if (!notes.isNullOrBlank()) {
                                Text(notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    itemsIndexed(playlists, key = { _, it -> it.playlistId }) { idx, pl ->
                        SegmentedListItem(
                            onClick = {
                                navController.navigateSafely(
                                    Screen.ApplePlaylistDetail.createRoute(pl.playlistId, pl.storefront)
                                )
                            },
                            shapes = ListItemDefaults.segmentedShapes(index = idx, count = playlists.size),
                            colors = ListItemDefaults.segmentedColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            leadingContent = {
                                SmartImage(
                                    model = pl.artworkUrl(400),
                                    contentDescription = pl.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(60.dp).clip(RoundedCornerShape(14.dp))
                                )
                            },
                            supportingContent = {
                                (pl.descriptionShort ?: pl.curatorName)?.let { sub ->
                                    Text(sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            },
                            content = {
                                Text(
                                    text = pl.name,
                                    fontWeight = FontWeight.SemiBold,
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
}

// endregion

// region Charts & Genres

data class AppleChartsUiState(
    val genres: List<AppleMusicGenre> = emptyList(),
    val selectedGenreId: String? = null,
    val charts: AppleMusicChartsResult = AppleMusicChartsResult(),
    val ownedTrackIds: Map<String, Long> = emptyMap(),
    val isLoading: Boolean = true
)

@HiltViewModel
class AppleChartsViewModel @Inject constructor(
    private val appleCatalogRepository: AppleCatalogRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val initialGenreId: String? = savedStateHandle.get<String>("genreId")?.let(::decodeRouteArg)
        ?.takeIf { it.isNotBlank() }
        ?: if (savedStateHandle.get<Boolean>("classical") == true) "5" else null
    private val storefront: String? = savedStateHandle.get<String>("storefront")?.let(::decodeRouteArg)?.takeIf { it.isNotBlank() }

    private val _uiState = MutableStateFlow(AppleChartsUiState(selectedGenreId = initialGenreId, isLoading = true))
    val uiState: StateFlow<AppleChartsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val genres = appleCatalogRepository.resolveGenres(storefront)
            _uiState.update { it.copy(genres = genres) }
            loadGenre(initialGenreId)
        }
    }

    fun selectGenre(genreId: String?) {
        viewModelScope.launch {
            loadGenre(genreId)
        }
    }

    private suspend fun loadGenre(genreId: String?) {
        _uiState.update { it.copy(selectedGenreId = genreId, isLoading = true) }
        val result = appleCatalogRepository.resolveCharts(genreId = genreId, limit = 25, preferredStorefront = storefront)
        val matched = appleCatalogRepository.matchAppleTracksToOwnedSongIds(result.songs)
        _uiState.update {
            it.copy(
                charts = result,
                ownedTrackIds = matched,
                isLoading = false
            )
        }
    }
}

private enum class ChartsSectionTab(val label: String) {
    ALBUMS("Albums"),
    PLAYLISTS("Playlists"),
    SONGS("Songs")
}

@Composable
fun AppleChartsScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: AppleChartsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableStateOf(ChartsSectionTab.ALBUMS) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val genresForFilter = remember(uiState.genres) {
        val base = listOf(AppleMusicGenre("5", "Classical"), AppleMusicGenre("1269", "Indian Classical"))
        val merged = LinkedHashMap<String, AppleMusicGenre>()
        base.forEach { merged[it.genreId] = it }
        uiState.genres.filterNot { it.genreId == "34" }.forEach { merged[it.genreId] = it }
        merged.values.toList()
    }
    val activeGenreLabel = remember(uiState.selectedGenreId, genresForFilter) {
        uiState.selectedGenreId?.let { id ->
            genresForFilter.firstOrNull { it.genreId == id }?.name
        } ?: "Top Charts"
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TwoRowsTopAppBar(
                title = { expanded ->
                    Text(
                        text = if (uiState.selectedGenreId == "5") "Classical & Essential Works" else "Apple Music Charts & Genres",
                        style = if (expanded) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = if (expanded) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                subtitle = { _ ->
                    Text(
                        text = "$activeGenreLabel · Apple Music Catalog",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
                expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight,
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding())
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val selected = uiState.selectedGenreId == null
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { viewModel.selectGenre(null) },
                        shapes = ToggleButtonDefaults.shapesFor(38.dp),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = "Top Charts",
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
                itemsIndexed(genresForFilter, key = { _, g -> g.genreId }) { _, genre ->
                    val selected = uiState.selectedGenreId == genre.genreId
                    ToggleButton(
                        checked = selected,
                        onCheckedChange = { viewModel.selectGenre(genre.genreId) },
                        shapes = ToggleButtonDefaults.shapesFor(38.dp),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = genre.name,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
            ) {
                ChartsSectionTab.entries.forEachIndexed { idx, tab ->
                    ToggleButton(
                        checked = selectedTab == tab,
                        onCheckedChange = { selectedTab = tab },
                        shapes = when (idx) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            ChartsSectionTab.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(tab.label, maxLines = 1)
                    }
                }
            }

            if (uiState.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ContainedLoadingIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = MiniPlayerHeight + padding.calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    when (selectedTab) {
                        ChartsSectionTab.ALBUMS -> itemsIndexed(uiState.charts.albums, key = { _, it -> it.albumId }) { idx, album ->
                            ChartCatalogSegmentedItem(
                                title = album.title,
                                subtitle = listOfNotNull(album.artistName, album.releaseDate?.take(4)).joinToString(" · "),
                                artworkUrl = album.artworkUrl(400),
                                badge = "Album",
                                index = idx,
                                totalCount = uiState.charts.albums.size,
                                onClick = { navController.navigateSafely(Screen.AlbumDetail.createAppleRoute(album.albumId)) }
                            )
                        }
                        ChartsSectionTab.PLAYLISTS -> itemsIndexed(uiState.charts.playlists, key = { _, it -> it.playlistId }) { idx, pl ->
                            ChartCatalogSegmentedItem(
                                title = pl.name,
                                subtitle = pl.curatorName ?: "Apple Music",
                                artworkUrl = pl.artworkUrl(400),
                                badge = "Playlist",
                                index = idx,
                                totalCount = uiState.charts.playlists.size,
                                onClick = { navController.navigateSafely(Screen.ApplePlaylistDetail.createRoute(pl.playlistId, pl.storefront)) }
                            )
                        }
                        ChartsSectionTab.SONGS -> itemsIndexed(uiState.charts.songs, key = { idx, s -> "${idx}_${s.trackId}" }) { idx, song ->
                            val owned = song.trackId in uiState.ownedTrackIds
                            ChartCatalogSegmentedItem(
                                title = "${idx + 1}. ${song.title}",
                                subtitle = listOfNotNull(song.artistName, song.albumName).joinToString(" · "),
                                artworkUrl = song.artworkUrl(400),
                                badge = if (owned) "In Library" else "View Album",
                                index = idx,
                                totalCount = uiState.charts.songs.size,
                                highlightedBadge = owned,
                                onClick = {
                                    val albumId = song.albumCatalogId
                                    if (!albumId.isNullOrBlank()) {
                                        navController.navigateSafely(
                                            Screen.AlbumDetail.createAppleRoute(albumId, highlightTrackId = song.trackId)
                                        )
                                    } else {
                                        playerViewModel.sendToast("Album details unavailable")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartCatalogSegmentedItem(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    badge: String,
    index: Int,
    totalCount: Int,
    highlightedBadge: Boolean = false,
    onClick: () -> Unit
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index = index, count = totalCount),
        colors = ListItemDefaults.segmentedColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        leadingContent = {
            SmartImage(
                model = artworkUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
            )
        },
        supportingContent = {
            if (subtitle.isNotBlank()) {
                Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        trailingContent = {
            Surface(
                shape = CircleShape,
                color = if (highlightedBadge) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (highlightedBadge) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        },
        content = {
            Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    )
}

// endregion

// region Station Preview & Browser Fallback

@HiltViewModel
class AppleStationDetailViewModel @Inject constructor(
    private val appleCatalogRepository: AppleCatalogRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    private val stationId = savedStateHandle.get<String>("stationId")?.let(::decodeRouteArg).orEmpty()
    private val storefront = savedStateHandle.get<String>("storefront")?.let(::decodeRouteArg)?.takeIf { it.isNotBlank() }

    private val _station = MutableStateFlow<AppleMusicStationDetail?>(null)
    val station: StateFlow<AppleMusicStationDetail?> = _station.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    init {
        viewModelScope.launch {
            _isLoading.value = true
            _station.value = appleCatalogRepository.resolveStationDetail(stationId, storefront)
            _isLoading.value = false
        }
    }
}

@Composable
fun AppleStationDetailScreen(
    navController: NavController,
    viewModel: AppleStationDetailViewModel = hiltViewModel()
) {
    val station by viewModel.station.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TwoRowsTopAppBar(
                title = { _ -> Text(station?.name ?: "Apple Music Radio", fontWeight = FontWeight.Bold) },
                subtitle = { _ ->
                    Text(
                        text = station?.providerName ?: "Radio Preview",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
                expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight,
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        when {
            isLoading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                ContainedLoadingIndicator()
            }
            station == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Station metadata unavailable.")
            }
            else -> {
                val st = station!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    SmartImage(
                        model = st.artworkUrl(800),
                        contentDescription = st.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(200.dp).clip(MaterialTheme.shapes.extraLarge)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Radio, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(st.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    }
                    st.providerName?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                    (st.editorialNotesStandard ?: st.editorialNotesShort)?.let { notes ->
                        Text(notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            text = "Live Apple Music Radio streams require Apple Music FairPlay DRM. Preview only in MultiBox.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    st.url?.let { external ->
                        Button(
                            onClick = { AppleMusicLinkNavigator.openExternally(context, external) },
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                            Text("Open in Apple Music / Browser")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppleLinkFallbackScreen(
    url: String,
    reason: String,
    navController: NavController
) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TwoRowsTopAppBar(
                title = { _ -> Text("Apple Music Link", fontWeight = FontWeight.Bold) },
                subtitle = { _ ->
                    Text(
                        text = "External link preview",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                collapsedHeight = TopAppBarDefaults.LargeAppBarCollapsedHeight,
                expandedHeight = TopAppBarDefaults.LargeFlexibleAppBarWithSubtitleExpandedHeight,
                navigationIcon = {
                    IconButton(
                        onClick = { navController.popBackStack() },
                        shapes = IconButtonDefaults.shapes()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(reason, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = { AppleMusicLinkNavigator.openExternally(context, url) },
                        shapes = ButtonDefaults.shapes()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                        Text("Open in Browser")
                    }
                }
            }
        }
    }
}

// endregion

private fun decodeRouteArg(raw: String): String =
    if ('%' in raw) runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) else raw
