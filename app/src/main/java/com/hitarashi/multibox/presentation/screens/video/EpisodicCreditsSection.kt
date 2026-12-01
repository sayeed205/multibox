@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.hitarashi.multibox.presentation.screens.video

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.hitarashi.multibox.core.model.media.MediaCreditPerson
import com.hitarashi.multibox.core.model.media.MediaCreditsBundle
import com.hitarashi.multibox.ui.theme.LocalMultiboxDarkTheme
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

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
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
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
    val context = LocalContext.current
    val isDark = LocalMultiboxDarkTheme.current
    val imageOutline = if (isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "personCardScale"
    )

    // Concentric radius: 18dp card shell around 4dp padding -> 14dp portrait frame
    Column(
        modifier = Modifier
            .width(108.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(AbsoluteSmoothCornerShape(18.dp, 60))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = onClick
            )
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.78f)
                .clip(AbsoluteSmoothCornerShape(14.dp, 60))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(0.8.dp, imageOutline, AbsoluteSmoothCornerShape(14.dp, 60)),
            contentAlignment = Alignment.Center
        ) {
            val imageUrl = person.headshotUrl ?: person.characterImageUrl
            var failed by remember(imageUrl) { mutableStateOf(false) }
            if (!imageUrl.isNullOrBlank() && !failed) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = person.name,
                    contentScale = ContentScale.Crop,
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(34.dp)
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val roleText = person.displaySubtitle()
            if (roleText.isNotEmpty()) {
                Text(
                    text = roleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            userScrollEnabled = false
        ) {
            items(4) {
                Column(
                    modifier = Modifier
                        .width(108.dp)
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.78f)
                            .clip(AbsoluteSmoothCornerShape(14.dp, 60))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.8f)
                            .height(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.55f)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f))
                    )
                }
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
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
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(0.8.dp, imageOutline, AbsoluteSmoothCornerShape(12.dp, 60)),
                            contentAlignment = Alignment.Center
                        ) {
                            val imageUrl = person.headshotUrl ?: person.characterImageUrl
                            var failed by remember(imageUrl) { mutableStateOf(false) }
                            if (!imageUrl.isNullOrBlank() && !failed) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(imageUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = person.name,
                                    contentScale = ContentScale.Crop,
                                    onError = { failed = true },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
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

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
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
