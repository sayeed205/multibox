/*
 * ArchiveTune / Metrolist hybrid design adapted for Multibox (GPL-3.0).
 */
package com.hitarashi.multibox.core.lyrics

import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

data class EvaluatedLyricsCandidate(
    val candidate: RemoteLyricsCandidate,
    val tier: LyricsTimingTier,
    val providerPriorityIndex: Int
)

sealed interface LyricsRaceOutcome {
    data class Found(val best: EvaluatedLyricsCandidate) : LyricsRaceOutcome
    data object NotFound : LyricsRaceOutcome
    data object Unavailable : LyricsRaceOutcome
}

sealed interface ProviderStreamEvent {
    val providerId: LyricsProviderId

    data class Started(override val providerId: LyricsProviderId) : ProviderStreamEvent
    data class Match(
        override val providerId: LyricsProviderId,
        val candidate: RemoteLyricsCandidate,
        val tier: LyricsTimingTier
    ) : ProviderStreamEvent
    data class Completed(
        override val providerId: LyricsProviderId,
        val count: Int,
        val failed: Boolean
    ) : ProviderStreamEvent
}

@OptIn(ExperimentalAtomicApi::class, ExperimentalTime::class)
class RemoteLyricsRaceEngine(
    private val ioDispatcher: CoroutineDispatcher = platformIoDispatcher,
    private val timeMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val perProviderTimeoutMs: Long = DEFAULT_PROVIDER_TIMEOUT_MS,
    private val overallTimeoutMs: Long = DEFAULT_FETCH_TIMEOUT_MS,
    private val qualityGraceMs: Long = DEFAULT_QUALITY_GRACE_MS,
    private val priorityGraceMs: Long = DEFAULT_PRIORITY_GRACE_MS,
    private val maxConcurrentProviders: Int = DEFAULT_MAX_CONCURRENCY
) {

    suspend fun raceBest(
        query: LyricsTrackQuery,
        providers: List<RemoteLyricsProvider>,
        preferWordSynced: Boolean = true,
        classify: suspend (RemoteLyricsCandidate) -> EvaluatedLyricsCandidate?,
        onIntermediateBest: suspend (EvaluatedLyricsCandidate) -> Unit = {}
    ): LyricsRaceOutcome = withContext(ioDispatcher) {
        if (providers.isEmpty()) return@withContext LyricsRaceOutcome.Unavailable

        val permits = Semaphore(maxConcurrentProviders)
        val anyAnswered = AtomicBoolean(false)
        val anyFailed = AtomicBoolean(false)

        supervisorScope {
            val jobs: List<Deferred<EvaluatedLyricsCandidate?>> = providers.mapIndexed { index, provider ->
                async {
                    permits.withPermit {
                        val fetched = try {
                            withTimeoutOrNull(perProviderTimeoutMs) {
                                provider.fetchCandidates(query, limit = 1)
                            }
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (io: IOException) {
                            anyFailed.store(true)
                            return@withPermit null
                        } catch (_: Exception) {
                            anyAnswered.store(true)
                            return@withPermit null
                        }

                        if (fetched == null) {
                            anyFailed.store(true)
                            return@withPermit null
                        }

                        anyAnswered.store(true)
                        val candidate = fetched.firstOrNull() ?: return@withPermit null
                        classify(candidate)?.copy(providerPriorityIndex = index)
                    }
                }
            }

            val pending = jobs.toMutableList()
            val completed = BooleanArray(providers.size)
            var best: EvaluatedLyricsCandidate? = null
            var deadline = timeMillis() + overallTimeoutMs

            try {
                while (pending.isNotEmpty()) {
                    val remaining = deadline - timeMillis()
                    if (remaining <= 0L) break

                    val selectedPair = withTimeoutOrNull(remaining) {
                        select<Pair<Deferred<EvaluatedLyricsCandidate?>, EvaluatedLyricsCandidate?>> {
                            pending.forEach { deferred ->
                                deferred.onAwait { deferred to it }
                            }
                        }
                    } ?: run {
                        anyFailed.store(true)
                        break
                    }

                    val (finished, result) = selectedPair
                    val finishedIdx = jobs.indexOf(finished)
                    if (finishedIdx >= 0) completed[finishedIdx] = true
                    pending.remove(finished)

                    if (result != null && isBetterCandidate(result, best, preferWordSynced)) {
                        best = result
                        onIntermediateBest(result)
                        val grace = if (result.tier == LyricsTimingTier.WORD_SYNCED) {
                            priorityGraceMs
                        } else {
                            qualityGraceMs
                        }
                        deadline = minOf(deadline, timeMillis() + grace)
                    }

                    val currentBest = best
                    if (currentBest != null && currentBest.tier == LyricsTimingTier.WORD_SYNCED) {
                        val higherTierStillPending = (0 until currentBest.providerPriorityIndex).any { !completed[it] }
                        if (!higherTierStillPending) break
                    }
                }

                val finalBest = best
                when {
                    finalBest != null -> LyricsRaceOutcome.Found(finalBest)
                    anyAnswered.load() && !anyFailed.load() -> LyricsRaceOutcome.NotFound
                    else -> LyricsRaceOutcome.Unavailable
                }
            } finally {
                jobs.forEach { it.cancel() }
            }
        }
    }

    fun streamSearch(
        query: LyricsTrackQuery,
        providers: List<RemoteLyricsProvider>,
        limitPerProvider: Int = 4,
        classify: suspend (RemoteLyricsCandidate, Int) -> EvaluatedLyricsCandidate?
    ): Flow<ProviderStreamEvent> = channelFlow {
        if (providers.isEmpty()) return@channelFlow
        val permits = Semaphore(maxConcurrentProviders)

        providers.forEachIndexed { index, provider ->
            launch(ioDispatcher) {
                send(ProviderStreamEvent.Started(provider.id))
                var failed = false
                var emitted = 0
                try {
                    val items = permits.withPermit {
                        withTimeoutOrNull(perProviderTimeoutMs) {
                            provider.fetchCandidates(query, limit = limitPerProvider)
                        } ?: run {
                            failed = true
                            emptyList()
                        }
                    }
                    for (item in items) {
                        val evaluated = classify(item, index) ?: continue
                        emitted++
                        send(ProviderStreamEvent.Match(provider.id, evaluated.candidate, evaluated.tier))
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    failed = true
                }
                send(ProviderStreamEvent.Completed(provider.id, emitted, failed))
            }
        }
    }

    internal fun isBetterCandidate(
        candidate: EvaluatedLyricsCandidate,
        currentBest: EvaluatedLyricsCandidate?,
        preferWordSynced: Boolean
    ): Boolean {
        if (currentBest == null) return candidate.tier != LyricsTimingTier.NONE

        if (preferWordSynced && candidate.tier != currentBest.tier) {
            return candidate.tier.tierValue > currentBest.tier.tierValue
        }

        val candidateSynced = candidate.tier.tierValue >= LyricsTimingTier.LINE_SYNCED.tierValue
        val currentSynced = currentBest.tier.tierValue >= LyricsTimingTier.LINE_SYNCED.tierValue
        if (candidateSynced != currentSynced) return candidateSynced

        if (candidate.providerPriorityIndex != currentBest.providerPriorityIndex) {
            return candidate.providerPriorityIndex < currentBest.providerPriorityIndex
        }
        if (candidate.tier != currentBest.tier) {
            return candidate.tier.tierValue > currentBest.tier.tierValue
        }
        return candidate.candidate.matchScore > currentBest.candidate.matchScore
    }

    companion object {
        const val DEFAULT_PROVIDER_TIMEOUT_MS = 7_000L
        const val DEFAULT_FETCH_TIMEOUT_MS = 12_000L
        const val DEFAULT_QUALITY_GRACE_MS = 1_500L
        const val DEFAULT_PRIORITY_GRACE_MS = 350L
        const val DEFAULT_MAX_CONCURRENCY = 5
    }
}
