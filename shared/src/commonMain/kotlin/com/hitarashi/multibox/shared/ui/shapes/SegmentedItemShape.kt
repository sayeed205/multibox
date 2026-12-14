package com.hitarashi.multibox.shared.ui.shapes

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object SegmentedItemShapeDefaults {
    val InnerCornerRadius: Dp = 8.dp
    val LibraryOuterCornerRadius: Dp = 24.dp
    val SongOuterCornerRadius: Dp = LibraryOuterCornerRadius
    val CardOuterCornerRadius: Dp = 16.dp

    val LibraryContainerShape = RoundedCornerShape(LibraryOuterCornerRadius)
    val MiddleShape = RoundedCornerShape(InnerCornerRadius)

    val SongSingleShape = RoundedCornerShape(SongOuterCornerRadius)
    val SongTopShape = RoundedCornerShape(
        topStart = SongOuterCornerRadius,
        topEnd = SongOuterCornerRadius,
        bottomStart = InnerCornerRadius,
        bottomEnd = InnerCornerRadius
    )
    val SongBottomShape = RoundedCornerShape(
        topStart = InnerCornerRadius,
        topEnd = InnerCornerRadius,
        bottomStart = SongOuterCornerRadius,
        bottomEnd = SongOuterCornerRadius
    )

    val CardSingleShape = RoundedCornerShape(CardOuterCornerRadius)
    val CardTopShape = RoundedCornerShape(
        topStart = CardOuterCornerRadius,
        topEnd = CardOuterCornerRadius,
        bottomStart = InnerCornerRadius,
        bottomEnd = InnerCornerRadius
    )
    val CardBottomShape = RoundedCornerShape(
        topStart = InnerCornerRadius,
        topEnd = InnerCornerRadius,
        bottomStart = CardOuterCornerRadius,
        bottomEnd = CardOuterCornerRadius
    )
}

fun getSegmentedGridItemShape(
    index: Int,
    count: Int,
    columns: Int,
    outerRadius: Dp,
    innerRadius: Dp = SegmentedItemShapeDefaults.InnerCornerRadius
): RoundedCornerShape {
    if (count <= 1 || columns <= 0) return RoundedCornerShape(outerRadius)
    val column = index % columns
    val isTop = index < columns
    val isBottom = index + columns >= count
    val isLeft = column == 0
    val isRight = column == columns - 1
    return RoundedCornerShape(
        topStart = if (isTop && isLeft) outerRadius else innerRadius,
        topEnd = if (isTop && isRight) outerRadius else innerRadius,
        bottomStart = if (isBottom && isLeft) outerRadius else innerRadius,
        bottomEnd = if (isBottom && isRight) outerRadius else innerRadius
    )
}

fun getSegmentedItemShape(
    index: Int,
    count: Int,
    outerRadius: Dp = SegmentedItemShapeDefaults.SongOuterCornerRadius,
    innerRadius: Dp = SegmentedItemShapeDefaults.InnerCornerRadius
): RoundedCornerShape {
    val usesDefaultInner = innerRadius == SegmentedItemShapeDefaults.InnerCornerRadius
    if (count <= 1) {
        return when (outerRadius) {
            SegmentedItemShapeDefaults.SongOuterCornerRadius -> SegmentedItemShapeDefaults.SongSingleShape
            SegmentedItemShapeDefaults.CardOuterCornerRadius -> SegmentedItemShapeDefaults.CardSingleShape
            else -> RoundedCornerShape(outerRadius)
        }
    }
    val isFirst = index == 0
    val isLast = index == count - 1

    return when {
        isFirst -> when {
            usesDefaultInner && outerRadius == SegmentedItemShapeDefaults.SongOuterCornerRadius ->
                SegmentedItemShapeDefaults.SongTopShape
            usesDefaultInner && outerRadius == SegmentedItemShapeDefaults.CardOuterCornerRadius ->
                SegmentedItemShapeDefaults.CardTopShape
            else -> RoundedCornerShape(
                topStart = outerRadius,
                topEnd = outerRadius,
                bottomStart = innerRadius,
                bottomEnd = innerRadius
            )
        }
        isLast -> when {
            usesDefaultInner && outerRadius == SegmentedItemShapeDefaults.SongOuterCornerRadius ->
                SegmentedItemShapeDefaults.SongBottomShape
            usesDefaultInner && outerRadius == SegmentedItemShapeDefaults.CardOuterCornerRadius ->
                SegmentedItemShapeDefaults.CardBottomShape
            else -> RoundedCornerShape(
                topStart = innerRadius,
                topEnd = innerRadius,
                bottomStart = outerRadius,
                bottomEnd = outerRadius
            )
        }
        usesDefaultInner -> SegmentedItemShapeDefaults.MiddleShape
        else -> RoundedCornerShape(innerRadius)
    }
}

fun Modifier.clipCardCornersFallback(shape: Shape): Modifier = clip(shape)

fun Modifier.seamlessSelectionScale(scale: Float): Modifier = graphicsLayer {
    scaleX = scale
    scaleY = scale
}
