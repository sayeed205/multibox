@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import com.hitarashi.multibox.shared.ui.util.formatSongCount
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.detail_hero_add_to_playlist
import multibox.shared.generated.resources.detail_hero_add_to_queue
import multibox.shared.generated.resources.detail_hero_duration_hours
import multibox.shared.generated.resources.detail_hero_duration_minutes
import multibox.shared.generated.resources.detail_hero_more_actions
import multibox.shared.generated.resources.detail_hero_pause
import multibox.shared.generated.resources.detail_hero_play
import multibox.shared.generated.resources.detail_hero_play_next
import multibox.shared.generated.resources.detail_hero_resume
import multibox.shared.generated.resources.detail_hero_shuffle
import org.jetbrains.compose.resources.stringResource

enum class HeroPlayState {
    Idle,
    Playing,
    Paused,
}

@Composable
private fun heroTitleStyle(): TextStyle = MaterialTheme.typography.headlineMedium.copy(
    fontFamily = RoundedSans,
    fontWeight = FontWeight.Bold
)

private val PinnedActionsTopGap = 4.dp
private val PinnedActionsBottomGap = 12.dp
private val HeroSegmentHeight = 60.dp

val DetailHeroPinnedActionsHeight = PinnedActionsTopGap + 60.dp + PinnedActionsBottomGap

@Stable
class DetailHeroDock internal constructor(
    private val heroTopPx: () -> Float?,
) {
    internal var titleOffset by mutableStateOf(Offset.Zero)
    internal var titleWidthPx by mutableIntStateOf(0)
    internal var titleTextInset by mutableFloatStateOf(0f)
    internal var titleFirstLineCenter by mutableFloatStateOf(0f)
    internal var titleLineWidth by mutableFloatStateOf(0f)
    internal var titleSingleLine by mutableStateOf(true)
    internal var actionsOffset by mutableStateOf(Offset.Zero)
    internal var actionsWidthPx by mutableIntStateOf(0)
    internal var subtitleOffset by mutableStateOf(Offset.Zero)
    internal var subtitleWidthPx by mutableIntStateOf(0)
    internal var subtitleHeightPx by mutableIntStateOf(0)

    internal var dockStartHeroTopPx by mutableFloatStateOf(0f)
    internal var heroStartPx by mutableFloatStateOf(0f)
    internal var dockStartPx by mutableFloatStateOf(0f)
    internal var dockCenterYPx by mutableFloatStateOf(0f)
    internal var dockMaxWidthPx by mutableFloatStateOf(0f)
    internal var dockScale by mutableFloatStateOf(1f)
    internal var pinnedActionsTopPx by mutableFloatStateOf(0f)
    internal var collapsedBarBottomPx by mutableFloatStateOf(0f)

    internal fun heroTop(): Float? = heroTopPx()

    internal fun naturalTitlePivotY(): Float? =
        heroTop()?.let { it + titleOffset.y + titleFirstLineCenter }

    internal fun titleProgress(): Float {
        val natural = naturalTitlePivotY() ?: return 1f
        val start = dockStartHeroTopPx + titleOffset.y + titleFirstLineCenter
        val span = start - dockCenterYPx
        if (span <= 0f) return 1f
        return ((start - natural) / span).coerceIn(0f, 1f)
    }

    internal val docksPermanently: Boolean
        get() = titleSingleLine && titleLineWidth * dockScale <= dockMaxWidthPx

    internal fun floatingTitleAlpha(progress: Float): Float =
        if (docksPermanently) 1f else 1f - ((progress - 0.75f) / 0.25f).coerceIn(0f, 1f)

    private val progress by derivedStateOf { titleProgress() }

    val barTitleAlpha: Float by derivedStateOf { 1f - floatingTitleAlpha(progress) }
    val barSubtitleAlpha: Float by derivedStateOf { ((progress - 0.9f) / 0.1f).coerceIn(0f, 1f) }
    val barContainerAlpha: Float by derivedStateOf { ((progress - 0.85f) / 0.15f).coerceIn(0f, 1f) }
}

