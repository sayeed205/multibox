package com.hitarashi.multibox.core.lyrics

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException

class RemoteLyricsRaceEngineTest {

    private fun engine() = RemoteLyricsRaceEngine(
        perProviderTimeoutMs = 1_500L,
        overallTimeoutMs = 3_000L,
        qualityGraceMs = 400L,
        priorityGraceMs = 150L
    )

    private fun classifier(tierFor: (String) -> LyricsTimingTier): suspend (RemoteLyricsCandidate) -> EvaluatedLyricsCandidate? =
        { candidate ->
            EvaluatedLyricsCandidate(
                candidate = candidate,
                tier = tierFor(candidate.rawLyrics),
                providerPriorityIndex = 0
            )
        }

    @Test
    fun raceBest_waitsGraceWindowAndUpgradesLineSyncedToWordSynced() = runTest {
        val fastLineProvider = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.LRCLIB
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int): List<RemoteLyricsCandidate> {
                delay(20)
                return listOf(
                    RemoteLyricsCandidate(id, "LRCLIB", "[00:01.00]Line synced", timingHint = LyricsTimingTier.LINE_SYNCED)
                )
            }
        }
        val wordSyncedProvider = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.BETTER_LYRICS
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int): List<RemoteLyricsCandidate> {
                delay(120)
                return listOf(
                    RemoteLyricsCandidate(id, "BetterLyrics", "<tt>Word</tt>", timingHint = LyricsTimingTier.WORD_SYNCED)
                )
            }
        }

        val intermediate = mutableListOf<LyricsProviderId>()
        val outcome = engine().raceBest(
            query = LyricsTrackQuery("Song", "Artist"),
            providers = listOf(fastLineProvider, wordSyncedProvider),
            preferWordSynced = true,
            classify = classifier { raw ->
                if (raw.startsWith("<tt>")) LyricsTimingTier.WORD_SYNCED else LyricsTimingTier.LINE_SYNCED
            },
            onIntermediateBest = { intermediate += it.candidate.providerId }
        )

        assertThat(intermediate).containsExactly(LyricsProviderId.LRCLIB, LyricsProviderId.BETTER_LYRICS).inOrder()
        val found = outcome as LyricsRaceOutcome.Found
        assertThat(found.best.candidate.providerId).isEqualTo(LyricsProviderId.BETTER_LYRICS)
        assertThat(found.best.tier).isEqualTo(LyricsTimingTier.WORD_SYNCED)
    }

    @Test
    fun raceBest_returnsNotFoundWhenAllRespondEmptyWithoutErrors() = runTest {
        val emptyA = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.BETTER_LYRICS
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int) = emptyList<RemoteLyricsCandidate>()
        }
        val emptyB = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.LRCLIB
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int) = emptyList<RemoteLyricsCandidate>()
        }

        val outcome = engine().raceBest(
            query = LyricsTrackQuery("Missing", "Artist"),
            providers = listOf(emptyA, emptyB),
            classify = classifier { LyricsTimingTier.PLAIN }
        )

        assertThat(outcome).isEqualTo(LyricsRaceOutcome.NotFound)
    }

    @Test
    fun raceBest_returnsUnavailableWhenProviderThrowsIOException() = runTest {
        val emptyA = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.BETTER_LYRICS
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int) = emptyList<RemoteLyricsCandidate>()
        }
        val failingB = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.LRCLIB
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int): List<RemoteLyricsCandidate> {
                throw IOException("Network offline")
            }
        }

        val outcome = engine().raceBest(
            query = LyricsTrackQuery("Track", "Artist"),
            providers = listOf(emptyA, failingB),
            classify = classifier { LyricsTimingTier.PLAIN }
        )

        assertThat(outcome).isEqualTo(LyricsRaceOutcome.Unavailable)
    }

    @Test
    fun streamSearch_emitsStartedMatchAndCompletedEvents() = runTest {
        val providerA = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.BETTER_LYRICS
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int): List<RemoteLyricsCandidate> {
                return listOf(RemoteLyricsCandidate(id, "BetterLyrics", "<tt>word</tt>"))
            }
        }
        val providerB = object : RemoteLyricsProvider {
            override val id = LyricsProviderId.KUGOU
            override suspend fun fetchCandidates(query: LyricsTrackQuery, limit: Int): List<RemoteLyricsCandidate> {
                throw IOException("timeout")
            }
        }

        val events = engine().streamSearch(
            query = LyricsTrackQuery("Track", "Artist"),
            providers = listOf(providerA, providerB),
            classify = { candidate, index ->
                EvaluatedLyricsCandidate(candidate, LyricsTimingTier.WORD_SYNCED, index)
            }
        ).toList()

        assertThat(events.filterIsInstance<ProviderStreamEvent.Started>().map { it.providerId })
            .containsExactly(LyricsProviderId.BETTER_LYRICS, LyricsProviderId.KUGOU)
        assertThat(events.filterIsInstance<ProviderStreamEvent.Match>().map { it.providerId })
            .containsExactly(LyricsProviderId.BETTER_LYRICS)
        val completed = events.filterIsInstance<ProviderStreamEvent.Completed>()
        assertThat(completed.first { it.providerId == LyricsProviderId.KUGOU }.failed).isTrue()
        assertThat(completed.first { it.providerId == LyricsProviderId.BETTER_LYRICS }.count).isEqualTo(1)
    }
}
