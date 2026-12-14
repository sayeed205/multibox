package com.hitarashi.multibox.utils

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class MetadataOnDemandCoordinatorTest {

    @Test
    fun `enforces single-flight claims and 12h 3d 7d exponential backoff`() = runTest {
        val coordinator = MetadataOnDemandCoordinator(maxTrackedKeys = 3)
        val t0 = 1_000_000_000L

        assertEquals(listOf("a", "b"), coordinator.claimEligible(listOf(" a ", "b", ""), t0))
        // In-flight keys cannot be claimed concurrently.
        assertEquals(listOf("c"), coordinator.claimEligible(listOf("a", "b", "c"), t0))

        // Unprocessed release makes "c" claimable again immediately without failure penalty.
        coordinator.releaseUnprocessed(listOf("c"))
        assertEquals(listOf("c"), coordinator.claimEligible(listOf("c"), t0))

        // Failure 1 -> 12h backoff.
        val twelveHoursMs = 12L * 60L * 60L * 1000L
        coordinator.markFailed("a", t0)
        assertEquals(emptyList(), coordinator.claimEligible(listOf("a"), t0 + twelveHoursMs - 1L))
        assertEquals(listOf("a"), coordinator.claimEligible(listOf("a"), t0 + twelveHoursMs))

        // Failure 2 -> 3d backoff.
        val threeDaysMs = 3L * 24L * 60L * 60L * 1000L
        val t1 = t0 + twelveHoursMs
        coordinator.markFailed("a", t1)
        assertEquals(emptyList(), coordinator.claimEligible(listOf("a"), t1 + threeDaysMs - 1L))
        assertEquals(listOf("a"), coordinator.claimEligible(listOf("a"), t1 + threeDaysMs))

        // Failure 3 -> 7d backoff; markSucceeded clears failure state.
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        val t2 = t1 + threeDaysMs
        coordinator.markFailed("a", t2)
        assertEquals(emptyList(), coordinator.claimEligible(listOf("a"), t2 + sevenDaysMs - 1L))
        assertEquals(listOf("a"), coordinator.claimEligible(listOf("a"), t2 + sevenDaysMs))

        coordinator.markSucceeded("a")
        assertEquals(listOf("a"), coordinator.claimEligible(listOf("a"), t2 + sevenDaysMs))
    }
}