@Composable
fun rememberDetailHeroDock(
    heroTopPx: () -> Float?,
    dockStartHeroTopPx: Float,
    heroStartPadding: Dp,
    collapsedBarBottom: Dp,
    hasBarSubtitle: Boolean,
    collapsedTitleStartPadding: Dp = 68.dp,
    collapsedTitleEndPadding: Dp = 24.dp,
    collapsedBarHeight: Dp = 56.dp,
    collapsedTitleFontSize: TextUnit = 18.sp,
    titleStyle: TextStyle = heroTitleStyle(),
): DetailHeroDock {
    val dock = remember { DetailHeroDock { heroTopPx() } }
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val containerWidthPx = LocalWindowInfo.current.containerSize.width
    val screenWidth = with(density) { containerWidthPx.toDp() }
    val subtitleLineHeight = MaterialTheme.typography.labelLarge.lineHeight
    val heroFontSize = titleStyle.fontSize
    with(density) {
        val titleLine = collapsedTitleFontSize.toPx() * 1.1f
        val column = titleLine + if (hasBarSubtitle) subtitleLineHeight.toPx() else 0f
        dock.dockStartHeroTopPx = dockStartHeroTopPx
        dock.heroStartPx = heroStartPadding.toPx()
        dock.dockStartPx = collapsedTitleStartPadding.toPx()
        dock.dockCenterYPx = statusBarTop.toPx() + (collapsedBarHeight.toPx() - column) / 2f + titleLine / 2f
        dock.dockMaxWidthPx = (screenWidth - collapsedTitleStartPadding - collapsedTitleEndPadding).toPx()
        dock.dockScale = collapsedTitleFontSize.toPx() / heroFontSize.toPx()
        dock.pinnedActionsTopPx = (collapsedBarBottom + PinnedActionsTopGap).toPx()
        dock.collapsedBarBottomPx = collapsedBarBottom.toPx()
    }
    return dock
}

@Composable
fun MediaDetailHero(
    title: String,
    metaLine: String?,
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    menuActions: ImmutableList<DetailHeroMenuAction>,
    modifier: Modifier = Modifier,
    playState: HeroPlayState = HeroPlayState.Idle,
    chip: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    dock: DetailHeroDock? = null,
    titleStyle: TextStyle = heroTitleStyle(),
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = titleStyle,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { layout ->
                if (dock != null) {
                    dock.titleTextInset = (0 until layout.lineCount).minOf { layout.getLineLeft(it) }
                    dock.titleFirstLineCenter = (layout.getLineTop(0) + layout.getLineBottom(0)) / 2f
                    dock.titleLineWidth = (0 until layout.lineCount)
                        .maxOf { layout.getLineRight(it) - layout.getLineLeft(it) }
                    dock.titleSingleLine = layout.lineCount == 1 && !layout.hasVisualOverflow
                }
            },
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .then(
                    if (dock != null) {
                        Modifier
                            .onPlaced { coordinates ->
                                dock.titleOffset = coordinates.positionInParent()
                                dock.titleWidthPx = coordinates.size.width
                            }
                            .graphicsLayer { alpha = 0f }
                    } else {
                        Modifier
                    }
                )
        )
        if (chip != null || !metaLine.isNullOrBlank()) {
            HeroSubtitleBlock(
                chip = chip,
                metaLine = metaLine,
                modifier = if (dock != null) {
                    Modifier
                        .onPlaced { coordinates ->
                            dock.subtitleOffset = coordinates.positionInParent()
                            dock.subtitleWidthPx = coordinates.size.width
                            dock.subtitleHeightPx = coordinates.size.height
                        }
                        .graphicsLayer { alpha = 0f }
                        .clearAndSetSemantics { }
                } else {
                    Modifier
                }
            )
        }
        Spacer(Modifier.height(20.dp))
        if (dock != null) {
            Spacer(
                modifier = Modifier
                    .heroActionGroupSize()
                    .onPlaced { coordinates ->
                        dock.actionsOffset = coordinates.positionInParent()
                        dock.actionsWidthPx = coordinates.size.width
                    }
            )
        } else {
            HeroActionGroup(
                onShuffle = onShuffle,
                onPlay = onPlay,
                playState = playState,
                menuActions = menuActions,
                enabled = enabled,
                modifier = Modifier.heroActionGroupSize()
            )
        }
    }
}

