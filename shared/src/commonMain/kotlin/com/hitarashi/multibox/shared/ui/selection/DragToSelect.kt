package com.hitarashi.multibox.shared.ui.selection

import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputEventHandler
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import co.touchlab.kermit.Logger
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val LogTag = "DragToSelect"
private val AutoScrollEdgeZone = 56.dp
private val MaxAutoScrollSpeed = 1000.dp
private const val MinAutoScrollFraction = 0.15f

class DragToSelectState<T : Any> {
    internal var isPointerDown = false
    internal var longPressedItem: T? = null

    fun onItemLongPressed(item: T) {
        if (isPointerDown) longPressedItem = item
    }
}

@Composable
fun <T : Any> rememberDragToSelectState(): DragToSelectState<T> = remember { DragToSelectState() }

fun <T : Any> Modifier.dragToSelect(
    state: DragToSelectState<T>,
    listState: LazyListState,
    itemAt: (index: Int) -> T?,
    itemKey: (T) -> Any,
    selectedKeys: () -> Set<Any>,
    onSelectionChange: (select: List<T>, deselect: List<T>) -> Unit,
    topInset: Dp = 0.dp,
    bottomInset: Dp = 0.dp
): Modifier = this then DragToSelectElement(
    state = state,
    listState = listState,
    itemAt = itemAt,
    itemKey = itemKey,
    selectedKeys = selectedKeys,
    onSelectionChange = onSelectionChange,
    topInset = topInset,
    bottomInset = bottomInset
)

private data class DragToSelectElement<T : Any>(
    val state: DragToSelectState<T>,
    val listState: LazyListState,
    val itemAt: (Int) -> T?,
    val itemKey: (T) -> Any,
    val selectedKeys: () -> Set<Any>,
    val onSelectionChange: (List<T>, List<T>) -> Unit,
    val topInset: Dp,
    val bottomInset: Dp
) : ModifierNodeElement<DragToSelectNode<T>>() {
    override fun create() = DragToSelectNode(
        state = state,
        listState = listState,
        itemAt = itemAt,
        itemKey = itemKey,
        selectedKeys = selectedKeys,
        onSelectionChange = onSelectionChange,
        topInset = topInset,
        bottomInset = bottomInset
    )

    override fun update(node: DragToSelectNode<T>) {
        node.update(state, listState, itemAt, itemKey, selectedKeys, onSelectionChange, topInset, bottomInset)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "dragToSelect"
        properties["topInset"] = topInset
        properties["bottomInset"] = bottomInset
    }
}

private object PassThroughNestedScrollConnection : NestedScrollConnection

