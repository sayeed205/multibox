@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.ui.theme.RoundedSans

data class CatalogSortOptionSpec(
    val key: String,
    val label: String,
    val shortLabel: String,
    val icon: ImageVector,
    val ascendingHint: String,
    val descendingHint: String,
    val defaultDescending: Boolean = true
) {
    fun directionHint(descending: Boolean): String = if (descending) descendingHint else ascendingHint
}

/**
 * M3 Expressive SplitButton for library/collection headers:
 * leading half shows active direction & label and flips Ascending/Descending in one tap;
 * trailing half opens the full sort bottom sheet.
 */
@Composable
fun CatalogSortSplitButton(
    selectedOption: CatalogSortOptionSpec,
    descending: Boolean,
    sheetExpanded: Boolean,
    onToggleDirection: () -> Unit,
    onOpenOptions: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val directionRotation by animateFloatAsState(
        targetValue = if (descending) 0f else 180f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "sortDirectionArrowRotation"
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (sheetExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "sortChevronRotation"
    )
    val leadingPadding = if (compact) {
        PaddingValues(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)
    } else {
        SplitButtonDefaults.SmallLeadingButtonContentPadding
    }
    val trailingPadding = if (compact) {
        PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    } else {
        SplitButtonDefaults.SmallTrailingButtonContentPadding
    }
    val containerHeight = if (compact) 34.dp else SplitButtonDefaults.SmallContainerHeight

    SplitButtonLayout(
        modifier = modifier,
        leadingButton = {
            SplitButtonDefaults.TonalLeadingButton(
                onClick = onToggleDirection,
                contentPadding = leadingPadding,
                modifier = Modifier.height(containerHeight)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = if (descending) "Sorted descending, tap to reverse" else "Sorted ascending, tap to reverse",
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { rotationZ = directionRotation }
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = selectedOption.shortLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        trailingButton = {
            SplitButtonDefaults.TonalTrailingButton(
                checked = sheetExpanded,
                onCheckedChange = { onOpenOptions() },
                contentPadding = trailingPadding,
                modifier = Modifier.height(containerHeight)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Choose sort criteria",
                    modifier = Modifier
                        .size(18.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }
    )
}

/**
 * M3 Expressive sort ModalBottomSheet combining a connected ToggleButton direction group
 * with SegmentedListItem criteria rows.
 */
@Composable
fun CatalogSortBottomSheet(
    title: String = "Sort by",
    options: List<CatalogSortOptionSpec>,
    selectedKey: String,
    descending: Boolean,
    onSelect: (key: String, descending: Boolean) -> Unit,
    onDirectionChange: (descending: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalSheetState(skipPartiallyExpanded = true)
    var userToggledDirectionInSheet by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = RoundedSans,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 2.dp, bottom = 16.dp)
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                ToggleButton(
                    checked = !descending,
                    onCheckedChange = {
                        userToggledDirectionInSheet = true
                        onDirectionChange(false)
                    },
                    shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Ascending",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (!descending) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }

                ToggleButton(
                    checked = descending,
                    onCheckedChange = {
                        userToggledDirectionInSheet = true
                        onDirectionChange(true)
                    },
                    shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    colors = ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowDownward,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Descending",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (descending) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup()
            ) {
                options.forEachIndexed { index, option ->
                    val isSelected = option.key == selectedKey
                    val effectiveHint = option.directionHint(
                        if (isSelected || userToggledDirectionInSheet) descending else option.defaultDescending
                    )

                    SegmentedListItem(
                        selected = isSelected,
                        onClick = {
                            val nextDirection = when {
                                isSelected -> descending
                                userToggledDirectionInSheet -> descending
                                else -> option.defaultDescending
                            }
                            onSelect(option.key, nextDirection)
                            onDismiss()
                        },
                        shapes = ListItemDefaults.segmentedShapes(index = index, count = options.size),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            leadingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedSupportingContentColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                            selectedLeadingContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedTrailingContentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        leadingContent = {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        supportingContent = {
                            Text(
                                text = effectiveHint,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        trailingContent = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.semantics { role = Role.RadioButton }
                    ) {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
