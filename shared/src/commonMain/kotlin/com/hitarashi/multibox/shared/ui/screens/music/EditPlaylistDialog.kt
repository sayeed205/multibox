@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.hitarashi.multibox.shared.ui.screens.music

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hitarashi.multibox.data.model.PlaylistShapeType
import com.hitarashi.multibox.shared.ui.components.SmartImage
import com.hitarashi.multibox.shared.ui.components.rememberOpenFilePickerLauncher
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.platform.PlatformBackHandler
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import com.hitarashi.multibox.shared.ui.shapes.RoundedStarShape
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.theme.withInterfaceFont
import com.hitarashi.multibox.shared.ui.util.resolvePlaylistCoverContentColor
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_f_adjust_cover_hint
import multibox.shared.generated.resources.presentation_batch_f_adjust_cover_title
import multibox.shared.generated.resources.presentation_batch_f_auto_generated_collage
import multibox.shared.generated.resources.presentation_batch_f_background_color
import multibox.shared.generated.resources.presentation_batch_f_cd_add_photo
import multibox.shared.generated.resources.presentation_batch_f_cd_back_or_cancel
import multibox.shared.generated.resources.presentation_batch_f_cd_close
import multibox.shared.generated.resources.presentation_batch_f_change
import multibox.shared.generated.resources.presentation_batch_f_corner_radius
import multibox.shared.generated.resources.presentation_batch_f_curve
import multibox.shared.generated.resources.presentation_batch_f_done
import multibox.shared.generated.resources.presentation_batch_f_edit_playlist
import multibox.shared.generated.resources.presentation_batch_f_icon_symbol
import multibox.shared.generated.resources.presentation_batch_f_pick_image
import multibox.shared.generated.resources.presentation_batch_f_playlist_name_label
import multibox.shared.generated.resources.presentation_batch_f_playlist_name_placeholder
import multibox.shared.generated.resources.presentation_batch_f_remove
import multibox.shared.generated.resources.presentation_batch_f_rotation
import multibox.shared.generated.resources.presentation_batch_f_save
import multibox.shared.generated.resources.presentation_batch_f_scale
import multibox.shared.generated.resources.presentation_batch_f_shape_parameters
import multibox.shared.generated.resources.presentation_batch_f_shape_style
import multibox.shared.generated.resources.presentation_batch_f_sides
import multibox.shared.generated.resources.presentation_batch_f_smoothness
import multibox.shared.generated.resources.presentation_batch_f_tab_default
import multibox.shared.generated.resources.presentation_batch_f_tab_icon
import multibox.shared.generated.resources.presentation_batch_f_tab_image
import org.jetbrains.compose.resources.stringResource

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun EditPlaylistDialog(
    visible: Boolean,
    currentName: String,
    currentImageUri: String?,
    currentColor: Int?,
    currentIconName: String?,
    currentShapeType: PlaylistShapeType?,
    currentShapeDetail1: Float?,
    currentShapeDetail2: Float?,
    currentShapeDetail3: Float?,
    currentShapeDetail4: Float?,
    onDismiss: () -> Unit,
    onSave: (String, String?, Int?, String?, Float, Float, Float, String?, Float?, Float?, Float?, Float?) -> Unit
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = visible

    if (transitionState.currentState || transitionState.targetState) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(initialOffsetY = { it / 6 }) + fadeIn(animationSpec = tween(220)),
                exit = slideOutVertically(targetOffsetY = { it / 6 }) + fadeOut(animationSpec = tween(200)),
                label = "edit_playlist_dialog"
            ) {
                EditPlaylistContent(
                    initialName = currentName,
                    initialImageUri = currentImageUri,
                    initialColor = currentColor,
                    initialIconName = currentIconName,
                    initialShapeType = currentShapeType,
                    initialShapeDetail1 = currentShapeDetail1,
                    initialShapeDetail2 = currentShapeDetail2,
                    initialShapeDetail3 = currentShapeDetail3,
                    initialShapeDetail4 = currentShapeDetail4,
                    onDismiss = onDismiss,
                    onSave = onSave
                )
            }
        }
    }
}

