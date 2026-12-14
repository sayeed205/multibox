package com.hitarashi.multibox.data.playlist

import com.hitarashi.multibox.data.playlist.nlp.ArtistGenreTable

/**
 * Resolves artist genres from the bundled dataset for the artists present in a user's library.
 */
fun interface ArtistGenreLoader {
    fun load(artistKeys: Set<String>): ArtistGenreTable
}
