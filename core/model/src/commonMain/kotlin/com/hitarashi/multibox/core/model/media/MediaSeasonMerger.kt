package com.hitarashi.multibox.core.model.media

object MediaSeasonMerger {

    fun merge(
        layers: List<List<MediaSeasonMetadata>>,
        preferIncomingEpisodes: Boolean = false
    ): List<MediaSeasonMetadata> {
        val map = LinkedHashMap<Int, MediaSeasonMetadata>()
        for (layer in layers) {
            for (season in layer) {
                val prev = map[season.seasonNumber]
                map[season.seasonNumber] = if (prev == null) {
                    season
                } else {
                    val episodeCount = if (preferIncomingEpisodes) {
                        season.episodeCount ?: prev.episodeCount
                    } else {
                        prev.episodeCount ?: season.episodeCount
                    }
                    val episodes = if (preferIncomingEpisodes) {
                        if (season.episodes.isNotEmpty()) season.episodes else prev.episodes
                    } else {
                        if (prev.episodes.isNotEmpty()) prev.episodes else season.episodes
                    }
                    prev.copy(
                        name = prev.name ?: season.name,
                        overview = prev.overview ?: season.overview,
                        posterUrl = prev.posterUrl ?: season.posterUrl,
                        bannerUrl = prev.bannerUrl ?: season.bannerUrl,
                        airDate = prev.airDate ?: season.airDate,
                        rating = prev.rating ?: season.rating,
                        episodeCount = episodeCount,
                        episodes = episodes,
                        providerRatings = (prev.providerRatings + season.providerRatings)
                            .distinctBy { it.provider },
                        artworkOptions = (prev.artworkOptions + season.artworkOptions)
                            .distinctBy { "${it.kind.wireValue}|${it.url}" }
                    )
                }
            }
        }
        return map.values.sortedBy { it.seasonNumber }
    }
}