@Composable
private fun HeroSubtitleBlock(
    chip: (@Composable () -> Unit)?,
    metaLine: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (chip != null) {
            Spacer(Modifier.height(4.dp))
            chip()
        }
        if (!metaLine.isNullOrBlank()) {
            Spacer(Modifier.height(if (chip != null) 8.dp else 10.dp))
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun Modifier.heroActionGroupSize(): Modifier =
    fillMaxWidth(0.86f)
        .widthIn(max = 380.dp)
        .height(HeroSegmentHeight)

@Composable
fun BoxScope.DetailHeroFloatingLayer(
    title: String,
    dock: DetailHeroDock,
    listState: ScrollableState,
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    menuActions: ImmutableList<DetailHeroMenuAction>,
    playState: HeroPlayState,
    enabled: Boolean,
    titleStyle: TextStyle = heroTitleStyle(),
    metaLine: String? = null,
    chip: (@Composable () -> Unit)? = null,
) {
    val density = LocalDensity.current
    val surface = MaterialTheme.colorScheme.surface
    val bandTopGapPx = with(density) { PinnedActionsTopGap.toPx() }
    val bandFadePx = with(density) { 12.dp.toPx() }

    fun actionsTop(): Float {
        val natural = dock.heroTop()?.let { it + dock.actionsOffset.y }
        return if (natural == null) dock.pinnedActionsTopPx else maxOf(natural, dock.pinnedActionsTopPx)
    }

    fun bandAlpha(): Float {
        val natural = dock.heroTop()?.let { it + dock.actionsOffset.y } ?: return 1f
        return ((dock.pinnedActionsTopPx - natural) / bandFadePx).coerceIn(0f, 1f)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(0, (actionsTop() - bandTopGapPx).roundToInt()) }
            .scrollable(
                state = listState,
                orientation = Orientation.Vertical,
                reverseDirection = ScrollableDefaults.reverseDirection(
                    LocalLayoutDirection.current,
                    Orientation.Vertical,
                    reverseScrolling = false
                )
            )
    ) {
        Column(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer { alpha = bandAlpha() }
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(DetailHeroPinnedActionsHeight)
                    .background(surface)
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .background(Brush.verticalGradient(listOf(surface, surface.copy(alpha = 0f))))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = PinnedActionsTopGap, bottom = PinnedActionsBottomGap + 12.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            if (dock.actionsWidthPx > 0) {
                HeroActionGroup(
                    onShuffle = onShuffle,
                    onPlay = onPlay,
                    playState = playState,
                    menuActions = menuActions,
                    enabled = enabled,
                    modifier = Modifier
                        .width(with(density) { dock.actionsWidthPx.toDp() })
                        .height(HeroSegmentHeight)
                )
            }
        }
    }

    if ((chip != null || !metaLine.isNullOrBlank()) && dock.subtitleWidthPx > 0) {
        Box(
            modifier = Modifier
                .width(with(density) { dock.subtitleWidthPx.toDp() })
                .offset {
                    IntOffset(
                        (dock.heroStartPx + dock.subtitleOffset.x).roundToInt(),
                        ((dock.heroTop() ?: 0f) + dock.subtitleOffset.y).roundToInt()
                    )
                }
                .graphicsLayer {
                    val top = dock.heroTop()?.let { it + dock.subtitleOffset.y }
                    val height = dock.subtitleHeightPx.toFloat().coerceAtLeast(1f)
                    alpha = if (top == null) {
                        0f
                    } else {
                        ((top + height - dock.collapsedBarBottomPx) / height).coerceIn(0f, 1f)
                    }
                }
                .scrollable(
                    state = listState,
                    orientation = Orientation.Vertical,
                    reverseDirection = ScrollableDefaults.reverseDirection(
                        LocalLayoutDirection.current,
                        Orientation.Vertical,
                        reverseScrolling = false
                    )
                )
        ) {
            HeroSubtitleBlock(chip = chip, metaLine = metaLine)
        }
    }

    if (dock.titleWidthPx > 0) {
        Text(
            text = title,
            style = titleStyle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .width(with(density) { dock.titleWidthPx.toDp() })
                .clearAndSetSemantics { }
                .offset {
                    val t = dock.titleProgress()
                    val naturalX = dock.heroStartPx + dock.titleOffset.x + dock.titleTextInset
                    val pivotX = naturalX + (dock.dockStartPx - naturalX) * t
                    val pivotY = maxOf(dock.naturalTitlePivotY() ?: dock.dockCenterYPx, dock.dockCenterYPx)
                    IntOffset(
                        (pivotX - dock.titleTextInset).roundToInt(),
                        (pivotY - dock.titleFirstLineCenter).roundToInt()
                    )
                }
                .graphicsLayer {
                    val t = dock.titleProgress()
                    val scale = 1f + (dock.dockScale - 1f) * t
                    scaleX = scale
                    scaleY = scale
                    alpha = dock.floatingTitleAlpha(t)
                    transformOrigin = TransformOrigin(
                        pivotFractionX = if (size.width > 0f) dock.titleTextInset / size.width else 0f,
                        pivotFractionY = if (size.height > 0f) dock.titleFirstLineCenter / size.height else 0f
                    )
                }
        )
    }
}

@Composable
fun DetailHeroArtistChip(
    name: String,
    imageUrl: String?,
    onClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(start = 4.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.secondary),
                contentAlignment = Alignment.Center
            ) {
                if (!imageUrl.isNullOrBlank()) {
                    SmartImage(
                        model = imageUrl,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp)
                    )
                } else {
                    Text(
                        text = name.firstOrNull()?.uppercase() ?: "?",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSecondary
                    )
                }
            }
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium.copy(fontFamily = RoundedSans),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 260.dp)
            )
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            content = content
        )
    } else {
        Surface(
            shape = CircleShape,
            color = colors.secondaryContainer,
            contentColor = colors.onSecondaryContainer,
            content = content
        )
    }
}

