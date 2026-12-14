package com.hitarashi.multibox.data.database

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.applemusic.AppleMusicAudioVariant
import com.hitarashi.multibox.core.model.applemusic.AppleMusicTrackMetadata
import org.junit.jupiter.api.Test

class AppleCatalogEntityTest {

    @Test
    fun `AppleMusicTrackMetadata and AppleTrackEntity round trip all fields and JSON lists`() {
        val meta = AppleMusicTrackMetadata(
            trackId = "1738291045",
            title = "Starboy",
            artistName = "The Weeknd",
            albumName = "Starboy",
            composerName = "Abel Tesfaye",
            genres = listOf("R&B/Soul", "Pop"),
            releaseDate = "2016-11-25",
            trackNumber = 1,
            discNumber = 1,
            durationMs = 230_453L,
            isrc = "USUG11600976",
            artworkUrlTemplate = "https://is1-ssl.mzstatic.com/art/{w}x{h}bb.jpg",
            artworkBgColor = "0e1215",
            artworkTextColor = "ffffff",
            audioTraits = listOf("lossless", "atmos"),
            contentRating = "explicit",
            hasLyrics = true,
            isAppleDigitalMaster = true,
            albumCatalogId = "1440871397",
            artistCatalogIds = listOf("479756766", "123"),
            storefront = "in",
            fetchedAt = 1_700_000_000_000L
        )

        val entity = meta.toEntity()
        val roundTripped = entity.toDomainModel()

        assertThat(roundTripped).isEqualTo(meta)
    }

    @Test
    fun `AppleTrackEntity tolerates malformed JSON arrays and drops blank entries`() {
        val entity = AppleTrackEntity(
            trackId = "99",
            title = "Track",
            artistName = "Artist",
            albumName = "Album",
            genresJson = "not-valid-json",
            audioTraitsJson = """["lossless", "", "  ", "hi-res-lossless"]""",
            artistCatalogIdsJson = "[]"
        )

        val domain = entity.toDomainModel()

        assertThat(domain.genres).isEmpty()
        assertThat(domain.audioTraits).containsExactly("lossless", "hi-res-lossless").inOrder()
        assertThat(domain.artistCatalogIds).isEmpty()
    }

    @Test
    fun `TelegramTrackVariantEntity round trips and AppleTrackWithVariantsRelation orders variants by preference`() {
        val variantAac = AppleMusicAudioVariant(
            appleTrackId = "1738291045",
            codec = "aac",
            telegramChatId = -1001L,
            telegramMessageId = 10L,
            fileId = 100,
            uniqueFileId = "u_aac",
            fileName = "song.aac.m4a",
            mimeType = "audio/mp4",
            fileSizeBytes = 5_000_000L,
            durationSec = 230,
            localPath = "/storage/emulated/0/Download/Multibox/Music/song.m4a",
            addedAt = 500L
        )
        val variantAlac = variantAac.copy(codec = "alac", telegramMessageId = 11L, fileId = 101, uniqueFileId = "u_alac", localPath = null)
        val variantEc3 = variantAac.copy(codec = "ec-3", telegramMessageId = 12L, fileId = 102, uniqueFileId = "u_ec3", localPath = null)

        assertThat(variantAac.toEntity().toDomainModel()).isEqualTo(variantAac)

        val relation = AppleTrackWithVariantsRelation(
            track = AppleTrackEntity(
                trackId = "1738291045",
                title = "Starboy",
                artistName = "The Weeknd",
                albumName = "Starboy"
            ),
            variants = listOf(variantAac.toEntity(), variantAlac.toEntity(), variantEc3.toEntity())
        )

        val withDolby = relation.toDomainModel(dolbySupported = true)
        assertThat(withDolby.variants.map { it.codec }).containsExactly("ec-3", "alac", "aac").inOrder()
        assertThat(withDolby.preferredVariant?.codec).isEqualTo("ec-3")

        val withoutDolby = relation.toDomainModel(dolbySupported = false)
        assertThat(withoutDolby.preferredVariant?.codec).isEqualTo("alac")
    }
}
