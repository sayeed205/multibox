package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.data.stats.StatsTimeRange
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import com.hitarashi.multibox.shared.ui.util.mapRecentlyAddedSongs
import com.hitarashi.multibox.shared.ui.util.stringResource as statsRangeStringResource
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.map
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.home_recently_added_title
import multibox.shared.generated.resources.recently_added_empty_subtitle
import multibox.shared.generated.resources.recently_added_empty_title
import org.jetbrains.compose.resources.stringResource

/**
 * Timeline screen showing recently added songs grouped by addition date with range filters.
 */
@Composable
fun RecentlyAddedScreen(
    playerViewModel: SharedPlayerViewModel,
    onBack: () -> Unit,
    onOpenAlbum: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onOpenGenre: (String) -> Unit = {}
) {
    val screenTitle = stringResource(Res.string.home_recently_added_title)
    val offlineModeEnabled by playerViewModel.offlineModeEnabled.collectAsStateWithLifecycle()
    var selectedRange by rememberSaveable { mutableStateOf(StatsTimeRange.ALL) }

    val sourceSongs by remember(playerViewModel) {
        playerViewModel.observeRecentlyAddedSongs(limit = 500)
            .map<List<Song>, List<Song>?> { it }
    }.collectAsStateWithLifecycle(initialValue = null)

    val timelineItems = remember(sourceSongs, selectedRange, offlineModeEnabled) {
        val loaded = sourceSongs ?: return@remember persistentListOf()
        val visible = if (offlineModeEnabled) loaded.filter { it.isPlayableOffline } else loaded
        mapRecentlyAddedSongs(
            songs = visible,
            range = selectedRange
        ).toImmutableList()
    }

    val rangeName = stringResource(selectedRange.statsRangeStringResource()).lowercase()

    SongTimelineScreen(
        title = screenTitle,
        queueName = screenTitle,
        isLoading = sourceSongs == null,
        items = timelineItems,
        selectedRange = selectedRange,
        onRangeSelected = { selectedRange = it },
        emptyTitle = stringResource(Res.string.recently_added_empty_title, rangeName),
        emptySubtitle = stringResource(Res.string.recently_added_empty_subtitle),
        playerViewModel = playerViewModel,
        onBack = onBack,
        onOpenAlbum = onOpenAlbum,
        onOpenArtist = onOpenArtist,
        onOpenGenre = onOpenGenre
    )
}
