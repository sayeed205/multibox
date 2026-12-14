@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.shared.ui.screens.video

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.hitarashi.multibox.shared.ui.components.ShimmerBox
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.shared.ui.theme.LocalMultiboxDarkTheme

private const val MAX_RAIL_PEOPLE = 20

private enum class CreditsSheetKind(val title: String) {
    CAST("Full Cast"),
    CREW("Full Crew")
}

@Composable
fun EpisodicCreditsRailsSection(
    credits: MediaCreditsBundle?,
    isLoading: Boolean,
    onPersonClick: (MediaCreditPerson) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeSheetKind by remember { mutableStateOf<CreditsSheetKind?>(null) }

    val cast = credits?.cast.orEmpty()
    val crew = credits?.crew.orEmpty()

    AnimatedContent(
        targetState = when {
            cast.isNotEmpty() || crew.isNotEmpty() -> 1
            isLoading -> 0
            else -> -1
        },
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
        label = "creditsSectionState",
        modifier = modifier.fillMaxWidth()
    ) { state ->
        when (state) {
            0 -> {
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    CreditsRailPlaceholder(title = "Cast")
                    CreditsRailPlaceholder(title = "Crew")
                }
            }
            1 -> {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (cast.isNotEmpty()) {
                        CreditsPersonRail(
                            title = "Cast",
                            people = cast,
                            onPersonClick = onPersonClick,
                            onSeeAllClick = if (cast.size > MAX_RAIL_PEOPLE) {
                                { activeSheetKind = CreditsSheetKind.CAST }
                            } else {
                                null
                            }
                        )
                    }
                    if (crew.isNotEmpty()) {
                        CreditsPersonRail(
                            title = "Crew",
                            people = crew,
                            onPersonClick = onPersonClick,
                            onSeeAllClick = if (crew.size > MAX_RAIL_PEOPLE) {
                                { activeSheetKind = CreditsSheetKind.CREW }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
            else -> Spacer(modifier = Modifier.height(0.dp))
        }
    }

    val sheetKind = activeSheetKind
    if (sheetKind != null && credits != null) {
        val people = if (sheetKind == CreditsSheetKind.CAST) credits.cast else credits.crew
        CreditsFullListBottomSheet(
            title = sheetKind.title,
            people = people,
            isCrewSheet = sheetKind == CreditsSheetKind.CREW,
            onPersonClick = { person ->
                activeSheetKind = null
                onPersonClick(person)
            },
            onDismiss = { activeSheetKind = null }
        )
    }
}

@Composable
private fun CreditsPersonRail(
    title: String,
    people: List<MediaCreditPerson>,
    onPersonClick: (MediaCreditPerson) -> Unit,
    onSeeAllClick: (() -> Unit)?
) {
    val visiblePeople = remember(people) { people.take(MAX_RAIL_PEOPLE) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = people.size.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            if (onSeeAllClick != null) {
                TextButton(
                    onClick = onSeeAllClick,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "See all",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Spacer(Modifier.width(2.dp))
                    SymbolIcon(
                        symbol = MaterialSymbols.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = visiblePeople,
                key = { "${title}_${it.personKey}_${it.billingOrder}" }
            ) { person ->
                EpisodicCreditPersonCard(
                    person = person,
                    onClick = { onPersonClick(person) }
                )
            }
        }
    }
}

@Composable
private fun EpisodicCreditPersonCard(
    person: MediaCreditPerson,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "personCardScale"
    )
    val cardShape = AbsoluteSmoothCornerShape(16.dp, 60)
    val imageUrl = person.headshotUrl ?: person.characterImageUrl
    var failed by remember(imageUrl) { mutableStateOf(false) }
    val hasArtwork = !imageUrl.isNullOrBlank() && !failed
    val roleText = person.displaySubtitle()

    Box(
        modifier = Modifier
            .width(136.dp)
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
    ) {
        if (hasArtwork) {
            AsyncImage(
                model = imageUrl,
                contentDescription = person.name,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.42f to Color.Black.copy(alpha = 0.56f),
                            1.0f to Color.Black.copy(alpha = 0.90f)
                        )
                    )
            )
        } else {
            SymbolIcon(
                symbol = MaterialSymbols.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 32.dp)
                    .size(44.dp)
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                    shadow = if (hasArtwork) {
                        Shadow(color = Color.Black.copy(alpha = 0.65f), blurRadius = 4f)
                    } else {
                        null
                    }
                ),
                color = if (hasArtwork) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (roleText.isNotEmpty()) {
                Text(
                    text = roleText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        shadow = if (hasArtwork) {
                            Shadow(color = Color.Black.copy(alpha = 0.65f), blurRadius = 4f)
                        } else {
                            null
                        }
                    ),
                    color = if (hasArtwork) {
                        Color.White.copy(alpha = 0.84f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CreditsRailPlaceholder(title: String) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false
        ) {
            items(4) {
                ShimmerBox(
                    modifier = Modifier
                        .width(136.dp)
                        .aspectRatio(2f / 3f)
                        .clip(AbsoluteSmoothCornerShape(16.dp, 60))
                )
            }
        }
    }
}

@Composable
private fun CreditsFullListBottomSheet(
    title: String,
    people: List<MediaCreditPerson>,
    isCrewSheet: Boolean,
    onPersonClick: (MediaCreditPerson) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden, enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded))
    val isDark = LocalMultiboxDarkTheme.current
    val imageOutline = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)

    val departments = remember(people, isCrewSheet) {
        if (!isCrewSheet) emptyList()
        else people.mapNotNull { it.department?.takeIf(String::isNotBlank) }.distinct()
    }
    var selectedDept by remember(title) { mutableStateOf<String?>(null) }
    val filtered = remember(people, selectedDept) {
        if (selectedDept == null) people else people.filter { it.department == selectedDept }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${filtered.size}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (departments.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedDept == null,
                            onClick = { selectedDept = null },
                            label = { Text("All") }
                        )
                    }
                    items(departments) { dept ->
                        FilterChip(
                            selected = selectedDept == dept,
                            onClick = { selectedDept = if (selectedDept == dept) null else dept },
                            label = { Text(dept) }
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(
                    items = filtered,
                    key = { "${it.personKey}_${it.billingOrder}" }
                ) { person ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AbsoluteSmoothCornerShape(16.dp, 60))
                            .clickable { onPersonClick(person) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 48.dp, height = 60.dp)
                                .clip(AbsoluteSmoothCornerShape(12.dp, 60))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            val imageUrl = person.headshotUrl ?: person.characterImageUrl
                            var failed by remember(imageUrl) { mutableStateOf(false) }
                            if (!imageUrl.isNullOrBlank() && !failed) {
                                AsyncImage(
                                    model = imageUrl,
                                    contentDescription = person.name,
                                    contentScale = ContentScale.Crop,
                                    onError = { failed = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                SymbolIcon(
                                    symbol = MaterialSymbols.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = person.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitle = person.displaySubtitle()
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        SymbolIcon(
                            symbol = MaterialSymbols.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
