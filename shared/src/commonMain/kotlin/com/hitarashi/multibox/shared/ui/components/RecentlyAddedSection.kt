package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.presentation.viewmodel.SharedPlayerViewModel
import kotlinx.collections.immutable.ImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.home_recently_added_open_all_cd
import multibox.shared.generated.resources.home_recently_added_title
import org.jetbrains.compose.resources.stringResource

/**
 * Home section displaying newly added songs using the same 3-row pill carousel as Recently Played.
 */
@Composable
fun RecentlyAddedSection(
    songs: ImmutableList<Song>,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onOpenAllClick: () -> Unit,
    playerViewModel: SharedPlayerViewModel,
    currentSongId: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp),
    modifier: Modifier = Modifier
) {
    SongPillCarouselSection(
        title = stringResource(Res.string.home_recently_added_title),
        songs = songs,
        minSongsToShow = 1,
        onSongClick = onSongClick,
        onSongLongClick = onSongLongClick,
        onOpenAllClick = onOpenAllClick,
        playerViewModel = playerViewModel,
        currentSongId = currentSongId,
        openAllContentDescription = stringResource(Res.string.home_recently_added_open_all_cd),
        contentPadding = contentPadding,
        modifier = modifier
    )
}