private class DragToSelectNode<T : Any>(
    private var state: DragToSelectState<T>,
    private var listState: LazyListState,
    private var itemAt: (Int) -> T?,
    private var itemKey: (T) -> Any,
    private var selectedKeys: () -> Set<Any>,
    private var onSelectionChange: (List<T>, List<T>) -> Unit,
    private var topInset: Dp,
    private var bottomInset: Dp
) : DelegatingNode(), CompositionLocalConsumerModifierNode {

    private val pointerInputNode = delegate(
        SuspendingPointerInputModifierNode(PointerInputEventHandler { detectDragToSelect() })
    )
    private val nestedScrollDispatcher = NestedScrollDispatcher()

    init {
        delegate(nestedScrollModifierNode(PassThroughNestedScrollConnection, nestedScrollDispatcher))
    }

    private val isSelected: (T) -> Boolean = { item -> itemKey(item) in selectedKeys() }

    private var tracker: DragSelectionTracker<T>? = null
    private var rangeGate: DragRangeGate? = null
    private var edgeGate: AutoScrollEdgeGate? = null
    private var selectionLeftByDrag: Set<Any>? = null
    private var pointerInWindow = Offset.Zero
    private var pointerY = 0f
    private var bandTop = 0f
    private var bandBottom = 0f
    private var autoScrollVelocity = 0f
    private var autoScrollJob: Job? = null
    private var hasDispatchedNestedScroll = false

    fun update(
        state: DragToSelectState<T>,
        listState: LazyListState,
        itemAt: (Int) -> T?,
        itemKey: (T) -> Any,
        selectedKeys: () -> Set<Any>,
        onSelectionChange: (List<T>, List<T>) -> Unit,
        topInset: Dp,
        bottomInset: Dp
    ) {
        this.itemAt = itemAt
        this.itemKey = itemKey
        this.selectedKeys = selectedKeys
        this.onSelectionChange = onSelectionChange
        this.topInset = topInset
        this.bottomInset = bottomInset
        if (this.state !== state || this.listState !== listState) {
            this.state = state
            this.listState = listState
            pointerInputNode.resetPointerInputHandler()
        }
    }

    private suspend fun PointerInputScope.detectDragToSelect() = coroutineScope {
        val edgeZone = AutoScrollEdgeZone.toPx()
        val maxVelocity = MaxAutoScrollSpeed.toPx()
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val gestureState = state
            gestureState.isPointerDown = true
            gestureState.longPressedItem = null
            pointerInWindow = toWindow(down.position)
            var holdsList = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null || !change.pressed) break
                    if (!holdsList) {
                        gestureState.longPressedItem?.let { item ->
                            gestureState.longPressedItem = null
                            holdsList = startSelection(item, touchSlop)
                        }
                    }
                    pointerInWindow = toWindow(change.position)
                    if (!holdsList) continue
                    event.changes.forEach { it.consume() }
                    if (tracker == null) continue
                    rangeGate?.onPointerMoved(pointerInWindow.y)
                    updateGeometry()
                    selectUnderPointer()
                    updateAutoScroll(edgeZone, maxVelocity)
                }
            } finally {
                autoScrollVelocity = 0f
                autoScrollJob?.cancel()
                autoScrollJob = null
                if (hasDispatchedNestedScroll) {
                    hasDispatchedNestedScroll = false
                    launch { settleNestedScroll() }
                }
                tracker?.let { Logger.withTag(LogTag).d { "Drag-select ended on row ${it.currentIndex}" } }
                tracker = null
                selectionLeftByDrag = null
                rangeGate = null
                edgeGate = null
                gestureState.isPointerDown = false
                gestureState.longPressedItem = null
            }
        }
    }

    private fun toWindow(position: Offset): Offset = requireLayoutCoordinates().localToWindow(position)

    private fun startSelection(item: T, touchSlop: Float): Boolean {
        updateGeometry()
        val layoutInfo = listState.layoutInfo
        val anchor = anchorIndexOf(
            item = item,
            y = pointerY,
            viewportStartOffset = layoutInfo.viewportStartOffset,
            visibleItems = layoutInfo.visibleItemsInfo,
            itemAt = itemAt,
            itemKey = itemKey
        )
        if (anchor == null) {
            Logger.withTag(LogTag).w { "Drag-select not started: long-pressed row not on screen" }
            return false
        }
        val selecting = isSelected(item)
        tracker = DragSelectionTracker(anchor, itemKey(item), selecting, itemKey)
        selectionLeftByDrag = selectedKeys()
        rangeGate = DragRangeGate(startY = pointerInWindow.y, touchSlop = touchSlop)
        edgeGate = AutoScrollEdgeGate(startY = pointerInWindow.y, touchSlop = touchSlop)
        return true
    }

    private fun endDragEarly(tracker: DragSelectionTracker<T>, reason: String) {
        Logger.withTag(LogTag).d { "Drag-select ended on row ${tracker.currentIndex}: $reason" }
        this.tracker = null
        selectionLeftByDrag = null
        rangeGate = null
        edgeGate = null
        autoScrollVelocity = 0f
    }

    private fun endDragIfSelectionChangedElsewhere(tracker: DragSelectionTracker<T>): Boolean {
        if (selectedKeys() == selectionLeftByDrag) return false
        endDragEarly(tracker, "the selection changed outside it")
        return true
    }

    private fun selectUnderPointer() {
        val tracker = tracker ?: return
        if (endDragIfSelectionChangedElsewhere(tracker)) return
        if (rangeGate?.isOpen != true) return
        if (!tracker.isInPlace(itemAt)) {
            endDragEarly(tracker, "its rows moved")
            return
        }
        val y = if (bandBottom > bandTop) pointerY.coerceIn(bandTop, bandBottom - 1f) else pointerY
        val layoutInfo = listState.layoutInfo
        val index = itemIndexAtY(y, layoutInfo.viewportStartOffset, layoutInfo.visibleItemsInfo)
            ?: tracker.currentIndex
        val change = tracker.moveTo(index, itemAt, isSelected)
        if (change.isEmpty) return
        onSelectionChange(change.select, change.deselect)
        selectionLeftByDrag = selectedKeys()
        currentValueOf(LocalHapticFeedback).performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
    }

    private fun updateGeometry() {
        if (!isAttached) return
        val coordinates = requireLayoutCoordinates()
        val density = requireDensity()
        pointerY = coordinates.windowToLocal(pointerInWindow).y
        var top = 0f
        var bottom = coordinates.size.height.toFloat()
        val onScreen = coordinates.boundsInWindow()
        if (!onScreen.isEmpty) {
            top = maxOf(top, coordinates.windowToLocal(onScreen.topLeft).y)
            bottom = minOf(bottom, coordinates.windowToLocal(onScreen.bottomLeft).y)
        }
        bandTop = top + with(density) { topInset.toPx() }
        bandBottom = bottom - with(density) { bottomInset.toPx() }
    }

    private fun currentAutoScrollVelocity(edgeZone: Float, maxVelocity: Float): Float {
        val gate = edgeGate ?: return 0f
        val velocity = dragSelectAutoScrollVelocity(pointerY, bandTop, bandBottom, edgeZone, maxVelocity)
        return gate.filter(velocity, pointerInWindow.y)
    }

    private fun CoroutineScope.updateAutoScroll(edgeZone: Float, maxVelocity: Float) {
        autoScrollVelocity = currentAutoScrollVelocity(edgeZone, maxVelocity)
        if (autoScrollVelocity != 0f && autoScrollJob?.isActive != true) {
            autoScrollJob = launch { autoScroll(edgeZone, maxVelocity) }
        }
    }

    private suspend fun autoScroll(edgeZone: Float, maxVelocity: Float) {
        listState.scroll {
            var previousFrameNanos = withFrameNanos { it }
            while (autoScrollVelocity != 0f) {
                val frameNanos = withFrameNanos { it }
                val seconds = (frameNanos - previousFrameNanos) / 1_000_000_000f
                previousFrameNanos = frameNanos
                val tracker = tracker ?: break
                if (endDragIfSelectionChangedElsewhere(tracker)) break
                if (dispatchScroll(autoScrollVelocity * seconds) != 0f) rangeGate?.open()
                updateGeometry()
                selectUnderPointer()
                autoScrollVelocity = currentAutoScrollVelocity(edgeZone, maxVelocity)
            }
        }
    }

    private fun ScrollScope.dispatchScroll(delta: Float): Float {
        hasDispatchedNestedScroll = true
        val available = Offset(0f, -delta)
        val consumedByParents = nestedScrollDispatcher.dispatchPreScroll(available, NestedScrollSource.UserInput)
        val consumedByList = scrollBy(-(available - consumedByParents).y)
        return -consumedByParents.y + consumedByList
    }

    private suspend fun settleNestedScroll() {
        nestedScrollDispatcher.dispatchPostFling(consumed = Velocity.Zero, available = Velocity.Zero)
    }
}

