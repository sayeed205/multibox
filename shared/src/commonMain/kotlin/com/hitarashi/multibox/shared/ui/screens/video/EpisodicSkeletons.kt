package com.hitarashi.multibox.shared.ui.screens.video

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.components.ShimmerBox

@Composable
internal fun EpisodicDetailSkeleton(modifier: Modifier = Modifier) {
    EpisodicScreenSkeletonScaffold(
        heroHeight = 290.dp,
        showActionCircles = true,
        showEpisodeRows = false,
        modifier = modifier
    )
}

@Composable
internal fun EpisodicSeasonSkeleton(modifier: Modifier = Modifier) {
    EpisodicScreenSkeletonScaffold(
        heroHeight = 230.dp,
        showActionCircles = true,
        showEpisodeRows = true,
        modifier = modifier
    )
}

@Composable
internal fun EpisodicEpisodeSkeleton(modifier: Modifier = Modifier) {
    EpisodicScreenSkeletonScaffold(
        heroHeight = 220.dp,
        showActionCircles = true,
        showEpisodeRows = false,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PersonProfileSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Surface(
            shape = AbsoluteSmoothCornerShape(20.dp, 60),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SkeletonBar(widthFraction = 0.28f, height = 16.dp)
                SkeletonBar(widthFraction = 1f, height = 13.dp)
                SkeletonBar(widthFraction = 0.94f, height = 13.dp)
                SkeletonBar(widthFraction = 0.72f, height = 13.dp)
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(3) { index ->
                val shape = ListItemDefaults.segmentedShapes(index = index, count = 3).shape
                Surface(
                    shape = shape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        ShimmerBox(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SkeletonBar(widthFraction = 0.24f, height = 10.dp)
                            SkeletonBar(widthFraction = 0.52f, height = 14.dp)
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SkeletonBar(widthFraction = 0.42f, height = 18.dp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                repeat(3) {
                    ShimmerBox(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(0.68f)
                            .clip(AbsoluteSmoothCornerShape(14.dp, 60))
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodicScreenSkeletonScaffold(
    heroHeight: Dp,
    showActionCircles: Boolean,
    showEpisodeRows: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
        ) {
            ShimmerBox(modifier = Modifier.fillMaxSize())
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShimmerBox(
                        modifier = Modifier
                            .width(68.dp)
                            .height(22.dp)
                            .clip(CircleShape)
                    )
                    ShimmerBox(
                        modifier = Modifier
                            .width(54.dp)
                            .height(22.dp)
                            .clip(CircleShape)
                    )
                }
                SkeletonBar(widthFraction = 0.68f, height = 28.dp)
                SkeletonBar(widthFraction = 0.44f, height = 14.dp)
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (showActionCircles) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    repeat(4) {
                        ShimmerBox(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }

            ShimmerBox(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .clip(CircleShape)
            )

            Surface(
                shape = AbsoluteSmoothCornerShape(18.dp, 60),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkeletonBar(widthFraction = 1f, height = 13.dp)
                    SkeletonBar(widthFraction = 0.92f, height = 13.dp)
                    SkeletonBar(widthFraction = 0.64f, height = 13.dp)
                }
            }
        }

        if (showEpisodeRows) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SkeletonBar(widthFraction = 0.34f, height = 20.dp)
                repeat(3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ShimmerBox(
                            modifier = Modifier
                                .width(124.dp)
                                .height(70.dp)
                                .clip(AbsoluteSmoothCornerShape(12.dp, 60))
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SkeletonBar(widthFraction = 0.8f, height = 15.dp)
                            SkeletonBar(widthFraction = 0.5f, height = 12.dp)
                        }
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SkeletonBar(
                    widthFraction = 0.36f,
                    height = 20.dp,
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
                            ShimmerBox(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.78f)
                                    .clip(AbsoluteSmoothCornerShape(14.dp, 60))
                            )
                            SkeletonBar(widthFraction = 0.8f, height = 12.dp)
                            SkeletonBar(widthFraction = 0.55f, height = 10.dp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SkeletonBar(
    widthFraction: Float,
    height: Dp,
    modifier: Modifier = Modifier
) {
    ShimmerBox(
        modifier = modifier
            .fillMaxWidth(widthFraction)
            .height(height)
            .clip(CircleShape)
    )
}
