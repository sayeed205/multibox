@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hitarashi.multibox.data.model.Song
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.screens.search.components.GenreIconProvider
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.ShapeCache
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.auth_cd_back
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_next_step
import multibox.shared.generated.resources.presentation_batch_b_add
import multibox.shared.generated.resources.presentation_batch_b_add_custom_genre
import multibox.shared.generated.resources.presentation_batch_b_add_custom_genre_title
import multibox.shared.generated.resources.presentation_batch_b_clear
import multibox.shared.generated.resources.presentation_batch_b_genre_label_format
import multibox.shared.generated.resources.presentation_batch_b_genre_name_label
import multibox.shared.generated.resources.presentation_batch_b_new_genre
import multibox.shared.generated.resources.presentation_batch_b_quick_fill
import multibox.shared.generated.resources.presentation_batch_b_quick_fill_choose_genre
import multibox.shared.generated.resources.presentation_batch_b_quick_fill_select_songs
import multibox.shared.generated.resources.presentation_batch_b_search_songs_label
import multibox.shared.generated.resources.presentation_batch_b_select_all
import multibox.shared.generated.resources.presentation_batch_b_select_a_genre
import org.jetbrains.compose.resources.stringResource

private val QuickFillDefaultGenres = listOf(
    "Pop", "Rock", "Hip-Hop", "Electronic", "Indie", "R&B",
    "Jazz", "Classical", "Alternative", "Metal", "Folk", "Country",
    "Soundtrack", "Ambient", "Chill", "Podcast"
)

@Composable
fun QuickFillDialog(
    visible: Boolean,
    songs: ImmutableList<Song>,
    customGenres: Set<String>,
    onDismiss: () -> Unit,
    onApply: (List<Song>, String) -> Unit,
    onAddCustomGenre: (String) -> Unit
) {
    if (visible) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            QuickFillContent(
                songs = songs,
                customGenres = customGenres,
                onDismiss = onDismiss,
                onApply = onApply,
                onAddCustomGenre = onAddCustomGenre
            )
        }
    }
}

