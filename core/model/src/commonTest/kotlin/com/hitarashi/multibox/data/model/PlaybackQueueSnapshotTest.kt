package com.hitarashi.multibox.data.model

import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackQueueSnapshotTest {

    @Test
    fun windowAroundIndexPreservesFullListWithinLimit() {
        val items = List(10) { "id-$it" }
        val (sliced, shiftedIndex) = items.windowAroundIndex(targetIndex = 7, maxItems = 20)
        assertEquals(items, sliced)
        assertEquals(7, shiftedIndex)
    }

    @Test
    fun windowAroundIndexCentersAroundMiddleAndAdjustsEdgeSlices() {
        val items = List(1_000) { "id-$it" }

        val (midSlice, midIdx) = items.windowAroundIndex(targetIndex = 500, maxItems = 100)
        assertEquals(100, midSlice.size)
        assertEquals("id-500", midSlice[midIdx])
        assertEquals("id-450", midSlice.first())
        assertEquals("id-549", midSlice.last())

        val (headSlice, headIdx) = items.windowAroundIndex(targetIndex = 5, maxItems = 100)
        assertEquals(100, headSlice.size)
        assertEquals(5, headIdx)
        assertEquals("id-0", headSlice.first())

        val (tailSlice, tailIdx) = items.windowAroundIndex(targetIndex = 998, maxItems = 100)
        assertEquals(100, tailSlice.size)
        assertEquals(98, tailIdx)
        assertEquals("id-999", tailSlice.last())
    }

    @Test
    fun boundedSnapshotCapsOversizedQueueAroundCurrentMediaId() {
        val items = List(600) { idx ->
            PlaybackQueueItemSnapshot(mediaId = "m-$idx", uri = "tg://file/$idx")
        }
        val snapshot = PlaybackQueueSnapshot(
            items = items,
            currentMediaId = "m-320",
            currentIndex = 0,
            currentPositionMs = 12_345L,
            playWhenReady = true
        )

        val bounded = snapshot.bounded(maxItems = 50)
        assertEquals(50, bounded.items.size)
        assertEquals("m-320", bounded.currentMediaId)
        assertEquals("m-320", bounded.items[bounded.currentIndex].mediaId)
        assertEquals(12_345L, bounded.currentPositionMs)
    }
}
