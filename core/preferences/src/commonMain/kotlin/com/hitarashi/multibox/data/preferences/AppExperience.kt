package com.hitarashi.multibox.data.preferences

import com.hitarashi.multibox.core.model.media.VideoMediaType

/**
 * Top-level app experiences selectable from the hamburger drawer switcher.
 * Each experience gives its medium a dedicated navigation structure and settings context.
 */
enum class AppExperience(
    val id: String,
    val mediaFilter: VideoMediaType? = null
) {
    MUSIC(id = "music"),
    MOVIES(id = "movies", mediaFilter = VideoMediaType.MOVIE),
    SHOWS(id = "shows", mediaFilter = VideoMediaType.SHOW),
    ANIME(id = "anime", mediaFilter = VideoMediaType.ANIME),
    READINGS(id = "readings");

    val isVideoExperience: Boolean
        get() = this == MOVIES || this == SHOWS || this == ANIME

    companion object {
        fun fromId(id: String?): AppExperience = entries.find { it.id == id } ?: MUSIC
    }
}