@Composable
private fun QuickFillContent(
    songs: ImmutableList<Song>,
    customGenres: Set<String>,
    onDismiss: () -> Unit,
    onApply: (List<Song>, String) -> Unit,
    onAddCustomGenre: (String) -> Unit
) {
    var step by remember { mutableIntStateOf(0) }
    val selectedSongIds = remember { mutableStateMapOf<String, Boolean>() }
    var selectedGenre by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    PlatformBackHandler(enabled = true) {
        if (step > 0) step-- else onDismiss()
    }

    val filteredSongs = remember(songs, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) songs
        else songs.filter {
            it.title.lowercase().contains(q) ||
                it.displayArtist.lowercase().contains(q) ||
                it.album.lowercase().contains(q)
        }.toImmutableList()
    }

    val hasSelectedSongs = selectedSongIds.values.any { it }
    val isNextEnabled = if (step == 0) hasSelectedSongs else selectedGenre != null

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxSize()) {
            CenterAlignedTopAppBar(
                title = {
                    AnimatedContent(targetState = step, label = "QuickFillTitle") { s ->
                        Text(
                            if (s == 0) stringResource(Res.string.presentation_batch_b_quick_fill_select_songs)
                            else stringResource(Res.string.presentation_batch_b_quick_fill_choose_genre),
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (step > 0) step-- else onDismiss() }) {
                        SymbolIcon(
                            symbol = if (step > 0) MaterialSymbols.ArrowBack else MaterialSymbols.Close,
                            contentDescription = stringResource(Res.string.auth_cd_back)
                        )
                    }
                }
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (step == 0) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent
                            ),
                            label = { Text(stringResource(Res.string.presentation_batch_b_search_songs_label)) },
                            leadingIcon = { SymbolIcon(MaterialSymbols.Search, contentDescription = null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        SymbolIcon(MaterialSymbols.Clear, contentDescription = null)
                                    }
                                }
                            },
                            shape = CircleShape,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )

                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(filteredSongs, key = { _, song -> song.id }) { _, song ->
                                val checked = selectedSongIds[song.id] == true
                                Surface(
                                    shape = ShapeCache.smooth16,
                                    color = if (checked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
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
                                            shape = ShapeCache.smooth12,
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
                                            Text(
                                                text = song.displayArtist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
                } else {
                    GenreValidatorContent(
                        selectedGenre = selectedGenre,
                        customGenres = customGenres,
                        onGenreSelected = { selectedGenre = it },
                        onAddCustomGenre = onAddCustomGenre
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (step == 0) {
                    Row(modifier = Modifier.height(44.dp)) {
                        FilledTonalButton(
                            onClick = { filteredSongs.forEach { selectedSongIds[it.id] = true } },
                            shape = RoundedCornerShape(topStart = 50.dp, bottomStart = 50.dp, topEnd = 4.dp, bottomEnd = 4.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Text(
                                stringResource(Res.string.presentation_batch_b_select_all),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        FilledTonalButton(
                            onClick = { selectedSongIds.clear() },
                            shape = RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp, topEnd = 50.dp, bottomEnd = 50.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Text(
                                stringResource(Res.string.presentation_batch_b_clear),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                } else {
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = selectedGenre?.let {
                            stringResource(Res.string.presentation_batch_b_genre_label_format, it)
                        } ?: stringResource(Res.string.presentation_batch_b_select_a_genre),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                }

                Button(
                    onClick = {
                        if (step == 0) {
                            step = 1
                        } else {
                            val songsToUpdate = songs.filter { selectedSongIds[it.id] == true }
                            val genre = selectedGenre
                            if (songsToUpdate.isNotEmpty() && genre != null) {
                                onApply(songsToUpdate, genre)
                            }
                        }
                    },
                    enabled = isNextEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = CircleShape,
                    modifier = Modifier.height(44.dp)
                ) {
                    Text(
                        text = if (step == 0) stringResource(Res.string.cd_next_step)
                        else stringResource(Res.string.presentation_batch_b_quick_fill),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    SymbolIcon(
                        symbol = if (step == 0) MaterialSymbols.ArrowForward else MaterialSymbols.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun GenreValidatorContent(
    selectedGenre: String?,
    customGenres: Set<String>,
    onGenreSelected: (String) -> Unit,
    onAddCustomGenre: (String) -> Unit
) {
    var showCustomDialog by remember { mutableStateOf(false) }
    val addCustomCd = stringResource(Res.string.presentation_batch_b_add_custom_genre)
    val newGenreLabel = stringResource(Res.string.presentation_batch_b_new_genre)
    val addCustomGenreTitle = stringResource(Res.string.presentation_batch_b_add_custom_genre_title)
    val genreNameLabel = stringResource(Res.string.presentation_batch_b_genre_name_label)
    val addLabel = stringResource(Res.string.presentation_batch_b_add)

    val allGenres = remember(customGenres) {
        (QuickFillDefaultGenres + customGenres).distinct()
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "add_custom_genre") {
            Surface(
                onClick = { showCustomDialog = true },
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = AbsoluteSmoothCornerShape(16.dp, 60),
                modifier = Modifier.height(80.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        SymbolIcon(MaterialSymbols.Add, addCustomCd, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = newGenreLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        items(allGenres, key = { it }) { genre ->
            val isSelected = selectedGenre == genre
            Surface(
                onClick = { onGenreSelected(genre) },
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                shape = AbsoluteSmoothCornerShape(16.dp, 60),
                modifier = Modifier
                    .height(80.dp)
                    .then(
                        if (isSelected) {
                            Modifier.border(
                                width = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                                shape = AbsoluteSmoothCornerShape(16.dp, 60)
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        SymbolIcon(
                            symbol = GenreIconProvider.getGenreSymbol(genre),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = genre,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    if (showCustomDialog) {
        var newGenreName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCustomDialog = false },
            title = { Text(addCustomGenreTitle) },
            text = {
                OutlinedTextField(
                    value = newGenreName,
                    onValueChange = { newGenreName = it },
                    label = { Text(genreNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = newGenreName.trim()
                        if (trimmed.isNotEmpty()) {
                            onAddCustomGenre(trimmed)
                            onGenreSelected(trimmed)
                            showCustomDialog = false
                        }
                    }
                ) { Text(addLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            },
            dismissButton = {
                TextButton(onClick = { showCustomDialog = false }) {
                    Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }
}