internal data class DragSelectionChange<T>(
    val select: List<T>,
    val deselect: List<T>
) {
    val isEmpty: Boolean get() = select.isEmpty() && deselect.isEmpty()
}

internal class DragSelectionTracker<T : Any>(
    val anchorIndex: Int,
    private val anchorKey: Any,
    val selecting: Boolean,
    private val itemKey: (T) -> Any
) {
    private class Entry<T>(val item: T, val key: Any, val wasSelected: Boolean)

    var currentIndex: Int = anchorIndex
        private set

    private val entered = HashMap<Int, Entry<T>>()
    private val unresolved = LinkedHashSet<Int>()

    fun moveTo(
        index: Int,
        itemAt: (Int) -> T?,
        isSelected: (T) -> Boolean
    ): DragSelectionChange<T> {
        val previous = currentIndex
        currentIndex = index
        val select = ArrayList<T>()
        val deselect = ArrayList<T>()

        for (leaving in coveredOnlyBy(previous, other = index)) {
            unresolved.remove(leaving)
            val entry = entered[leaving] ?: continue
            if (entry.wasSelected != selecting) {
                if (entry.wasSelected) select += entry.item else deselect += entry.item
            }
        }

        for (entering in coveredOnlyBy(index, other = previous)) {
            unresolved += entering
        }
        val orderedRows = if (index >= anchorIndex) unresolved.sorted() else unresolved.sortedDescending()
        for (row in orderedRows) {
            val entry = entered[row] ?: itemAt(row)?.let { item ->
                Entry(item, itemKey(item), isSelected(item)).also { entered[row] = it }
            } ?: continue
            unresolved.remove(row)
            if (entry.wasSelected != selecting) {
                if (selecting) select += entry.item else deselect += entry.item
            }
        }

        return DragSelectionChange(select, deselect)
    }

    fun isInPlace(itemAt: (Int) -> T?): Boolean =
        rowShows(anchorIndex, anchorKey, itemAt) &&
            entered.all { (row, entry) -> rowShows(row, entry.key, itemAt) }

    private fun rowShows(row: Int, key: Any, itemAt: (Int) -> T?): Boolean {
        val item = itemAt(row) ?: return true
        return itemKey(item) == key
    }

    private fun coveredOnlyBy(end: Int, other: Int): IntProgression {
        val direction = (end - anchorIndex).sign
        if (direction == 0) return IntRange.EMPTY
        val start = if ((other - anchorIndex).sign == direction) other + direction else anchorIndex + direction
        return IntProgression.fromClosedRange(start, end, direction)
    }
}

