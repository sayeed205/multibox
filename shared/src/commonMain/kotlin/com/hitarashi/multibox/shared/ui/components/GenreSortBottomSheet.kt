@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hitarashi.multibox.shared.presentation.viewmodel.SortOption
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_g_cd_selected
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_album
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_artist
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_by
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_shuffle
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_title
import multibox.shared.generated.resources.presentation_batch_g_genre_sort_title_opt
import org.jetbrains.compose.resources.stringResource

@Composable
fun GenreSortBottomSheet(
    onDismiss: () -> Unit,
    currentSort: SortOption,
    onSortSelected: (SortOption) -> Unit,
    onShuffle: () -> Unit,
    headerContent: @Composable (() -> Unit)? = null
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .padding(bottom = 48.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(Res.string.presentation_batch_g_genre_sort_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onShuffle,
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = AbsoluteSmoothCornerShape(16.dp, 60)
                ) {
                    SymbolIcon(MaterialSymbols.Shuffle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    TightWrapText(
                        text = stringResource(Res.string.presentation_batch_g_genre_sort_shuffle),
                        modifier = Modifier.padding(end = 4.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 2,
                        lineHeight = 22.sp,
                    )
                }
            }

            if (headerContent != null) {
                Spacer(modifier = Modifier.height(16.dp))
                headerContent()
            }

            Spacer(modifier = Modifier.height(32.dp))

            Text(
                text = stringResource(Res.string.presentation_batch_g_genre_sort_by),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            val items = listOf(
                Triple(SortOption.ARTIST, stringResource(Res.string.presentation_batch_g_genre_sort_artist), MaterialSymbols.Person),
                Triple(SortOption.ALBUM, stringResource(Res.string.presentation_batch_g_genre_sort_album), MaterialSymbols.Album),
                Triple(SortOption.TITLE, stringResource(Res.string.presentation_batch_g_genre_sort_title_opt), MaterialSymbols.SortByAlpha)
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                items.forEachIndexed { index, (option, label, symbol) ->
                    val isSelected = currentSort == option
                    SegmentedListItem(
                        selected = isSelected,
                        onClick = { onSortSelected(option) },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = items.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            leadingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedLeadingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedTrailingContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = {
                            SymbolIcon(
                                symbol = symbol,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        trailingContent = if (isSelected) {
                            {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Check,
                                    contentDescription = stringResource(Res.string.presentation_batch_g_cd_selected),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            null
                        }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}
