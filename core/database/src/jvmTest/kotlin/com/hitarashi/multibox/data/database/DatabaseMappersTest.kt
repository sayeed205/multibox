package com.hitarashi.multibox.data.database

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.data.model.ArtistRef
import org.junit.jupiter.api.Test

class DatabaseMappersTest {

    @Test
    fun `AlbumEntity normalizes volatile artwork URIs to stable local song URI and round trips`() {
        val entity = AlbumEntity(
            id = 42L,
            title = "  Test Album ",
            artistName = "Test Artist",
            artistId = 7L,
            albumArtUriString = "content://com.hitarashi.multibox.artwork/song/99?t=123",
            songCount = 5,
            dateAdded = 1000L,
            year = 2024,
            albumArtist = "  "
        )

        val album = entity.toAlbum()

        assertThat(album.title).isEqualTo("Test Album")
        assertThat(album.albumArtUriString).isEqualTo("multibox_local_art://song/99")
        assertThat(album.albumArtist).isNull()
        assertThat(listOf(entity).toAlbums()).hasSize(1)

        val blankArt = entity.copy(albumArtUriString = "   ").toAlbum()
        assertThat(blankArt.albumArtUriString).isNull()

        val customArt = entity.copy(albumArtUriString = "file:///cover.jpg").toAlbum()
        assertThat(customArt.albumArtUriString).isEqualTo("file:///cover.jpg")
        assertThat(customArt.toEntity(artistIdForAlbum = 7L).artistId).isEqualTo(7L)
    }

    @Test
    fun `ArtistEntity maps list and round trips through domain model`() {
        val entity = ArtistEntity(
            id = 7L,
            name = "  Daft Punk ",
            trackCount = 12,
            imageUrl = "https://img/daft.jpg",
            customImageUri = "file:///custom.jpg"
        )

        val artist = entity.toArtist()
        assertThat(artist.name).isEqualTo("Daft Punk")
        assertThat(artist.songCount).isEqualTo(12)
        assertThat(listOf(entity).toArtists()).containsExactly(artist)
        assertThat(artist.toEntity()).isEqualTo(entity.copy(name = "Daft Punk"))
    }

    @Test
    fun `SongEntity maps genres, artists JSON, junction table refs, and domain round trips`() {
        val serializedArtists = serializeArtistRefs(
            listOf(
                ArtistRef(id = 1L, name = "Feat", isPrimary = false),
                ArtistRef(id = 2L, name = "Lead", isPrimary = true)
            )
        )
        val entity = SongEntity(
            id = 55L,
            title = " Track One ",
            artistName = "Lead",
            artistId = 2L,
            albumArtist = "Album Lead",
            albumName = "Album",
            albumId = 42L,
            contentUriString = "content://media/external/audio/media/55",
            albumArtUriString = "multibox_local_art://song/55",
            duration = 200_000L,
            genre = "Rock\u0000Indie",
            filePath = "/storage/emulated/0/Download/Multibox/Music/track.flac",
            parentDirectoryPath = "/storage/emulated/0/Download/Multibox/Music",
            dateAdded = 1000L,
            mediaStoreDateModified = 2L,
            artistsJson = serializedArtists
        )

        val song = entity.toSong()
        assertThat(song.title).isEqualTo("Track One")
        assertThat(song.genre).isEqualTo("Rock; Indie")
        assertThat(song.dateModified).isEqualTo(2000L)
        assertThat(song.artists).hasSize(2)
        assertThat(listOf(entity).toSongs()).hasSize(1)

        val withRefs = entity.toSongWithArtistRefs(
            artists = listOf(ArtistEntity(1L, "Feat", 1), ArtistEntity(2L, "Lead", 1)),
            crossRefs = listOf(SongArtistCrossRef(55L, 2L, isPrimary = true))
        )
        assertThat(withRefs.artists.first().name).isEqualTo("Lead")

        val badJson = entity.copy(artistsJson = "{bad", mediaStoreDateModified = 0L).toSong()
        assertThat(badJson.artists).isEmpty()
        assertThat(badJson.dateModified).isEqualTo(1000L)

        assertThat(song.toEntity("/p/f.flac", "/p").filePath).isEqualTo("/p/f.flac")
        assertThat(song.toEntityWithoutPaths().filePath).isEmpty()
        assertThat(SourceType.fromContentUri("tg://chat/-1001/msg/5?file=9")).isEqualTo(SourceType.TELEGRAM)
        assertThat(SourceType.fromContentUri("content://media/external/audio/media/55")).isEqualTo(SourceType.LOCAL)
    }

    @Test
    fun `PlaylistEntity round trips through domain model`() {
        val entity = PlaylistEntity(
            id = "pl-1",
            name = "Late Night",
            createdAt = 10L,
            lastModified = 20L,
            source = "LOCAL"
        )

        val domain = entity.toPlaylist(songIds = listOf("1", "2"))

        assertThat(domain.songIds).containsExactly("1", "2").inOrder()
        assertThat(domain.toEntity()).isEqualTo(entity)
    }

    @Test
    fun `SearchHistoryEntity round trips through SearchHistoryItem`() {
        val entity = SearchHistoryEntity(id = 3L, query = "synthwave", timestamp = 999L)
        val item = entity.toSearchHistoryItem()

        assertThat(item.query).isEqualTo("synthwave")
        assertThat(item.toEntity()).isEqualTo(entity)
    }
}
