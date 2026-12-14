package com.hitarashi.multibox.core.clients

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.ComicVineMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.CompositeReadingMetadataClient
import com.hitarashi.multibox.core.clients.reading.JikanReadingMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.KitsuReadingMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.MangaDexMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.MangaUpdatesMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.MetronMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.OpenLibraryMetadataAdapter
import com.hitarashi.multibox.core.clients.reading.WikipediaReadingChaptersAdapter
import com.hitarashi.multibox.core.model.media.MediaExternalIds
import com.hitarashi.multibox.core.model.media.ReadingDirection
import com.hitarashi.multibox.core.model.media.ReadingMediaType
import com.sun.net.httpserver.HttpServer
import io.ktor.client.HttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap

class ReadingMetadataClientsTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val okHttp: HttpClient = createClientsKtorHttpClient(OkHttpClient())
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val routes = ConcurrentHashMap<String, (String) -> Pair<Int, String>>()

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val pathWithQuery = exchange.requestURI.path + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")
            val handler = routes[pathWithQuery] ?: routes[exchange.requestURI.path]
            val (code, body) = handler?.invoke(exchange.requestHeaders.getFirst("Authorization").orEmpty())
                ?: (404 to "{}")
            val bytes = body.toByteArray(Charsets.UTF_8)
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    @Test
    fun `CompositeReadingMetadataClient bridges MangaDex links and merges AniList Jikan MU Kitsu`() = runTest {
        routes["/md/manga/uuid-uzumaki?includes%5B%5D=cover_art&includes%5B%5D=author&includes%5B%5D=artist"] = { _ ->
            200 to """
                {
                  "data": {
                    "id": "uuid-uzumaki",
                    "attributes": {
                      "title": { "en": "Uzumaki" },
                      "altTitles": [{ "ja": "うずまき" }],
                      "description": { "en": "Curse of the spiral." },
                      "originalLanguage": "ja",
                      "status": "completed",
                      "year": 1998,
                      "lastChapter": "20",
                      "lastVolume": "3",
                      "links": { "al": "30436", "mal": "436", "mu": "1531", "kt": "1958" },
                      "tags": [{ "attributes": { "name": { "en": "Horror" }, "group": "genre" } }]
                    },
                    "relationships": [
                      { "type": "cover_art", "attributes": { "fileName": "uzumaki.jpg" } },
                      { "type": "author", "attributes": { "name": "Junji Ito" } }
                    ]
                  }
                }
            """.trimIndent()
        }
        routes["/md/statistics/manga/uuid-uzumaki"] = { _ ->
            200 to """{ "statistics": { "uuid-uzumaki": { "rating": { "bayesian": 8.7 } } } }"""
        }
        routes["/md/manga/uuid-uzumaki/feed"] = { _ ->
            200 to """
                {
                  "total": 2,
                  "data": [
                    { "attributes": { "chapter": "001", "title": "The Spiral Obsession" } },
                    { "attributes": { "chapter": "1.5", "title": "Bonus Chapter" } }
                  ]
                }
            """.trimIndent()
        }
        routes["/anilist"] = { _ ->
            200 to """
                {
                  "data": {
                    "Media": {
                      "id": 30436,
                      "idMal": 436,
                      "format": "MANGA",
                      "countryOfOrigin": "JP",
                      "title": { "romaji": "Uzumaki", "english": "Uzumaki", "native": "うずまき" },
                      "synonyms": ["Spiral into Horror"],
                      "description": "Strange spirals haunt Kurouzu-cho.",
                      "startDate": { "year": 1998 },
                      "endDate": { "year": 1999 },
                      "chapters": 21,
                      "volumes": 3,
                      "status": "FINISHED",
                      "averageScore": 81,
                      "genres": ["Drama", "Horror"],
                      "tags": [{ "name": "Body Horror", "rank": 90, "isMediaSpoiler": false }],
                      "bannerImage": "https://img/banner.jpg",
                      "coverImage": { "extraLarge": "https://img/cover-xl.jpg" },
                      "staff": {
                        "edges": [
                          { "role": "Translator (Spanish)", "node": { "name": { "userPreferred": "Translator Example" } } },
                          { "role": "Story & Art", "node": { "name": { "userPreferred": "Junji Ito" } } }
                        ]
                      }
                    }
                  }
                }
            """.trimIndent()
        }
        routes["/jikan/manga/436/full"] = { _ ->
            200 to """
                {
                  "data": {
                    "mal_id": 436,
                    "title": "Uzumaki",
                    "score": 8.21,
                    "chapters": 21,
                    "volumes": 3,
                    "authors": [{ "name": "Ito, Junji" }],
                    "serializations": [{ "name": "Big Comic Spirits" }],
                    "images": { "jpg": { "large_image_url": "https://img/mal.jpg" } }
                  }
                }
            """.trimIndent()
        }
        routes["/mu/series/1531"] = { _ ->
            200 to """
                {
                  "series_id": 1531,
                  "title": "Uzumaki",
                  "bayesian_rating": 8.6,
                  "latest_chapter": 20,
                  "publishers": [{ "publisher_name": "Shogakukan" }],
                  "genres": [{ "genre": "Seinen" }]
                }
            """.trimIndent()
        }
        routes["/kitsu/manga/1958"] = { _ ->
            200 to """
                {
                  "data": {
                    "id": "1958",
                    "attributes": {
                      "canonicalTitle": "Uzumaki",
                      "averageRating": "82.4",
                      "chapterCount": 20,
                      "volumeCount": 3,
                      "posterImage": { "large": "https://img/kitsu.jpg" }
                    }
                  }
                }
            """.trimIndent()
        }

        val composite = CompositeReadingMetadataClient(
            aniListAdapter = AniListMetadataAdapter(okHttp, json, "$baseUrl/anilist"),
            mangaDexAdapter = MangaDexMetadataAdapter(okHttp, json, "$baseUrl/md", "$baseUrl/uploads"),
            mangaUpdatesAdapter = MangaUpdatesMetadataAdapter(okHttp, json, "$baseUrl/mu"),
            jikanAdapter = JikanReadingMetadataAdapter(okHttp, json, "$baseUrl/jikan"),
            kitsuAdapter = KitsuReadingMetadataAdapter(okHttp, json, "$baseUrl/kitsu"),
            openLibraryAdapter = OpenLibraryMetadataAdapter(okHttp, json, "$baseUrl/ol", "$baseUrl/ol-covers"),
            comicVineAdapter = ComicVineMetadataAdapter(okHttp, json, ComicVineApiKeyProvider { "" }, "$baseUrl/cv"),
            metronAdapter = MetronMetadataAdapter(okHttp, json, MetronCredentialsProvider { MetronCredentials() }, "$baseUrl/metron"),
            wikipediaChaptersAdapter = null
        )

        val resolved = composite.resolveReading(
            type = ReadingMediaType.MANGA,
            ids = MediaExternalIds(md = "uuid-uzumaki")
        ).getOrThrow()!!

        assertThat(resolved.title).isEqualTo("Uzumaki")
        assertThat(resolved.chaptersCount).isEqualTo(21)
        assertThat(resolved.volumesCount).isEqualTo(3)
        assertThat(resolved.recommendedDirection).isEqualTo(ReadingDirection.RTL)
        assertThat(resolved.authors).contains("Junji Ito")
        assertThat(resolved.authors).doesNotContain("Translator Example")
        assertThat(resolved.publishers).contains("Shogakukan")
        assertThat(resolved.ids.anilist).isEqualTo("30436")
        assertThat(resolved.ids.mal).isEqualTo("436")
        assertThat(resolved.ids.mu).isEqualTo("1531")
        assertThat(resolved.ids.kitsu).isEqualTo("1958")
        assertThat(resolved.providerRatings.map { it.provider })
            .containsExactly("anilist", "mangadex", "mal", "mangaupdates", "kitsu")
        assertThat(resolved.chapterTitles).containsEntry("1", "The Spiral Obsession")
        assertThat(resolved.chapterTitles).containsEntry("1.5", "Bonus Chapter")
    }

    @Test
    fun `OpenLibrary ComicVine and Metron adapters resolve Western comics and novels`() = runTest {
        routes["/ol/isbn/9780143127550.json"] = { _ ->
            200 to """{ "works": [{ "key": "/works/OL17365W" }] }"""
        }
        routes["/ol/works/OL17365W.json"] = { _ ->
            200 to """
                {
                  "title": "The Three-Body Problem",
                  "description": { "value": "First contact sci-fi classic." },
                  "first_publish_date": "2008",
                  "covers": [823456],
                  "subjects": ["Science fiction", "First contact"]
                }
            """.trimIndent()
        }
        routes["/cv/volume/4050-2127/?api_key=cv-secret&format=json"] = { _ ->
            200 to """
                {
                  "results": {
                    "id": 2127,
                    "name": "Watchmen",
                    "start_year": "1986",
                    "count_of_issues": 12,
                    "deck": "Who watches the Watchmen?",
                    "publisher": { "name": "DC Comics" },
                    "image": { "super_url": "https://img/watchmen.jpg" }
                  }
                }
            """.trimIndent()
        }
        routes["/cv/issues/?api_key=cv-secret&format=json&filter=volume%3A2127&field_list=issue_number%2Cname&sort=issue_number%3Aasc&limit=100"] = { _ ->
            200 to """
                {
                  "results": [
                    { "issue_number": "1", "name": "At Midnight, All the Agents..." },
                    { "issue_number": "2", "name": "Absent Friends" }
                  ]
                }
            """.trimIndent()
        }
        routes["/metron/series/42/"] = { auth ->
            if (!auth.startsWith("Basic ")) 401 to "{}"
            else 200 to """
                {
                  "id": 42,
                  "name": "Watchmen",
                  "year_began": 1986,
                  "issue_count": 12,
                  "cv_id": 2127,
                  "publisher": { "name": "DC Comics" },
                  "genres": [{ "name": "Superhero" }]
                }
            """.trimIndent()
        }
        routes["/metron/series/42/issue_list/"] = { auth ->
            if (!auth.startsWith("Basic ")) 401 to "{}"
            else 200 to """
                {
                  "results": [
                    { "number": "2", "issue_name": "Should Not Override CV" },
                    { "number": "3", "issue_name": "The Judge of All the Earth" }
                  ]
                }
            """.trimIndent()
        }

        val ol = OpenLibraryMetadataAdapter(okHttp, json, "$baseUrl/ol", "$baseUrl/ol-covers")
        val novel = ol.resolve(MediaExternalIds(isbn = "978-0143127550"))!!
        assertThat(novel.title).isEqualTo("The Three-Body Problem")
        assertThat(novel.ids.ol).isEqualTo("OL17365W")
        assertThat(novel.coverUrl).isEqualTo("$baseUrl/ol-covers/b/id/823456-L.jpg")

        val cv = ComicVineMetadataAdapter(okHttp, json, ComicVineApiKeyProvider { "cv-secret" }, "$baseUrl/cv")
        val metron = MetronMetadataAdapter(okHttp, json, MetronCredentialsProvider { MetronCredentials("u", "p") }, "$baseUrl/metron")

        val comicComposite = CompositeReadingMetadataClient(
            aniListAdapter = AniListMetadataAdapter(okHttp, json, "$baseUrl/anilist"),
            mangaDexAdapter = MangaDexMetadataAdapter(okHttp, json, "$baseUrl/md", "$baseUrl/uploads"),
            mangaUpdatesAdapter = MangaUpdatesMetadataAdapter(okHttp, json, "$baseUrl/mu"),
            jikanAdapter = JikanReadingMetadataAdapter(okHttp, json, "$baseUrl/jikan"),
            kitsuAdapter = KitsuReadingMetadataAdapter(okHttp, json, "$baseUrl/kitsu"),
            openLibraryAdapter = ol,
            comicVineAdapter = cv,
            metronAdapter = metron,
            wikipediaChaptersAdapter = null
        )
        val comic = comicComposite.resolveReading(
            ReadingMediaType.COMIC,
            MediaExternalIds(cv = "2127", metron = "42")
        ).getOrThrow()!!
        assertThat(comic.title).isEqualTo("Watchmen")
        assertThat(comic.chaptersCount).isEqualTo(12)
        assertThat(comic.publishers).containsExactly("DC Comics")
        assertThat(comic.genres).contains("Superhero")
        assertThat(comic.chapterTitles).containsEntry("1", "At Midnight, All the Agents...")
        assertThat(comic.chapterTitles).containsEntry("2", "Absent Friends")
        assertThat(comic.chapterTitles).containsEntry("3", "The Judge of All the Earth")
    }

    @Test
    fun `KitsuReadingMetadataAdapter fetches paginated chapter titles and stops early when null`() = runTest {
        routes["/kitsu/manga/706"] = { _ ->
            200 to """
                {
                  "data": {
                    "id": "706",
                    "attributes": {
                      "canonicalTitle": "Bleach",
                      "chapterCount": 3
                    }
                  }
                }
            """.trimIndent()
        }
        routes["/kitsu/manga/706/chapters?page%5Blimit%5D=20&page%5Boffset%5D=0&sort=number"] = { _ ->
            200 to """
                {
                  "meta": { "count": 3 },
                  "data": [
                    { "attributes": { "number": 1, "canonicalTitle": "Death & Strawberry" } },
                    { "attributes": { "number": 2, "titles": { "en": "Starter" } } },
                    { "attributes": { "number": 3, "titles": { "en_us": "Head-Hittin'" } } }
                  ]
                }
            """.trimIndent()
        }

        var page1Requested = false
        routes["/kitsu/manga/999"] = { _ ->
            200 to """
                {
                  "data": {
                    "id": "999",
                    "attributes": {
                      "canonicalTitle": "Null Chapters Series",
                      "chapterCount": 50
                    }
                  }
                }
            """.trimIndent()
        }
        // Valid JSON for 20 null-title items on page 0
        val nullItemsJson = (1..20).joinToString(",") { n ->
            """{ "attributes": { "number": $n, "canonicalTitle": null, "titles": {} } }"""
        }
        routes["/kitsu/manga/999/chapters?page%5Blimit%5D=20&page%5Boffset%5D=0&sort=number"] = { _ ->
            200 to """{ "meta": { "count": 50 }, "data": [$nullItemsJson] }"""
        }
        routes["/kitsu/manga/999/chapters?page%5Blimit%5D=20&page%5Boffset%5D=20&sort=number"] = { _ ->
            page1Requested = true
            200 to """{ "meta": { "count": 50 }, "data": [] }"""
        }

        val kitsu = KitsuReadingMetadataAdapter(okHttp, json, "$baseUrl/kitsu")
        val bleach = kitsu.resolve(MediaExternalIds(kitsu = "706"))!!
        assertThat(bleach.chapterTitles).containsExactly(
            "1", "Death & Strawberry",
            "2", "Starter",
            "3", "Head-Hittin'"
        ).inOrder()

        val empty = kitsu.resolve(MediaExternalIds(kitsu = "999"))!!
        assertThat(empty.chapterTitles).isEmpty()
        assertThat(page1Requested).isFalse()
    }

    @Test
    fun `CompositeReadingMetadataClient falls back to Wikipedia when licensed chapters are missing`() = runTest {
        routes["/md/manga/dm-1"] = { _ ->
            200 to """
                {
                  "data": {
                    "id": "dm-1",
                    "attributes": {
                      "title": { "en": "Demon Slayer: Kimetsu no Yaiba" },
                      "lastChapter": "5"
                    }
                  }
                }
            """.trimIndent()
        }
        routes["/md/manga/dm-1/feed"] = { _ ->
            200 to """
                {
                  "data": [
                    { "attributes": { "chapter": "2", "title": "The Stranger", "translatedLanguage": "en", "pages": 21 } }
                  ]
                }
            """.trimIndent()
        }
        routes["/wiki?action=query&list=search&srsearch=List%20of%20Demon%20Slayer%3A%20Kimetsu%20no%20Yaiba%20chapters&srlimit=6&format=json"] = { _ ->
            200 to """
                {
                  "query": {
                    "search": [
                      { "title": "List of Demon Slayer: Kimetsu no Yaiba chapters" }
                    ]
                  }
                }
            """.trimIndent()
        }
        val wikiHtml = """
            <div class="mw-parser-output">
              <ol>
                <li>"Cruelty &amp; Snow" (残酷)<sup>[1]</sup></li>
                <li>"Wikipedia Stranger Should Not Overwrite"</li>
                <li>"To Return By Dawn Without Fail"</li>
              </ol>
              <ul>
                <li>4. "Tanjiro&#39;s Journal, Part 1"</li>
                <li>5. "Tomioka Giyuu&#39;s Crow"</li>
              </ul>
              <div class="reflist">
                <ol class="references">
                  <li>"Citation Reference Title Should Be Ignored"</li>
                </ol>
              </div>
            </div>
        """.trimIndent()
        val escapedHtml = wikiHtml.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "")
        routes["/wiki?action=parse&page=List%20of%20Demon%20Slayer%3A%20Kimetsu%20no%20Yaiba%20chapters&prop=text&redirects=1&format=json"] = { _ ->
            200 to """{ "parse": { "text": { "*": "$escapedHtml" } } }"""
        }

        val composite = CompositeReadingMetadataClient(
            aniListAdapter = AniListMetadataAdapter(okHttp, json, "$baseUrl/anilist"),
            mangaDexAdapter = MangaDexMetadataAdapter(okHttp, json, "$baseUrl/md", "$baseUrl/uploads"),
            mangaUpdatesAdapter = MangaUpdatesMetadataAdapter(okHttp, json, "$baseUrl/mu"),
            jikanAdapter = JikanReadingMetadataAdapter(okHttp, json, "$baseUrl/jikan"),
            kitsuAdapter = KitsuReadingMetadataAdapter(okHttp, json, "$baseUrl/kitsu"),
            openLibraryAdapter = OpenLibraryMetadataAdapter(okHttp, json, "$baseUrl/ol", "$baseUrl/ol-covers"),
            comicVineAdapter = ComicVineMetadataAdapter(okHttp, json, ComicVineApiKeyProvider { "" }, "$baseUrl/cv"),
            metronAdapter = MetronMetadataAdapter(okHttp, json, MetronCredentialsProvider { MetronCredentials() }, "$baseUrl/metron"),
            wikipediaChaptersAdapter = WikipediaReadingChaptersAdapter(okHttp, json, "$baseUrl/wiki")
        )

        val resolved = composite.resolveReading(
            ReadingMediaType.MANGA,
            MediaExternalIds(md = "dm-1"),
            titleHint = "Demon Slayer: Kimetsu no Yaiba"
        ).getOrThrow()!!

        assertThat(resolved.chapterTitles).containsEntry("1", "Cruelty & Snow")
        assertThat(resolved.chapterTitles).containsEntry("2", "The Stranger")
        assertThat(resolved.chapterTitles).containsEntry("3", "To Return By Dawn Without Fail")
        assertThat(resolved.chapterTitles).containsEntry("4", "Tanjiro's Journal, Part 1")
        assertThat(resolved.chapterTitles).containsEntry("5", "Tomioka Giyuu's Crow")
    }
}