@Composable
fun EditPlaylistContent(
    initialName: String,
    initialImageUri: String?,
    initialColor: Int?,
    initialIconName: String?,
    initialShapeType: PlaylistShapeType?,
    initialShapeDetail1: Float?,
    initialShapeDetail2: Float?,
    initialShapeDetail3: Float?,
    initialShapeDetail4: Float?,
    onDismiss: () -> Unit,
    onSave: (String, String?, Int?, String?, Float, Float, Float, String?, Float?, Float?, Float?, Float?) -> Unit
) {
    var playlistName by remember { mutableStateOf(initialName) }

    var selectedTab by remember {
        mutableStateOf(
            when {
                initialImageUri != null -> 1
                initialColor != null || initialIconName != null -> 2
                else -> 0
            }
        )
    }

    var selectedImageUri by remember { mutableStateOf(initialImageUri) }
    var showCropUi by remember { mutableStateOf(false) }

    var cropScale by remember { mutableFloatStateOf(1f) }
    var cropOffset by remember { mutableStateOf(Offset.Zero) }

    val defaultColor = MaterialTheme.colorScheme.primaryContainer.toArgb()
    var selectedColor by remember { mutableStateOf(initialColor ?: defaultColor) }
    var selectedIconName by remember { mutableStateOf(initialIconName ?: "MusicNote") }

    var selectedShapeType by remember { mutableStateOf(initialShapeType ?: PlaylistShapeType.Circle) }

    var smoothRectCornerRadius by remember { mutableFloatStateOf(initialShapeDetail1 ?: 20f) }
    var smoothRectSmoothness by remember { mutableFloatStateOf(initialShapeDetail2 ?: 60f) }

    var starCurve by remember { mutableDoubleStateOf(initialShapeDetail1?.toDouble() ?: 0.15) }
    var starRotation by remember { mutableFloatStateOf(initialShapeDetail2 ?: 0f) }
    var starScale by remember { mutableFloatStateOf(initialShapeDetail3 ?: 1f) }
    var starSides by remember { mutableIntStateOf(initialShapeDetail4?.toInt() ?: 5) }

    LaunchedEffect(selectedImageUri) {
        if (selectedImageUri == null) {
            cropScale = 1f
            cropOffset = Offset.Zero
        }
    }

    val imagePickerLauncher = rememberOpenFilePickerLauncher(
        mimeTypes = listOf("image/*")
    ) { uri ->
        if (!uri.isNullOrBlank()) {
            selectedImageUri = uri
            cropScale = 1f
            cropOffset = Offset.Zero
            showCropUi = true
            selectedTab = 1
        }
    }

    PlatformBackHandler(enabled = showCropUi) {
        showCropUi = false
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.presentation_batch_f_edit_playlist),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold,
                            textGeometricTransform = TextGeometricTransform(scaleX = 1.2f),
                            fontSize = 24.sp
                        ).withInterfaceFont()
                    )
                },
                navigationIcon = {
                    FilledIconButton(
                        modifier = Modifier.padding(start = 6.dp),
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        onClick = {
                            if (showCropUi) showCropUi = false else onDismiss()
                        }
                    ) {
                        SymbolIcon(
                            symbol = if (showCropUi) MaterialSymbols.ArrowBack else MaterialSymbols.Close,
                            contentDescription = stringResource(
                                if (showCropUi) Res.string.presentation_batch_f_cd_back_or_cancel
                                else Res.string.presentation_batch_f_cd_close
                            )
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        floatingActionButton = {
            if (!showCropUi) {
                MediumExtendedFloatingActionButton(
                    text = { Text(stringResource(Res.string.presentation_batch_f_save)) },
                    icon = { SymbolIcon(MaterialSymbols.Check, contentDescription = null) },
                    onClick = {
                        val imageUriString = if (selectedTab == 1) selectedImageUri else null
                        val color = if (selectedTab == 2) selectedColor else null
                        val icon = if (selectedTab == 2) selectedIconName else null

                        val scale = if (selectedTab == 1) cropScale else 1f
                        val panX = if (selectedTab == 1) cropOffset.x else 0f
                        val panY = if (selectedTab == 1) cropOffset.y else 0f

                        val shapeTypeForSave = if (selectedTab == 2) selectedShapeType.name else null
                        val (d1, d2, d3, d4) = if (selectedTab == 2) {
                            when (selectedShapeType) {
                                PlaylistShapeType.SmoothRect -> Quadruple(smoothRectCornerRadius, smoothRectSmoothness, 0f, 0f)
                                PlaylistShapeType.Star -> Quadruple(starCurve.toFloat(), starRotation, starScale, starSides.toFloat())
                                else -> Quadruple(0f, 0f, 0f, 0f)
                            }
                        } else {
                            Quadruple(null, null, null, null)
                        }

                        onSave(
                            playlistName,
                            imageUriString,
                            color,
                            icon,
                            scale,
                            panX,
                            panY,
                            shapeTypeForSave,
                            d1, d2, d3, d4
                        )
                    },
                    expanded = true,
                    shape = CircleShape,
                    modifier = Modifier
                        .padding(bottom = 8.dp, end = 8.dp)
                        .height(56.dp),
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        },
        containerColor = MaterialTheme.colorScheme.surface
    ) { paddingValues ->
        if (showCropUi) {
            Box(
                modifier = Modifier
                    .padding(top = paddingValues.calculateTopPadding())
                    .fillMaxSize()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                if (!selectedImageUri.isNullOrBlank()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(32.dp))
                        Text(
                            text = stringResource(Res.string.presentation_batch_f_adjust_cover_title),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(Res.string.presentation_batch_f_adjust_cover_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 32.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .padding(16.dp)
                                .clip(RoundedCornerShape(32.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        cropScale = (cropScale * zoom).coerceIn(1f, 3f)
                                        cropOffset += pan
                                    }
                                }
                        ) {
                            SmartImage(
                                model = selectedImageUri,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = cropScale
                                        scaleY = cropScale
                                        translationX = cropOffset.x
                                        translationY = cropOffset.y
                                    }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = { showCropUi = false },
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(24.dp)
                                .height(56.dp),
                            shape = CircleShape
                        ) {
                            SymbolIcon(MaterialSymbols.Check, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.presentation_batch_f_done))
                        }
                    }
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .padding(top = paddingValues.calculateTopPadding())
                .fillMaxSize()
                .imePadding()
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(220))
                },
                label = "preview_transition",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
            ) { targetTab ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when (targetTab) {
                        0 -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(180.dp)
                                        .clip(RoundedCornerShape(32.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SymbolIcon(
                                        symbol = MaterialSymbols.GridView,
                                        contentDescription = null,
                                        size = 80.dp,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                }
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    stringResource(Res.string.presentation_batch_f_auto_generated_collage),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        1 -> {
                            if (!selectedImageUri.isNullOrBlank()) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        modifier = Modifier
                                            .size(180.dp)
                                            .clip(RoundedCornerShape(32.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                            .clickable { showCropUi = true }
                                    ) {
                                        SmartImage(
                                            model = selectedImageUri,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    scaleX = cropScale
                                                    scaleY = cropScale
                                                    translationX = cropOffset.x * 0.4f
                                                    translationY = cropOffset.y * 0.4f
                                                }
                                        )
                                    }
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    ) {
                                        FilledTonalButton(
                                            onClick = { imagePickerLauncher() },
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                            modifier = Modifier.height(40.dp).weight(1f)
                                        ) {
                                            SymbolIcon(MaterialSymbols.AddPhotoAlternate, contentDescription = null, size = 18.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                stringResource(Res.string.presentation_batch_f_change),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Button(
                                            onClick = { selectedImageUri = null },
                                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                            modifier = Modifier.height(40.dp).weight(1f),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = MaterialTheme.colorScheme.onError
                                            )
                                        ) {
                                            SymbolIcon(MaterialSymbols.Delete, contentDescription = null, size = 18.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                stringResource(Res.string.presentation_batch_f_remove),
                                                style = MaterialTheme.typography.labelLarge,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(180.dp)
                                        .clip(RoundedCornerShape(32.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                                        .clickable { imagePickerLauncher() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        SymbolIcon(
                                            symbol = MaterialSymbols.AddPhotoAlternate,
                                            contentDescription = stringResource(Res.string.presentation_batch_f_cd_add_photo),
                                            size = 56.dp,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            stringResource(Res.string.presentation_batch_f_pick_image),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                    }
                                }
                            }
                        }
                        2 -> {
                            AnimatedContent(
                                targetState = selectedShapeType,
                                transitionSpec = {
                                    fadeIn(animationSpec = tween(300)) + scaleIn(initialScale = 0.8f) togetherWith
                                        fadeOut(animationSpec = tween(300)) + scaleOut(targetScale = 0.8f)
                                },
                                label = "shape_transition"
                            ) { currentShapeType ->
                                val currentShape: Shape = when (currentShapeType) {
                                    PlaylistShapeType.Circle -> CircleShape
                                    PlaylistShapeType.SmoothRect -> AbsoluteSmoothCornerShape(
                                        cornerRadiusTL = smoothRectCornerRadius.dp,
                                        smoothnessAsPercentTR = smoothRectSmoothness.toInt(),
                                        cornerRadiusTR = smoothRectCornerRadius.dp,
                                        smoothnessAsPercentTL = smoothRectSmoothness.toInt(),
                                        cornerRadiusBR = smoothRectCornerRadius.dp,
                                        smoothnessAsPercentBR = smoothRectSmoothness.toInt(),
                                        cornerRadiusBL = smoothRectCornerRadius.dp,
                                        smoothnessAsPercentBL = smoothRectSmoothness.toInt()
                                    )
                                    PlaylistShapeType.RotatedPill -> GenericShape { size, _ ->
                                        val w = size.width
                                        val h = size.height
                                        val pillW = w * 0.75f
                                        val offset = (w - pillW) / 2f
                                        addRoundRect(RoundRect(offset, 0f, offset + pillW, h, CornerRadius(pillW / 2f, pillW / 2f)))
                                    }
                                    PlaylistShapeType.Star -> RoundedStarShape(
                                        sides = starSides,
                                        curve = starCurve,
                                        rotation = starRotation
                                    )
                                }

                                val shapeMod = if (currentShapeType == PlaylistShapeType.RotatedPill) Modifier.graphicsLayer(rotationZ = 45f) else Modifier
                                val iconMod = if (currentShapeType == PlaylistShapeType.RotatedPill) Modifier.graphicsLayer(rotationZ = -45f) else Modifier
                                val scaleMod = if (currentShapeType == PlaylistShapeType.Star) Modifier.graphicsLayer(scaleX = starScale, scaleY = starScale) else Modifier

                                Box(
                                    modifier = Modifier
                                        .size(180.dp)
                                        .then(scaleMod)
                                        .then(shapeMod)
                                        .clip(currentShape)
                                        .background(Color(selectedColor)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SymbolIcon(
                                        symbol = resolvePlaylistCoverSymbolForDialog(selectedIconName),
                                        contentDescription = null,
                                        size = 80.dp,
                                        modifier = iconMod,
                                        tint = resolvePlaylistCoverContentColor(selectedColor, MaterialTheme.colorScheme)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    label = { Text(stringResource(Res.string.presentation_batch_f_playlist_name_label)) },
                    placeholder = { Text(stringResource(Res.string.presentation_batch_f_playlist_name_placeholder)) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent
                    )
                )

                Spacer(modifier = Modifier.height(8.dp))

                val tabs = persistentListOf(
                    stringResource(Res.string.presentation_batch_f_tab_default),
                    stringResource(Res.string.presentation_batch_f_tab_image),
                    stringResource(Res.string.presentation_batch_f_tab_icon)
                )
                EditPlaylistConnectedTabs(
                    labels = tabs,
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp)
                )

                AnimatedVisibility(visible = selectedTab == 2) {
                    Column(
                        modifier = Modifier.padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            modifier = Modifier.padding(start = 22.dp),
                            text = stringResource(Res.string.presentation_batch_f_background_color),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val colors = listOf(
                            MaterialTheme.colorScheme.primary.toArgb(),
                            MaterialTheme.colorScheme.primaryContainer.toArgb(),
                            MaterialTheme.colorScheme.secondary.toArgb(),
                            MaterialTheme.colorScheme.secondaryContainer.toArgb(),
                            MaterialTheme.colorScheme.tertiary.toArgb(),
                            MaterialTheme.colorScheme.tertiaryContainer.toArgb(),
                            MaterialTheme.colorScheme.error.toArgb(),
                            MaterialTheme.colorScheme.errorContainer.toArgb(),
                            MaterialTheme.colorScheme.surfaceContainerHigh.toArgb(),
                            MaterialTheme.colorScheme.inverseSurface.toArgb()
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                        ) {
                            colors.forEach { color ->
                                val isSelected = selectedColor == color
                                val cornerRadius by animateDpAsState(targetValue = if (isSelected) 12.dp else 24.dp, label = "CornerRadius")

                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(cornerRadius))
                                        .background(if (isSelected) Color(color) else Color.Transparent)
                                        .border(
                                            width = if (isSelected) 3.dp else 0.dp,
                                            color = if (isSelected) Color(color) else Color.Transparent,
                                            shape = RoundedCornerShape(cornerRadius)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(if (isSelected) 42.dp else 48.dp)
                                            .clip(RoundedCornerShape(if (isSelected) 8.dp else cornerRadius))
                                            .background(Color(color))
                                            .clickable { selectedColor = color }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Text(
                            modifier = Modifier.padding(start = 22.dp),
                            text = stringResource(Res.string.presentation_batch_f_icon_symbol),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val icons = listOf(
                            "MusicNote", "Headphones", "Album", "Mic", "Speaker", "Favorite", "Piano", "Queue"
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                        ) {
                            icons.forEach { iconName ->
                                val isSelected = selectedIconName == iconName
                                val cornerRadius by animateDpAsState(targetValue = if (isSelected) 12.dp else 24.dp, label = "CornerRadius")

                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(cornerRadius))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                        .clickable { selectedIconName = iconName },
                                    contentAlignment = Alignment.Center
                                ) {
                                    SymbolIcon(
                                        symbol = resolvePlaylistCoverSymbolForDialog(iconName),
                                        contentDescription = null,
                                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Text(
                            modifier = Modifier.padding(start = 22.dp),
                            text = stringResource(Res.string.presentation_batch_f_shape_style),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            item {
                                PlaylistShapeType.entries.forEach { shapeType ->
                                    val isSelected = selectedShapeType == shapeType
                                    val previewShape = when (shapeType) {
                                        PlaylistShapeType.Circle -> CircleShape
                                        PlaylistShapeType.SmoothRect -> AbsoluteSmoothCornerShape(12.dp, 60, 12.dp, 60, 12.dp, 60, 12.dp, 60)
                                        PlaylistShapeType.RotatedPill -> GenericShape { size, _ ->
                                            val w = size.width
                                            val h = size.height
                                            val pillW = w * 0.75f
                                            val offset = (w - pillW) / 2f
                                            addRoundRect(RoundRect(offset, 0f, offset + pillW, h, CornerRadius(pillW / 2f, pillW / 2f)))
                                        }
                                        PlaylistShapeType.Star -> RoundedStarShape(5, 0.15, 0f)
                                    }

                                    val rotationM = if (shapeType == PlaylistShapeType.RotatedPill) Modifier.graphicsLayer(rotationZ = 45f) else Modifier
                                    val cornerRadius by animateDpAsState(targetValue = if (isSelected) 12.dp else 24.dp, label = "CornerRadius")

                                    Row(modifier = Modifier.padding(2.dp)) {
                                        Spacer(Modifier.width(2.dp))
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(cornerRadius))
                                                .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                                .clickable { selectedShapeType = shapeType }
                                                .padding(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .then(rotationM)
                                                    .clip(previewShape)
                                                    .background(if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                            )
                                        }
                                        Spacer(Modifier.width(2.dp))
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = selectedShapeType == PlaylistShapeType.SmoothRect) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    stringResource(Res.string.presentation_batch_f_shape_parameters),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ShapeParameterCard(
                                    title = stringResource(Res.string.presentation_batch_f_corner_radius),
                                    value = smoothRectCornerRadius,
                                    valueRange = 0f..50f,
                                    onValueChange = { smoothRectCornerRadius = it },
                                    valueDisplay = { it.toInt().toString() }
                                )
                                ShapeParameterCard(
                                    title = stringResource(Res.string.presentation_batch_f_smoothness),
                                    value = smoothRectSmoothness,
                                    valueRange = 0f..100f,
                                    onValueChange = { smoothRectSmoothness = it },
                                    valueDisplay = { "${it.toInt()}%" }
                                )
                            }
                        }

                        AnimatedVisibility(visible = selectedShapeType == PlaylistShapeType.Star) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text(
                                    stringResource(Res.string.presentation_batch_f_shape_parameters),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ShapeParameterCard(
                                    title = stringResource(Res.string.presentation_batch_f_sides),
                                    value = starSides.toFloat(),
                                    valueRange = 3f..20f,
                                    onValueChange = { starSides = it.roundToInt() },
                                    valueDisplay = { it.roundToInt().toString() },
                                    steps = 17
                                )
                                ShapeParameterCard(
                                    title = stringResource(Res.string.presentation_batch_f_curve),
                                    value = starCurve.toFloat(),
                                    valueRange = 0f..0.5f,
                                    onValueChange = { starCurve = it.toDouble() },
                                    valueDisplay = { formatTenthsOrHundredths(it, 2) }
                                )
                                ShapeParameterCard(
                                    title = stringResource(Res.string.presentation_batch_f_rotation),
                                    value = starRotation,
                                    valueRange = 0f..360f,
                                    onValueChange = { starRotation = it },
                                    valueDisplay = { "${it.toInt()}°" }
                                )
                                ShapeParameterCard(
                                    title = stringResource(Res.string.presentation_batch_f_scale),
                                    value = starScale,
                                    valueRange = 0.5f..1.5f,
                                    onValueChange = { starScale = it },
                                    valueDisplay = { "${formatTenthsOrHundredths(it, 1)}x" }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(100.dp))
            }
        }
    }
}

@Composable
private fun EditPlaylistConnectedTabs(
    labels: ImmutableList<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        labels.forEachIndexed { index, label ->
            ToggleButton(
                checked = selectedIndex == index,
                onCheckedChange = { onSelect(index) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    labels.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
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
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ShapeParameterCard(
    title: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    valueDisplay: (Float) -> String,
    steps: Int = 0
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = valueDisplay(value),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }

            ThickShapeSlider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                steps = steps
            )
        }
    }
}

@Composable
private fun ThickShapeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0
) {
    val sliderState = remember(steps, valueRange) {
        SliderState(value.coerceIn(valueRange.start, valueRange.endInclusive), steps, valueRange)
    }
    SideEffect {
        val coerced = value.coerceIn(valueRange.start, valueRange.endInclusive)
        if (kotlin.math.abs(sliderState.value - coerced) > 1e-4f) {
            sliderState.value = coerced
        }
    }
    Slider(
        state = sliderState,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        ),
        thumb = {
            Box(
                modifier = Modifier
                    .size(width = 6.dp, height = 18.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape)
            )
        },
        track = { state ->
            SliderDefaults.Track(
                sliderState = state,
                modifier = Modifier.height(8.dp),
                thumbTrackGapSize = 0.dp,
                trackInsideCornerSize = 4.dp,
                drawStopIndicator = null
            )
        }
    )
}

private fun resolvePlaylistCoverSymbolForDialog(name: String?): MaterialSymbol = when (name) {
    "MusicNote" -> MaterialSymbols.MusicNote
    "Headphones" -> MaterialSymbols.Headphones
    "Album" -> MaterialSymbols.Album
    "Mic" -> MaterialSymbols.MicExternalOn
    "Speaker" -> MaterialSymbols.Speaker
    "Favorite" -> MaterialSymbols.Favorite
    "Piano" -> MaterialSymbols.Piano
    "Queue" -> MaterialSymbols.QueueMusic
    else -> MaterialSymbols.MusicNote
}

private fun formatTenthsOrHundredths(value: Float, decimals: Int): String {
    val factor = if (decimals == 2) 100 else 10
    val scaled = (value * factor).roundToInt()
    val intPart = scaled / factor
    val fracPart = kotlin.math.abs(scaled % factor)
    return if (decimals == 2) {
        "$intPart.${fracPart.toString().padStart(2, '0')}"
    } else {
        "$intPart.$fracPart"
    }
}
