package com.hitarashi.multibox.shared.ui.components.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.data.model.Lyrics
import com.hitarashi.multibox.lyrics.LyricsTranslationLanguages
import com.hitarashi.multibox.shared.ui.components.ToggleSegmentButton
import com.hitarashi.multibox.shared.ui.components.player.BottomToggleRow
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.action_reset
import multibox.shared.generated.resources.cancel
import multibox.shared.generated.resources.cd_lyrics_align_center
import multibox.shared.generated.resources.cd_lyrics_align_left
import multibox.shared.generated.resources.cd_lyrics_align_right
import multibox.shared.generated.resources.lyrics
import multibox.shared.generated.resources.lyrics_more_adjust_sync
import multibox.shared.generated.resources.lyrics_more_alignment
import multibox.shared.generated.resources.lyrics_more_appearance
import multibox.shared.generated.resources.lyrics_more_auto_translate
import multibox.shared.generated.resources.lyrics_more_auto_translate_subtitle
import multibox.shared.generated.resources.lyrics_more_controls
import multibox.shared.generated.resources.lyrics_more_copy_lyrics
import multibox.shared.generated.resources.lyrics_more_dialog_reset_message
import multibox.shared.generated.resources.lyrics_more_dialog_reset_title
import multibox.shared.generated.resources.lyrics_more_disable_immersive_once
import multibox.shared.generated.resources.lyrics_more_hide_sync_controls
import multibox.shared.generated.resources.lyrics_more_keep_screen_on
import multibox.shared.generated.resources.lyrics_more_show_romanization
import multibox.shared.generated.resources.lyrics_more_show_translations
import multibox.shared.generated.resources.lyrics_more_translate
import multibox.shared.generated.resources.lyrics_more_translate_subtitle
import multibox.shared.generated.resources.lyrics_more_translating
import multibox.shared.generated.resources.lyrics_translate_action
import multibox.shared.generated.resources.lyrics_translate_dialog_title
import multibox.shared.generated.resources.lyrics_translate_search_hint
import multibox.shared.generated.resources.save_lyrics_dialog_title
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LyricsMoreBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState,
    lyrics: Lyrics?,
    showSyncedLyrics: Boolean,
    isSyncControlsVisible: Boolean,
    onSaveLyricsAsLrc: () -> Unit,
    canCopyLyrics: Boolean,
    onCopyLyrics: () -> Unit,
    onSwitchLyrics: (() -> Unit)? = null,
    onResetImportedLyrics: () -> Unit,
    onToggleSyncControls: () -> Unit,
    isImmersiveTemporarilyDisabled: Boolean,
    onSetImmersiveTemporarilyDisabled: (Boolean) -> Unit,
    keepScreenOn: Boolean,
    onKeepScreenOnChange: (Boolean) -> Unit,
    lyricsAlignment: String,
    onLyricsAlignmentChange: (String) -> Unit,
    hasTranslatedLyrics: Boolean,
    hasRomanizedLyrics: Boolean,
    showTranslation: Boolean,
    showRomanization: Boolean,
    onShowTranslationChange: (Boolean) -> Unit,
    onShowRomanizationChange: (Boolean) -> Unit,
    translationTargetLanguageCode: String = LyricsTranslationLanguages.defaultTargetCode(),
    isTranslatingLyrics: Boolean = false,
    onTranslateLyrics: ((String) -> Unit)? = null,
    autoTranslateLyrics: Boolean = false,
    onAutoTranslateLyricsChange: ((Boolean) -> Unit)? = null,
    immersiveLyricsEnabled: Boolean,
    isShuffleEnabled: Boolean,
    repeatMode: Int,
    isFavoriteProvider: () -> Boolean,
    onShuffleToggle: () -> Unit,
    onRepeatToggle: () -> Unit,
    onFavoriteToggle: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onAccentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val navigationBarsPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var showResetDialog by remember { mutableStateOf(false) }
    var showTranslateDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        contentWindowInsets = { WindowInsets.statusBars }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val itemBackgroundColor = contentColor.copy(alpha = 0.08f)

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                    text = stringResource(Res.string.lyrics),
                    color = accentColor,
                    style = MaterialTheme.typography.bodyLargeEmphasized
                )
                if (lyrics != null) {
                    ListItem(
                        content = { Text(stringResource(Res.string.save_lyrics_dialog_title).substringBefore("?")) },
                        leadingContent = {
                            SymbolIcon(symbol = MaterialSymbols.Save, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp))
                            .background(itemBackgroundColor)
                            .clickable {
                                onDismissRequest()
                                onSaveLyricsAsLrc()
                            },
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                            headlineColor = contentColor,
                            leadingIconColor = contentColor
                        )
                    )
                }
                if (canCopyLyrics) {
                    ListItem(
                        content = { Text(stringResource(Res.string.lyrics_more_copy_lyrics)) },
                        leadingContent = {
                            SymbolIcon(symbol = MaterialSymbols.ContentCopy, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(itemBackgroundColor)
                            .clickable {
                                onDismissRequest()
                                onCopyLyrics()
                            },
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                            headlineColor = contentColor,
                            leadingIconColor = contentColor
                        )
                    )
                }

                val resetShape = if (lyrics != null || onSwitchLyrics != null) {
                    RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                } else {
                    RoundedCornerShape(24.dp)
                }

                if (onSwitchLyrics != null) {
                    ListItem(
                        content = { Text("Switch or search lyrics") },
                        leadingContent = {
                            SymbolIcon(symbol = MaterialSymbols.Lyrics, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(itemBackgroundColor)
                            .clickable {
                                onDismissRequest()
                                onSwitchLyrics()
                            },
                        colors = ListItemDefaults.colors(
                            containerColor = Color.Transparent,
                            headlineColor = contentColor,
                            leadingIconColor = contentColor
                        )
                    )
                }

                ListItem(
                    content = { Text("Clear cached lyrics") },
                    leadingContent = {
                        SymbolIcon(symbol = MaterialSymbols.RestartAlt, contentDescription = null)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(resetShape)
                        .background(itemBackgroundColor)
                        .clickable { showResetDialog = true },
                    colors = ListItemDefaults.colors(
                        containerColor = Color.Transparent,
                        headlineColor = contentColor,
                        leadingIconColor = contentColor
                    )
                )
            }

            if (showResetDialog) {
                AlertDialog(
                    onDismissRequest = { showResetDialog = false },
                    title = { Text(stringResource(Res.string.lyrics_more_dialog_reset_title)) },
                    text = { Text(stringResource(Res.string.lyrics_more_dialog_reset_message)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showResetDialog = false
                                onDismissRequest()
                                onResetImportedLyrics()
                            }
                        ) {
                            Text(
                                text = stringResource(Res.string.action_reset),
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showResetDialog = false }) {
                            Text(stringResource(Res.string.cancel), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                    text = stringResource(Res.string.lyrics_more_appearance),
                    color = accentColor,
                    style = MaterialTheme.typography.bodyLargeEmphasized
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(itemBackgroundColor)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(Res.string.lyrics_more_alignment),
                        color = contentColor,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ToggleSegmentButton(
                            modifier = Modifier.weight(1f).height(48.dp),
                            active = lyricsAlignment == "left",
                            activeColor = accentColor,
                            inactiveColor = containerColor,
                            activeContentColor = onAccentColor,
                            inactiveContentColor = contentColor.copy(alpha = 0.78f),
                            activeCornerRadius = 50.dp,
                            onClick = { onLyricsAlignmentChange("left") },
                            symbol = MaterialSymbols.FormatAlignLeft,
                            contentDesc = stringResource(Res.string.cd_lyrics_align_left)
                        )

                        ToggleSegmentButton(
                            modifier = Modifier.weight(1f).height(48.dp),
                            active = lyricsAlignment == "center",
                            activeColor = accentColor,
                            inactiveColor = containerColor,
                            activeContentColor = onAccentColor,
                            inactiveContentColor = contentColor.copy(alpha = 0.78f),
                            activeCornerRadius = 50.dp,
                            onClick = { onLyricsAlignmentChange("center") },
                            symbol = MaterialSymbols.FormatAlignCenter,
                            contentDesc = stringResource(Res.string.cd_lyrics_align_center)
                        )

                        ToggleSegmentButton(
                            modifier = Modifier.weight(1f).height(48.dp),
                            active = lyricsAlignment == "right",
                            activeColor = accentColor,
                            inactiveColor = containerColor,
                            activeContentColor = onAccentColor,
                            inactiveContentColor = contentColor.copy(alpha = 0.78f),
                            activeCornerRadius = 50.dp,
                            onClick = { onLyricsAlignmentChange("right") },
                            symbol = MaterialSymbols.FormatAlignRight,
                            contentDesc = stringResource(Res.string.cd_lyrics_align_right)
                        )
                    }
                }
            }

            val isSyncVisible = showSyncedLyrics
            val isTranslateActionVisible = lyrics != null && onTranslateLyrics != null
            val isAutoTranslateVisible = onAutoTranslateLyricsChange != null
            val isRomanizationVisible = hasRomanizedLyrics
            val isTranslationVisible = hasTranslatedLyrics
            val isImmersiveVisible = showSyncedLyrics && immersiveLyricsEnabled
            val isKeepScreenOnVisible = true

            val visibleControls = buildList {
                if (isSyncVisible) add("sync")
                if (isTranslateActionVisible) add("translate_action")
                if (isAutoTranslateVisible) add("auto_translate")
                if (isRomanizationVisible) add("romanization")
                if (isTranslationVisible) add("show_translation")
                if (isImmersiveVisible) add("immersive")
                if (isKeepScreenOnVisible) add("keep_screen_on")
            }

            if (visibleControls.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
                        text = stringResource(Res.string.lyrics_more_controls),
                        color = accentColor,
                        style = MaterialTheme.typography.bodyLargeEmphasized
                    )

                    if (isSyncVisible) {
                        val shape = lyricsGroupRowShape(visibleControls.indexOf("sync"), visibleControls.size)
                        ListItem(
                            content = {
                                Text(
                                    if (isSyncControlsVisible) {
                                        stringResource(Res.string.lyrics_more_hide_sync_controls)
                                    } else {
                                        stringResource(Res.string.lyrics_more_adjust_sync)
                                    }
                                )
                            },
                            leadingContent = { SymbolIcon(symbol = MaterialSymbols.Tune, contentDescription = null) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(itemBackgroundColor)
                                .clickable {
                                    onDismissRequest()
                                    onToggleSyncControls()
                                },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent,
                                headlineColor = contentColor,
                                leadingIconColor = contentColor
                            )
                        )
                    }

                    if (isTranslateActionVisible) {
                        val shape = lyricsGroupRowShape(visibleControls.indexOf("translate_action"), visibleControls.size)
                        val languageLabel = LyricsTranslationLanguages.displayNameFor(translationTargetLanguageCode)
                        ListItem(
                            content = { Text(stringResource(Res.string.lyrics_more_translate)) },
                            supportingContent = {
                                Text(
                                    if (isTranslatingLyrics) {
                                        stringResource(Res.string.lyrics_more_translating)
                                    } else {
                                        stringResource(Res.string.lyrics_more_translate_subtitle, languageLabel)
                                    },
                                    color = contentColor.copy(alpha = 0.72f)
                                )
                            },
                            leadingContent = { SymbolIcon(symbol = MaterialSymbols.Translate, contentDescription = null) },
                            trailingContent = if (isTranslatingLyrics) {
                                {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = accentColor
                                    )
                                }
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(itemBackgroundColor)
                                .clickable(enabled = !isTranslatingLyrics) {
                                    showTranslateDialog = true
                                },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent,
                                headlineColor = contentColor,
                                leadingIconColor = contentColor
                            )
                        )
                    }

                    if (isAutoTranslateVisible) {
                        val shape = lyricsGroupRowShape(visibleControls.indexOf("auto_translate"), visibleControls.size)
                        val languageLabel = LyricsTranslationLanguages.displayNameFor(translationTargetLanguageCode)
                        val toggleAutoTranslate = onAutoTranslateLyricsChange!!
                        ListItem(
                            content = { Text(stringResource(Res.string.lyrics_more_auto_translate)) },
                            supportingContent = {
                                Text(
                                    stringResource(Res.string.lyrics_more_auto_translate_subtitle, languageLabel),
                                    color = contentColor.copy(alpha = 0.72f)
                                )
                            },
                            leadingContent = { SymbolIcon(symbol = MaterialSymbols.Translate, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = autoTranslateLyrics,
                                    onCheckedChange = toggleAutoTranslate,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = onAccentColor,
                                        checkedTrackColor = accentColor,
                                        uncheckedThumbColor = contentColor,
                                        uncheckedTrackColor = contentColor.copy(alpha = 0.3f)
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(itemBackgroundColor)
                                .clickable { toggleAutoTranslate(!autoTranslateLyrics) },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent,
                                headlineColor = contentColor,
                                leadingIconColor = contentColor
                            )
                        )
                    }

                    if (isRomanizationVisible) {
                        val shape = lyricsGroupRowShape(visibleControls.indexOf("romanization"), visibleControls.size)
                        ListItem(
                            content = { Text(stringResource(Res.string.lyrics_more_show_romanization)) },
                            leadingContent = { SymbolIcon(symbol = MaterialSymbols.Abc, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = showRomanization,
                                    onCheckedChange = onShowRomanizationChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = onAccentColor,
                                        checkedTrackColor = accentColor,
                                        uncheckedThumbColor = contentColor,
                                        uncheckedTrackColor = contentColor.copy(alpha = 0.3f)
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(itemBackgroundColor)
                                .clickable { onShowRomanizationChange(!showRomanization) },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent,
                                headlineColor = contentColor,
                                leadingIconColor = contentColor
                            )
                        )
                    }

                    if (isTranslationVisible) {
                        val shape = lyricsGroupRowShape(visibleControls.indexOf("show_translation"), visibleControls.size)
                        ListItem(
                            content = { Text(stringResource(Res.string.lyrics_more_show_translations)) },
                            leadingContent = { SymbolIcon(symbol = MaterialSymbols.Translate, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = showTranslation,
                                    onCheckedChange = onShowTranslationChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = onAccentColor,
                                        checkedTrackColor = accentColor,
                                        uncheckedThumbColor = contentColor,
                                        uncheckedTrackColor = contentColor.copy(alpha = 0.3f)
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(itemBackgroundColor)
                                .clickable { onShowTranslationChange(!showTranslation) },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent,
                                headlineColor = contentColor,
                                leadingIconColor = contentColor
                            )
                        )
                    }

                    if (isImmersiveVisible) {
                        val shape = lyricsGroupRowShape(visibleControls.indexOf("immersive"), visibleControls.size)
                        ListItem(
                            content = { Text(stringResource(Res.string.lyrics_more_disable_immersive_once)) },
                            leadingContent = { SymbolIcon(symbol = MaterialSymbols.VisibilityOff, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = isImmersiveTemporarilyDisabled,
                                    onCheckedChange = { onSetImmersiveTemporarilyDisabled(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = onAccentColor,
                                        checkedTrackColor = accentColor,
                                        uncheckedThumbColor = contentColor,
                                        uncheckedTrackColor = contentColor.copy(alpha = 0.3f)
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(itemBackgroundColor),
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent,
                                headlineColor = contentColor,
                                leadingIconColor = contentColor
                            )
                        )
                    }

                    if (isKeepScreenOnVisible) {
                        val shape = lyricsGroupRowShape(visibleControls.indexOf("keep_screen_on"), visibleControls.size)
                        ListItem(
                            content = { Text(stringResource(Res.string.lyrics_more_keep_screen_on)) },
                            leadingContent = { SymbolIcon(symbol = MaterialSymbols.BrightnessHigh, contentDescription = null) },
                            trailingContent = {
                                Switch(
                                    checked = keepScreenOn,
                                    onCheckedChange = onKeepScreenOnChange,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = onAccentColor,
                                        checkedTrackColor = accentColor,
                                        uncheckedThumbColor = contentColor,
                                        uncheckedTrackColor = contentColor.copy(alpha = 0.3f)
                                    )
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(itemBackgroundColor)
                                .clickable { onKeepScreenOnChange(!keepScreenOn) },
                            colors = ListItemDefaults.colors(
                                containerColor = Color.Transparent,
                                headlineColor = contentColor,
                                leadingIconColor = contentColor
                            )
                        )
                    }
                }
            }

            if (showTranslateDialog && onTranslateLyrics != null) {
                TranslateLyricsLanguageDialog(
                    initialLanguageCode = translationTargetLanguageCode,
                    isTranslating = isTranslatingLyrics,
                    onDismiss = { showTranslateDialog = false },
                    onConfirmTranslate = { chosenCode ->
                        showTranslateDialog = false
                        onDismissRequest()
                        onTranslateLyrics(chosenCode)
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
            ) {
                BottomToggleRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .padding(horizontal = 20.dp),
                    isShuffleEnabled = isShuffleEnabled,
                    repeatMode = repeatMode,
                    isFavoriteProvider = isFavoriteProvider,
                    onShuffleToggle = onShuffleToggle,
                    onRepeatToggle = onRepeatToggle,
                    onFavoriteToggle = onFavoriteToggle
                )
            }

            Spacer(modifier = Modifier.height(16.dp + navigationBarsPadding))
        }
    }
}

private fun lyricsGroupRowShape(index: Int, totalCount: Int): RoundedCornerShape =
    when {
        totalCount <= 1 -> RoundedCornerShape(24.dp)
        index == 0 -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
        index == totalCount - 1 -> RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
        else -> RoundedCornerShape(8.dp)
    }

@Composable
private fun TranslateLyricsLanguageDialog(
    initialLanguageCode: String,
    isTranslating: Boolean,
    onDismiss: () -> Unit,
    onConfirmTranslate: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCode by remember(initialLanguageCode) {
        mutableStateOf(
            LyricsTranslationLanguages.findByCode(initialLanguageCode)?.code
                ?: LyricsTranslationLanguages.defaultTargetCode()
        )
    }
    val filteredLanguages = remember(searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            LyricsTranslationLanguages.SUPPORTED
        } else {
            LyricsTranslationLanguages.SUPPORTED.filter { lang ->
                lang.name.contains(query, ignoreCase = true) ||
                    lang.code.contains(query, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isTranslating) onDismiss() },
        icon = { SymbolIcon(symbol = MaterialSymbols.Translate, contentDescription = null) },
        title = { Text(stringResource(Res.string.lyrics_translate_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(Res.string.lyrics_translate_search_hint)) },
                    leadingIcon = { SymbolIcon(symbol = MaterialSymbols.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(
                        items = filteredLanguages,
                        key = { it.code }
                    ) { language ->
                        val selected = language.code == selectedCode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedCode = language.code }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { selectedCode = language.code }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = language.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            FilledTonalButton(
                enabled = !isTranslating,
                onClick = { onConfirmTranslate(selectedCode) }
            ) {
                Text(stringResource(Res.string.lyrics_translate_action))
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isTranslating,
                onClick = onDismiss
            ) {
                Text(stringResource(Res.string.cancel))
            }
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        titleContentColor = MaterialTheme.colorScheme.onSurface
    )
}
