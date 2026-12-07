package com.hitarashi.multibox.core.clients.reading

import com.hitarashi.multibox.core.clients.ReadingMetadataClient
import com.hitarashi.multibox.core.clients.ReadingSearchHit
import com.hitarashi.multibox.core.clients.ResolvedReadingMetadata
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.model.media.MediaArtworkOption
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.MediaProviderRating
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Deep implementation of [ReadingMetadataClient] coordinating parallel enrichment across
 * AniList Manga, MangaDex, MangaUpdates, Jikan (MAL), Kitsu, OpenLibrary, ComicVine, and Metron.
 */
@Singleton
class CompositeReadingMetadataClient @Inject constructor(
    private val aniListAdapter: AniListMetadataAdapter,
    private val mangaDexAdapter: MangaDexMetadataAdapter,
    private val mangaUpdatesAdapter: MangaUpdatesMetadataAdapter,
    private val jikanAdapter: JikanReadingMetadataAdapter,
    private val kitsuAdapter: KitsuReadingMetadataAdapter,
    private val openLibraryAdapter: OpenLibraryMetadataAdapter,
    private val comicVineAdapter: ComicVineMetadataAdapter,
    private val metronAdapter: MetronMetadataAdapter,
    private val wikipediaChaptersAdapter: WikipediaReadingChaptersAdapter?
) : ReadingMetadataClient {

    constructor(
        aniListAdapter: AniListMetadataAdapter,
        mangaDexAdapter: MangaDexMetadataAdapter,
        mangaUpdatesAdapter: MangaUpdatesMetadataAdapter,
        jikanAdapter: JikanReadingMetadataAdapter,
        kitsuAdapter: KitsuReadingMetadataAdapter,
        openLibraryAdapter: OpenLibraryMetadataAdapter,
        comicVineAdapter: ComicVineMetadataAdapter,
        metronAdapter: MetronMetadataAdapter
    ) : this(
        aniListAdapter = aniListAdapter,
        mangaDexAdapter = mangaDexAdapter,
        mangaUpdatesAdapter = mangaUpdatesAdapter,
        jikanAdapter = jikanAdapter,
        kitsuAdapter = kitsuAdapter,
        openLibraryAdapter = openLibraryAdapter,
        comicVineAdapter = comicVineAdapter,
        metronAdapter = metronAdapter,
        wikipediaChaptersAdapter = null
    )

    override suspend fun resolveReading(
        type: ReadingMediaType,
        ids: MediaExternalIds,
        titleHint: String?
    ): Result<ResolvedReadingMetadata?> = withContext(Dispatchers.IO) {
        runCatching {
            when (type) {
                ReadingMediaType.COMIC -> resolveComic(ids, titleHint)
                ReadingMediaType.NOVEL -> resolveNovel(ids, titleHint)
                else -> resolveMangaFamily(ids, titleHint)
            }
        }
    }

    override suspend fun searchReadings(
        query: String,
        type: ReadingMediaType?
    ): Result<List<ReadingSearchHit>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) return@runCatching emptyList()

            when (type) {
                ReadingMediaType.COMIC -> coroutineScope {
                    val cv = async { withTimeoutOrNull(4_500L) { comicVineAdapter.search(clean) }.orEmpty() }
                    val metron = async { withTimeoutOrNull(4_500L) { metronAdapter.search(clean) }.orEmpty() }
                    val mu = async { withTimeoutOrNull(4_500L) { mangaUpdatesAdapter.search(clean, type) }.orEmpty() }
                    (cv.await() + metron.await() + mu.await()).distinctBy { it.ids.cv ?: it.ids.metron ?: it.ids.mu ?: it.title }
                }
                ReadingMediaType.NOVEL -> coroutineScope {
                    val ol = async { withTimeoutOrNull(4_500L) { openLibraryAdapter.search(clean) }.orEmpty() }
                    val al = async { withTimeoutOrNull(4_500L) { aniListAdapter.searchReadings(clean, type) }.orEmpty() }
                    (ol.await() + al.await()).distinctBy { it.ids.ol ?: it.ids.anilist ?: it.title }
                }
                else -> coroutineScope {
                    val al = async { withTimeoutOrNull(4_500L) { aniListAdapter.searchReadings(clean, type) }.orEmpty() }
                    val md = async { withTimeoutOrNull(4_500L) { mangaDexAdapter.search(clean, type) }.orEmpty() }
                    val mu = async { withTimeoutOrNull(4_500L) { mangaUpdatesAdapter.search(clean, type) }.orEmpty() }
                    val jk = async { withTimeoutOrNull(4_500L) { jikanAdapter.search(clean, type) }.orEmpty() }
                    val kt = async { withTimeoutOrNull(4_500L) { kitsuAdapter.search(clean, type) }.orEmpty() }
                    (al.await() + md.await() + mu.await() + jk.await() + kt.await())
                        .distinctBy { it.ids.anilist ?: it.ids.mal ?: it.ids.md ?: it.ids.mu ?: it.ids.kitsu ?: it.title }
                }
            }
        }
    }

    private suspend fun resolveMangaFamily(
        ids: MediaExternalIds,
        titleHint: String?
    ): ResolvedReadingMetadata? = coroutineScope {
        // First pass: resolve direct ID sources (MangaDex often bridges al/mal/mu/kt IDs cleanly).
        val mdFirst = if (!ids.md.isNullOrBlank()) {
            withTimeoutOrNull(4_500L) { mangaDexAdapter.resolve(ids, null) }
        } else {
            null
        }
        val bridgedIds = mergeIds(ids, mdFirst?.ids)
        val effectiveHint = titleHint ?: mdFirst?.title

        val alDef = async {
            if (!bridgedIds.anilist.isNullOrBlank() || !bridgedIds.mal.isNullOrBlank() || !effectiveHint.isNullOrBlank()) {
                withTimeoutOrNull(4_500L) { aniListAdapter.resolveReading(bridgedIds, effectiveHint) }
            } else {
                null
            }
        }
        val jikanDef = async {
            if (!bridgedIds.mal.isNullOrBlank()) {
                withTimeoutOrNull(4_500L) { jikanAdapter.resolve(bridgedIds) }
            } else {
                null
            }
        }
        val muDef = async {
            if (!bridgedIds.mu.isNullOrBlank() || !effectiveHint.isNullOrBlank()) {
                withTimeoutOrNull(4_500L) { mangaUpdatesAdapter.resolve(bridgedIds, effectiveHint) }
            } else {
                null
            }
        }
        val kitsuDef = async {
            if (!bridgedIds.kitsu.isNullOrBlank() || !effectiveHint.isNullOrBlank()) {
                withTimeoutOrNull(8_500L) { kitsuAdapter.resolve(bridgedIds, effectiveHint) }
            } else {
                null
            }
        }
        val mdFallbackDef = async {
            if (mdFirst == null && !effectiveHint.isNullOrBlank()) {
                withTimeoutOrNull(4_500L) { mangaDexAdapter.resolve(bridgedIds, effectiveHint) }
            } else {
                mdFirst
            }
        }

        val candidates = listOfNotNull(
            alDef.await(),
            mdFallbackDef.await(),
            jikanDef.await(),
            muDef.await(),
            kitsuDef.await()
        )
        val merged = mergeReadingMetadata(bridgedIds, candidates) ?: return@coroutineScope null
        enrichMissingChapterTitlesFromWikipedia(merged, titleHint)
    }

    private suspend fun resolveComic(
        ids: MediaExternalIds,
        titleHint: String?
    ): ResolvedReadingMetadata? = coroutineScope {
        val cvDef = async { withTimeoutOrNull(4_500L) { comicVineAdapter.resolve(ids, titleHint) } }
        val metronDef = async { withTimeoutOrNull(4_500L) { metronAdapter.resolve(ids, titleHint) } }
        val muDef = async {
            if (!ids.mu.isNullOrBlank()) withTimeoutOrNull(4_500L) { mangaUpdatesAdapter.resolve(ids, titleHint) }
            else null
        }
        val merged = mergeReadingMetadata(ids, listOfNotNull(cvDef.await(), metronDef.await(), muDef.await()))
            ?: return@coroutineScope null
        enrichMissingChapterTitlesFromWikipedia(merged, titleHint)
    }

    private suspend fun enrichMissingChapterTitlesFromWikipedia(
        merged: ResolvedReadingMetadata,
        titleHint: String?
    ): ResolvedReadingMetadata {
        val adapter = wikipediaChaptersAdapter ?: return merged
        val expected = merged.chaptersCount ?: 0
        val currentSize = merged.chapterTitles.size
        val needsFallback = currentSize == 0 || (expected > 0 && currentSize * 5 < expected * 4)
        if (!needsFallback) return merged

        val wikiTitles = withTimeoutOrNull(6_000L) {
            val candidates = buildList {
                add(merged.title)
                titleHint?.takeIf { it.isNotBlank() }?.let(::add)
                addAll(merged.alternativeTitles.take(3))
            }
            adapter.fetchChapterTitles(candidates)
        }.orEmpty()
        if (wikiTitles.isEmpty()) return merged

        val combined = LinkedHashMap(merged.chapterTitles)
        for ((k, v) in wikiTitles) {
            if (v.isNotBlank()) combined.putIfAbsent(k, v)
        }
        return merged.copy(chapterTitles = combined)
    }

    private suspend fun resolveNovel(
        ids: MediaExternalIds,
        titleHint: String?
    ): ResolvedReadingMetadata? = coroutineScope {
        val olDef = async { withTimeoutOrNull(4_500L) { openLibraryAdapter.resolve(ids, titleHint) } }
        val alDef = async {
            if (!ids.anilist.isNullOrBlank() || !ids.mal.isNullOrBlank()) {
                withTimeoutOrNull(4_500L) { aniListAdapter.resolveReading(ids, titleHint) }
            } else {
                null
            }
        }
        val muDef = async {
            if (!ids.mu.isNullOrBlank()) withTimeoutOrNull(4_500L) { mangaUpdatesAdapter.resolve(ids, titleHint) }
            else null
        }
        mergeReadingMetadata(ids, listOfNotNull(olDef.await(), alDef.await(), muDef.await()))
    }

    private fun mergeReadingMetadata(
        seedIds: MediaExternalIds,
        sources: List<ResolvedReadingMetadata>
    ): ResolvedReadingMetadata? {
        if (sources.isEmpty()) return null
        val primary = sources.first()
        var mergedIds = seedIds
        for (src in sources) {
            mergedIds = mergeIds(mergedIds, src.ids)
        }
        val ratings: List<MediaProviderRating> = sources
            .flatMap { it.providerRatings }
            .distinctBy { it.provider }
        val artworks: List<MediaArtworkOption> = sources
            .flatMap { it.artworkOptions }
            .distinctBy { "${it.kind.wireValue}|${it.url}" }
        val chapterTitles = LinkedHashMap<String, String>()
        for (src in sources) {
            for ((chKey, chTitle) in src.chapterTitles) {
                if (chTitle.isNotBlank()) {
                    chapterTitles.putIfAbsent(chKey, chTitle)
                }
            }
        }

        return ResolvedReadingMetadata(
            title = primary.title,
            originalTitle = sources.firstNotNullOfOrNull { it.originalTitle },
            alternativeTitles = sources.flatMap { it.alternativeTitles }.distinct(),
            overview = sources.firstNotNullOfOrNull { it.overview },
            releaseYear = sources.firstNotNullOfOrNull { it.releaseYear },
            endYear = sources.firstNotNullOfOrNull { it.endYear },
            coverUrl = sources.firstNotNullOfOrNull { it.coverUrl },
            bannerUrl = sources.firstNotNullOfOrNull { it.bannerUrl },
            authors = dedupePersonNames(sources.flatMap { it.authors }),
            artists = dedupePersonNames(sources.flatMap { it.artists }),
            publishers = sources.flatMap { it.publishers }.distinct(),
            genres = sources.flatMap { it.genres }.distinct(),
            tags = sources.flatMap { it.tags }.distinct(),
            status = sources.firstNotNullOfOrNull { it.status },
            chaptersCount = sources.mapNotNull { it.chaptersCount }.maxOrNull(),
            volumesCount = sources.mapNotNull { it.volumesCount }.maxOrNull(),
            rating = ratings.firstOrNull()?.normalizedTenScale ?: primary.rating,
            recommendedDirection = sources.firstNotNullOfOrNull { it.recommendedDirection },
            ids = mergedIds,
            providerRatings = ratings,
            artworkOptions = artworks,
            chapterTitles = chapterTitles
        )
    }

    private fun dedupePersonNames(names: List<String>): List<String> {
        if (names.isEmpty()) return emptyList()
        val chosenByKey = LinkedHashMap<String, String>()
        for (raw in names) {
            val cleaned = raw.replace(Regex("\\s+"), " ").trim()
            if (cleaned.isBlank()) continue
            val tokens = cleaned
                .lowercase(java.util.Locale.ROOT)
                .replace(",", " ")
                .replace(".", " ")
                .split(Regex("\\s+"))
                .filter { it.isNotBlank() }
                .sorted()
            if (tokens.isEmpty()) continue
            val key = tokens.joinToString(" ")
            val current = chosenByKey[key]
            if (current == null || creatorPreferenceScore(cleaned) > creatorPreferenceScore(current)) {
                chosenByKey[key] = cleaned
            }
        }
        return chosenByKey.values.toList()
    }

    private fun creatorPreferenceScore(name: String): Int {
        val hasLower = name.any { it.isLowerCase() }
        val hasUpper = name.any { it.isUpperCase() }
        val mixedCase = if (hasLower && hasUpper) 2 else 0
        val noComma = if (!name.contains(',')) 1 else 0
        return mixedCase + noComma
    }

    private fun mergeIds(base: MediaExternalIds, extra: MediaExternalIds?): MediaExternalIds {
        if (extra == null) return base
        return base.copy(
            anilist = base.anilist ?: extra.anilist,
            mal = base.mal ?: extra.mal,
            kitsu = base.kitsu ?: extra.kitsu,
            mu = base.mu ?: extra.mu,
            md = base.md ?: extra.md,
            cv = base.cv ?: extra.cv,
            metron = base.metron ?: extra.metron,
            nu = base.nu ?: extra.nu,
            shikimori = base.shikimori ?: extra.shikimori,
            bangumi = base.bangumi ?: extra.bangumi,
            isbn = base.isbn ?: extra.isbn,
            ol = base.ol ?: extra.ol
        )
    }
}
