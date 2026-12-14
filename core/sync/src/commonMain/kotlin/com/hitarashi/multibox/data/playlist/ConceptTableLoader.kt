package com.hitarashi.multibox.data.playlist

import com.hitarashi.multibox.data.playlist.nlp.ConceptTable

/**
 * Provides the parsed [ConceptTable] used by Smart Mix intent expansion.
 */
fun interface ConceptTableLoader {
    fun load(): ConceptTable
}
