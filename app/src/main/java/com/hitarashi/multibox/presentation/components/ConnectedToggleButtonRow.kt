@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.ImmutableList

/**
 * Single-choice row of Material 3 Expressive connected toggle buttons inside a [ButtonGroup]:
 * the ends are fully rounded, inner corners stay tight, pressing expands the active button with
 * sibling compression physics, and narrow containers automatically spill into an overflow menu.
 */
@Composable
fun ConnectedToggleButtonRow(
    labels: ImmutableList<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    if (scrollable) {
        Row(
            modifier = modifier
                .horizontalScroll(rememberScrollState())
                .padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                ConnectedToggleChipItem(
                    label = label,
                    selected = selected,
                    index = index,
                    totalCount = labels.size,
                    onClick = { onSelect(index) },
                    modifier = Modifier.height(44.dp),
                )
            }
        }
        return
    }

    // Keep minWidth unconstrained on ButtonGroup to avoid M3 1.5.0 overflow measure crash.
    Box(modifier = modifier.padding(contentPadding).widthIn(max = 560.dp)) {
        ButtonGroup(
            overflowIndicator = { menuState ->
                ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
            },
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        ConnectedToggleChipItem(
                            label = label,
                            selected = selected,
                            index = index,
                            totalCount = labels.size,
                            onClick = { onSelect(index) },
                            interactionSource = interactionSource,
                            modifier = Modifier
                                .weight(1f)
                                .animateWidth(interactionSource)
                                .height(48.dp),
                        )
                    },
                    menuContent = { menuState ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            leadingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else {
                                null
                            },
                            onClick = {
                                onSelect(index)
                                menuState.dismiss()
                            }
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun ConnectedToggleChipItem(
    label: String,
    selected: Boolean,
    index: Int,
    totalCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    ToggleButton(
        checked = selected,
        onCheckedChange = { onClick() },
        interactionSource = interactionSource,
        modifier = modifier.semantics { role = Role.RadioButton },
        icon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else {
            null
        },
        shapes = when {
            totalCount <= 1 -> ToggleButtonDefaults.shapesFor(48.dp)
            index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            index == totalCount - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
        },
        colors = ToggleButtonDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            checkedContainerColor = MaterialTheme.colorScheme.primary,
            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
        ),
        elevation = null,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
