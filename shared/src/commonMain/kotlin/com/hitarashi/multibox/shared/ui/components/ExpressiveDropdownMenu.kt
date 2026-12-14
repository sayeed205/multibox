@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

data class DetailHeroMenuAction(
    val label: String,
    val symbol: MaterialSymbol,
    val onClick: () -> Unit,
)

/**
 * Material 3 expressive menu: one or more rounded groups whose items take leading, middle and
 * trailing shapes. [vibrant] switches to the tertiary-based container for menus that sit on
 * prominent UI. Optional [secondaryActions] renders as a separate gapped group per M3E guidelines.
 */
@Composable
fun ExpressiveDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    actions: ImmutableList<DetailHeroMenuAction>,
    modifier: Modifier = Modifier,
    vibrant: Boolean = false,
    secondaryActions: ImmutableList<DetailHeroMenuAction> = persistentListOf(),
) {
    val groups = buildList {
        if (actions.isNotEmpty()) add(actions)
        if (secondaryActions.isNotEmpty()) add(secondaryActions)
    }
    if (groups.isEmpty()) return

    val containerColor = if (vibrant) {
        MenuDefaults.groupVibrantContainerColor
    } else {
        MenuDefaults.groupStandardContainerColor
    }
    val itemColors = if (vibrant) MenuDefaults.itemVibrantColors() else MenuDefaults.itemColors()

    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
    ) {
        groups.forEachIndexed { groupIndex, groupActions ->
            if (groupIndex > 0) {
                Spacer(modifier = Modifier.height(MenuDefaults.GroupSpacing))
            }
            DropdownMenuGroup(
                shapes = MenuDefaults.groupShape(index = groupIndex, count = groups.size),
                containerColor = containerColor,
            ) {
                groupActions.forEachIndexed { index, action ->
                    DropdownMenuItem(
                        onClick = {
                            onDismissRequest()
                            action.onClick()
                        },
                        text = { Text(action.label) },
                        shape = MenuDefaults.itemShape(index = index, count = groupActions.size).shape,
                        leadingIcon = {
                            SymbolIcon(
                                symbol = action.symbol,
                                contentDescription = null,
                                modifier = Modifier.size(MenuDefaults.LeadingIconSize),
                            )
                        },
                        colors = itemColors,
                    )
                }
            }
        }
    }
}
