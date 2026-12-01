package com.hitarashi.multibox.core.model.media

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MediaPeopleModelsTest {

    @Test
    fun `canonicalKey prioritizes stable external IDs and normalizes fallback names`() {
        assertThat(
            MediaPersonIds(
                trakt = "297737",
                traktSlug = "bryan-cranston",
                tmdb = "17419",
                imdb = "NM0186505"
            ).canonicalKey("Bryan Cranston")
        ).isEqualTo("trakt:297737")

        assertThat(
            MediaPersonIds(anilist = "95001").canonicalKey("Hiroshi Kamiya")
        ).isEqualTo("anilist:95001")

        assertThat(
            MediaPersonIds().canonicalKey("Vince Gilligan")
        ).isEqualTo("name:vince_gilligan")
    }

    @Test
    fun `bundle and person profile round-trip JSON and match library credits`() {
        val bundle = MediaCreditsBundle(
            cast = listOf(
                MediaCreditPerson(
                    personKey = "trakt:297737",
                    ids = MediaPersonIds(trakt = "297737", tmdb = "17419", imdb = "nm0186505"),
                    name = "Bryan Cranston",
                    roleOrJob = "Walter White",
                    secondaryRoles = listOf("Heisenberg"),
                    headshotUrl = "https://media.trakt.tv/people/297737/medium/headshot.webp",
                    billingOrder = 0
                )
            ),
            crew = listOf(
                MediaCreditPerson(
                    personKey = "trakt:10487",
                    ids = MediaPersonIds(trakt = "10487"),
                    name = "Vince Gilligan",
                    roleOrJob = "Creator",
                    secondaryRoles = listOf("Director", "Writer"),
                    department = "created by",
                    billingOrder = 0
                )
            ),
            source = "trakt"
        )

        val decodedBundle = MediaCreditsBundle.decode(MediaCreditsBundle.encode(bundle))
        assertThat(decodedBundle).isEqualTo(bundle)
        assertThat(decodedBundle!!.crew.single().displaySubtitle()).isEqualTo("Creator · Director · Writer")

        val profile = PersonProfile(
            personKey = "trakt:297737",
            ids = MediaPersonIds(trakt = "297737", tmdb = "17419"),
            name = "Bryan Cranston",
            knownForDepartment = "Acting",
            credits = listOf(
                PersonCreditEntry(
                    title = "Breaking Bad",
                    mediaType = VideoMediaType.SHOW,
                    ids = MediaExternalIds(tmdb = "1396", imdb = "tt0903747"),
                    roleOrJob = "Walter White",
                    isCrew = false,
                    episodeCount = 62,
                    seriesRegular = true
                ),
                PersonCreditEntry(
                    title = "Drive",
                    mediaType = VideoMediaType.MOVIE,
                    ids = MediaExternalIds(tmdb = "64690"),
                    roleOrJob = "Shannon",
                    isCrew = false
                )
            )
        ).withMatchedLibrary { type, ids ->
            if (type == VideoMediaType.SHOW && ids.tmdb == "1396") {
                "tmdb:tv:1396" to "show"
            } else {
                null
            }
        }

        val decodedProfile = PersonProfile.decode(PersonProfile.encode(profile))!!
        assertThat(decodedProfile.credits[0].isInLibrary).isTrue()
        assertThat(decodedProfile.credits[0].matchedLibraryTitleKey).isEqualTo("tmdb:tv:1396")
        assertThat(decodedProfile.credits[1].isInLibrary).isFalse()
    }
}