@Composable
private fun HeroActionGroup(
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    playState: HeroPlayState,
    menuActions: ImmutableList<DetailHeroMenuAction>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val motionScheme = remember { MotionScheme.expressive() }
    var showMenu by remember { mutableStateOf(false) }
    val shuffleInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val addInteraction = remember { MutableInteractionSource() }

    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)
    ) {
        customItem(
            buttonGroupContent = {
                HeroSegment(
                    onClick = onShuffle,
                    enabled = enabled,
                    position = SegmentPosition.Leading,
                    container = colors.surfaceContainerHighest,
                    content = colors.onSurface,
                    interactionSource = shuffleInteraction,
                    motionScheme = motionScheme,
                    contentDescription = stringResource(Res.string.detail_hero_shuffle),
                    modifier = Modifier
                        .weight(1f)
                        .animateWidth(shuffleInteraction)
                ) {
                    SymbolIcon(MaterialSymbols.Shuffle, contentDescription = null)
                }
            },
            menuContent = {}
        )
        customItem(
            buttonGroupContent = {
                val isActive = playState == HeroPlayState.Playing
                val container by animateColorAsState(
                    targetValue = if (isActive) colors.primary else colors.inverseSurface,
                    animationSpec = motionScheme.defaultEffectsSpec(),
                    label = "heroPlayContainer"
                )
                val content by animateColorAsState(
                    targetValue = if (isActive) colors.onPrimary else colors.inverseOnSurface,
                    animationSpec = motionScheme.defaultEffectsSpec(),
                    label = "heroPlayContent"
                )
                HeroSegment(
                    onClick = onPlay,
                    enabled = enabled,
                    position = SegmentPosition.Middle,
                    container = container,
                    content = content,
                    interactionSource = playInteraction,
                    motionScheme = motionScheme,
                    restingInnerCorner = if (isActive) HeroSegmentHeight / 2 else 8.dp,
                    contentDescription = null,
                    modifier = Modifier
                        .weight(2f)
                        .animateWidth(playInteraction)
                ) {
                    AnimatedContent(
                        targetState = playState,
                        contentAlignment = Alignment.Center,
                        transitionSpec = {
                            ((fadeIn(motionScheme.fastEffectsSpec()) +
                                scaleIn(motionScheme.fastSpatialSpec(), initialScale = 0.7f)) togetherWith
                                (fadeOut(motionScheme.fastEffectsSpec()) +
                                    scaleOut(motionScheme.fastSpatialSpec(), targetScale = 0.7f)))
                                .using(SizeTransform(clip = false))
                        },
                        label = "heroPlayContent"
                    ) { state ->
                        val isPause = state == HeroPlayState.Playing
                        HeroPlayLabel(
                            symbol = if (isPause) MaterialSymbols.Pause else MaterialSymbols.PlayArrow,
                            glyphInsets = if (isPause) PauseGlyphInsets else PlayGlyphInsets,
                            text = stringResource(
                                when (state) {
                                    HeroPlayState.Idle -> Res.string.detail_hero_play
                                    HeroPlayState.Playing -> Res.string.detail_hero_pause
                                    HeroPlayState.Paused -> Res.string.detail_hero_resume
                                }
                            )
                        )
                    }
                }
            },
            menuContent = {}
        )
        customItem(
            buttonGroupContent = {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .animateWidth(addInteraction)
                ) {
                    HeroSegment(
                        onClick = { showMenu = true },
                        enabled = enabled && menuActions.isNotEmpty(),
                        position = SegmentPosition.Trailing,
                        container = colors.surfaceContainerHighest,
                        content = colors.onSurface,
                        interactionSource = addInteraction,
                        motionScheme = motionScheme,
                        contentDescription = stringResource(Res.string.detail_hero_more_actions),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val rotation by animateFloatAsState(
                            targetValue = if (showMenu) 45f else 0f,
                            animationSpec = motionScheme.fastSpatialSpec(),
                            label = "heroAddRotation"
                        )
                        SymbolIcon(
                            MaterialSymbols.Add,
                            contentDescription = null,
                            modifier = Modifier.graphicsLayer { rotationZ = rotation }
                        )
                    }
                    ExpressiveDropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        actions = menuActions,
                        vibrant = true
                    )
                }
            },
            menuContent = {}
        )
    }
}

