package com.hitarashi.multibox.shared.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.home_option_dj_mashup
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeOptionsBottomSheet(
    onNavigateToMashup: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.padding(bottom = 32.dp)) {
        ListItem(
            headlineContent = { Text(stringResource(Res.string.home_option_dj_mashup)) },
            leadingContent = {
                SymbolIcon(
                    symbol = MaterialSymbols.Equalizer,
                    contentDescription = stringResource(Res.string.home_option_dj_mashup)
                )
            },
            modifier = Modifier
                .padding(20.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onNavigateToMashup)
        )
    }
}
