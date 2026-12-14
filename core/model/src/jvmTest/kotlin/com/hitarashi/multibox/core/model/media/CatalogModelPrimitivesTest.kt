package com.hitarashi.multibox.core.model.media

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test

class CatalogModelPrimitivesTest {

    @Test
    fun `MediaExternalIds mergeWith fills missing fields without overwriting base`() {
        val base = MediaExternalIds(tmdb = "603", anilist = "1")
        val extra = MediaExternalIds(
            tmdb = "999",
            imdb = "tt0133093",
            kitsu = "42",
            shikimori = "7",
            bangumi = "88"
        )
        val merged = base.mergeWith(extra)
        assertThat(merged.tmdb).isEqualTo("603")
        assertThat(merged.anilist).isEqualTo("1")
        assertThat(merged.imdb).isEqualTo("tt0133093")
        assertThat(merged.kitsu).isEqualTo("42")
        assertThat(merged.shikimori).isEqualTo("7")
        assertThat(merged.bangumi).isEqualTo("88")
    }

    @Test
    fun `PersonNameNormalizer dedupe prefers mixed case and non-comma ordering`() {
        val deduped = PersonNameNormalizer.dedupe(
            listOf("ITO, Junji", "Junji Ito", "Takehiko Inoue", "INOUE Takehiko")
        )
        assertThat(deduped).containsExactly("Junji Ito", "Takehiko Inoue").inOrder()
    }

    @Test
    fun `ExpectedCatalogSequence handles start middle trailing gaps and specials guard`() {
        val gapped = ExpectedCatalogSequence.computeMissingNumbers(
            coveredIntegers = setOf(2, 4, 5, 6, 7),
            maxUploadedInt = 7,
            uploadedTotalCount = 5,
            hasAnyUploaded = true,
            apiTargetMax = 9
        )
        assertThat(gapped).containsExactly(1, 3, 8, 9).inOrder()

        val specialsGuard = ExpectedCatalogSequence.computeMissingNumbers(
            coveredIntegers = setOf(1, 2),
            maxUploadedInt = 2,
            uploadedTotalCount = 4,
            hasAnyUploaded = true,
            apiTargetMax = 3
        )
        assertThat(specialsGuard).isEmpty()
    }

    @Test
    fun `MediaSeasonMerger merges first-wins and incoming-preferred modes cleanly`() {
        val base = listOf(MediaSeasonMetadata(seasonNumber = 1, name = "S1", episodeCount = 12))
        val incoming = listOf(
            MediaSeasonMetadata(
                seasonNumber = 1,
                name = "Ignored",
                episodeCount = 13,
                episodes = listOf(MediaExpectedEpisode(1, 1, "Pilot"))
            ),
            MediaSeasonMetadata(seasonNumber = 2, episodeCount = 10)
        )

        val defaultMerged = MediaSeasonMerger.merge(listOf(base, incoming))
        assertThat(defaultMerged).hasSize(2)
        assertThat(defaultMerged[0].name).isEqualTo("S1")
        assertThat(defaultMerged[0].episodeCount).isEqualTo(12)
        assertThat(defaultMerged[0].episodes).hasSize(1)

        val incomingPreferred = MediaSeasonMerger.merge(listOf(base, incoming), preferIncomingEpisodes = true)
        assertThat(incomingPreferred[0].episodeCount).isEqualTo(13)
    }

    @Test
    fun `CatalogPreviewStore stages hits, refreshes uncached keys, and yields to local DB`() = runTest {
        val localFlow = MutableStateFlow<String?>(null)
        val store = CatalogPreviewStore<Pair<String, String>, String>(
            keyOfHit = { it.first },
            buildModel = { key, hit, _ -> hit?.second ?: "fallback:$key" }
        )
        val key = store.stageHit("k1" to "Initial")
        assertThat(key).isEqualTo("k1")

        store.refresh(
            key = "k1",
            force = false,
            isResolved = { it.startsWith("Resolved:") },
            fetchAndResolve = { _, _ -> "Resolved:Matrix" }
        )
        assertThat(store.observeOrPreview("k1", localFlow, { false }, {}).first())
            .isEqualTo("Resolved:Matrix")

        store.refresh(
            key = "k2",
            force = false,
            isResolved = { it.startsWith("Resolved:") },
            canResolveWithoutHit = { it.startsWith("k") },
            fetchAndResolve = { _, _ -> "Resolved:FromKey" }
        )
        assertThat(store.currentModel("k2")).isEqualTo("Resolved:FromKey")

        localFlow.value = "LocalDBRow"
        assertThat(store.observeOrPreview("k1", localFlow, { true }, {}).first())
            .isEqualTo("LocalDBRow")
    }
}