internal fun itemIndexAtY(
    y: Float,
    viewportStartOffset: Int,
    visibleItems: List<LazyListItemInfo>
): Int? {
    if (visibleItems.isEmpty()) return null
    val contentY = y + viewportStartOffset
    val first = visibleItems.first()
    if (contentY < first.offset) return first.index
    val last = visibleItems.last()
    if (contentY >= last.offset + last.size) return last.index
    return visibleItems.firstOrNull { contentY >= it.offset && contentY < it.offset + it.size }?.index
}

internal fun <T : Any> anchorIndexOf(
    item: T,
    y: Float,
    viewportStartOffset: Int,
    visibleItems: List<LazyListItemInfo>,
    itemAt: (index: Int) -> T?,
    itemKey: (T) -> Any
): Int? {
    val contentY = y + viewportStartOffset
    val key = itemKey(item)
    return visibleItems
        .filter { row -> itemAt(row.index)?.let(itemKey) == key }
        .minByOrNull { row ->
            when {
                contentY < row.offset -> row.offset - contentY
                contentY >= row.offset + row.size -> contentY - (row.offset + row.size)
                else -> 0f
            }
        }
        ?.index
}

internal class DragRangeGate(
    private val startY: Float,
    private val touchSlop: Float
) {
    var isOpen = false
        private set

    fun onPointerMoved(y: Float): Boolean {
        if (abs(y - startY) > touchSlop) isOpen = true
        return isOpen
    }

    fun open() {
        isOpen = true
    }
}

internal fun dragSelectAutoScrollVelocity(
    y: Float,
    bandTop: Float,
    bandBottom: Float,
    edgeZone: Float,
    maxVelocity: Float
): Float {
    val bandHeight = bandBottom - bandTop
    if (bandHeight <= 0f || edgeZone <= 0f) return 0f
    val zone = minOf(edgeZone, bandHeight / 4f)
    val depth = when {
        y < bandTop + zone -> -(bandTop + zone - y) / zone
        y > bandBottom - zone -> (y - (bandBottom - zone)) / zone
        else -> return 0f
    }
    val speed = depth.coerceIn(-1f, 1f)
    return maxVelocity * if (speed < 0f) minOf(speed, -MinAutoScrollFraction) else maxOf(speed, MinAutoScrollFraction)
}

internal class AutoScrollEdgeGate(
    private val startY: Float,
    private val touchSlop: Float
) {
    private var topOpen = false
    private var bottomOpen = false

    fun filter(velocity: Float, y: Float): Float {
        if (velocity >= 0f || y < startY - touchSlop) topOpen = true
        if (velocity <= 0f || y > startY + touchSlop) bottomOpen = true
        return when {
            velocity < 0f && topOpen -> velocity
            velocity > 0f && bottomOpen -> velocity
            else -> 0f
        }
    }
}