private class GlyphInsets(val start: Float, val end: Float)
private val PlayGlyphInsets = GlyphInsets(start = 4f, end = 3f)
private val PauseGlyphInsets = GlyphInsets(start = 3f, end = 3f)
private const val IconViewport = 24f
private const val CapHeightRatio = 0.7f

@Composable
private fun HeroPlayLabel(
    symbol: MaterialSymbol,
    glyphInsets: GlyphInsets,
    text: String,
    iconSize: Dp = 24.dp,
    gap: Dp = 8.dp,
) {
    val style = MaterialTheme.typography.titleMedium
    Layout(
        content = {
            SymbolIcon(symbol, contentDescription = null, modifier = Modifier.size(iconSize))
            Text(
                text = text,
                style = style,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    ) { measurables, constraints ->
        val iconPlaceable = measurables[0].measure(Constraints())
        val iconSizePx = iconPlaceable.width.toFloat()
        val insetStart = (iconSizePx * glyphInsets.start / IconViewport).roundToInt()
        val insetEnd = (iconSizePx * glyphInsets.end / IconViewport).roundToInt()
        val gapPx = gap.roundToPx()
        val visibleIconWidth = (iconPlaceable.width - insetStart - insetEnd).coerceAtLeast(1)

        val textPlaceable = measurables[1].measure(
            constraints.copy(
                minWidth = 0,
                minHeight = 0,
                maxWidth = (constraints.maxWidth - visibleIconWidth - gapPx).coerceAtLeast(0)
            )
        )
        val baseline = textPlaceable[FirstBaseline].takeIf { it != AlignmentLine.Unspecified }
            ?: textPlaceable.height
        val capCenter = baseline - (style.fontSize.toPx() * CapHeightRatio / 2f).roundToInt()

        val halfHeight = maxOf(
            iconPlaceable.height / 2,
            capCenter,
            textPlaceable.height - capCenter
        )
        val width = visibleIconWidth + gapPx + textPlaceable.width
        val height = halfHeight * 2
        layout(width, height) {
            iconPlaceable.placeRelative(-insetStart, halfHeight - iconPlaceable.height / 2)
            textPlaceable.placeRelative(visibleIconWidth + gapPx, halfHeight - capCenter)
        }
    }
}

@Composable
fun DetailSongsSummary(
    songCount: Int,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val totalMinutes = (durationMs / 60_000L).toInt()
    val duration = when {
        durationMs <= 0L -> null
        totalMinutes >= 60 -> stringResource(Res.string.detail_hero_duration_hours, totalMinutes / 60, totalMinutes % 60)
        else -> stringResource(Res.string.detail_hero_duration_minutes, totalMinutes.coerceAtLeast(1))
    }
    Text(
        text = listOfNotNull(formatSongCount(songCount), duration).joinToString(" · "),
        style = MaterialTheme.typography.titleSmall.copy(fontFamily = RoundedSans),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

private enum class SegmentPosition { Leading, Middle, Trailing }

@Composable
private fun HeroSegment(
    onClick: () -> Unit,
    enabled: Boolean,
    position: SegmentPosition,
    container: Color,
    content: Color,
    interactionSource: MutableInteractionSource,
    motionScheme: MotionScheme,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    restingInnerCorner: Dp = 8.dp,
    body: @Composable RowScope.() -> Unit,
) {
    val pressed by interactionSource.collectIsPressedAsState()
    val spatial = motionScheme.fastSpatialSpec<Dp>()
    val outer by animateDpAsState(if (pressed) 18.dp else 30.dp, spatial, label = "heroOuterCorner")
    val inner by animateDpAsState(if (pressed) 18.dp else restingInnerCorner, spatial, label = "heroInnerCorner")
    val start = if (position == SegmentPosition.Leading) outer else inner
    val end = if (position == SegmentPosition.Trailing) outer else inner
    val shape = RoundedCornerShape(topStart = start, bottomStart = start, topEnd = end, bottomEnd = end)
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = container,
        contentColor = content,
        interactionSource = interactionSource,
        modifier = modifier
            .height(HeroSegmentHeight)
            .then(
                if (contentDescription != null) {
                    Modifier.semanticsDescription(contentDescription)
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            content = body
        )
    }
}

private fun Modifier.semanticsDescription(description: String): Modifier =
    semantics { contentDescription = description }

@Composable
fun rememberSongCollectionMenuActions(
    onAddToPlaylist: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    downloadActionLabel: String? = null,
    onDownloadAll: (() -> Unit)? = null,
): ImmutableList<DetailHeroMenuAction> {
    val addToPlaylist = stringResource(Res.string.detail_hero_add_to_playlist)
    val playNext = stringResource(Res.string.detail_hero_play_next)
    val addToQueue = stringResource(Res.string.detail_hero_add_to_queue)
    return remember(addToPlaylist, playNext, addToQueue, onAddToPlaylist, onPlayNext, onAddToQueue, downloadActionLabel, onDownloadAll) {
        buildList {
            if (!downloadActionLabel.isNullOrBlank() && onDownloadAll != null) {
                add(DetailHeroMenuAction(downloadActionLabel, MaterialSymbols.DownloadForOffline, onDownloadAll))
            }
            add(DetailHeroMenuAction(addToPlaylist, MaterialSymbols.PlaylistAdd, onAddToPlaylist))
            add(DetailHeroMenuAction(playNext, MaterialSymbols.SkipNext, onPlayNext))
            add(DetailHeroMenuAction(addToQueue, MaterialSymbols.QueueMusic, onAddToQueue))
        }.let { kotlinx.collections.immutable.persistentListOf(*it.toTypedArray()) }
    }
}
