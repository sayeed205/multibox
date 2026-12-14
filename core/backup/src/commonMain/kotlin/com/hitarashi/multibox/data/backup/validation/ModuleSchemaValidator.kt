package com.hitarashi.multibox.data.backup.validation

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.backup.model.BackupValidationResult
import com.hitarashi.multibox.data.backup.model.Severity
import com.hitarashi.multibox.data.backup.model.ValidationError
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

class ModuleSchemaValidator(
    private val contentSanitizer: ContentSanitizer
) {
    private val json = Json { ignoreUnknownKeys = true }

    private data class NumericFieldResult(
        val present: Boolean,
        val value: Long?
    )

    companion object {
        const val MAX_STRING_LENGTH = 50_000
        const val MAX_ENTRIES_PER_MODULE = 100_000
        private val VALID_PREF_TYPES = setOf("string", "int", "long", "boolean", "float", "double", "string_set")
    }

    fun validate(section: BackupSection, payload: String): BackupValidationResult {
        val errors = mutableListOf<ValidationError>()

        val jsonElement = try {
            json.parseToJsonElement(payload)
        } catch (e: Exception) {
            errors.add(ValidationError("INVALID_JSON", "Module '${section.key}' contains invalid JSON.", module = section.key))
            return BackupValidationResult.Invalid(errors)
        }

        if (section == BackupSection.PLAYLISTS) {
            validatePlaylistsModule(jsonElement, errors)
            return if (errors.isNotEmpty()) {
                BackupValidationResult.Invalid(errors)
            } else {
                BackupValidationResult.Valid
            }
        }

        if (section != BackupSection.QUICK_FILL && section != BackupSection.EQUALIZER) {
            if (jsonElement !is JsonArray) {
                errors.add(ValidationError("NOT_ARRAY", "Module '${section.key}' should be a JSON array.", module = section.key))
                return BackupValidationResult.Invalid(errors)
            }
            if (jsonElement.size > MAX_ENTRIES_PER_MODULE) {
                errors.add(ValidationError("TOO_MANY_ENTRIES", "Module '${section.key}' has ${jsonElement.size} entries (max $MAX_ENTRIES_PER_MODULE).", module = section.key))
                return BackupValidationResult.Invalid(errors)
            }
        }

        when (section) {
            BackupSection.PLAYLISTS -> Unit
            BackupSection.FAVORITES -> validateFavorites(jsonElement as JsonArray, errors)
            BackupSection.LYRICS -> validateLyrics(jsonElement as JsonArray, errors)
            BackupSection.SEARCH_HISTORY -> validateSearchHistory(jsonElement as JsonArray, errors)
            BackupSection.ENGAGEMENT_STATS -> validateEngagementStats(jsonElement as JsonArray, errors)
            BackupSection.PLAYBACK_HISTORY -> validatePlaybackHistory(jsonElement as JsonArray, errors)
            BackupSection.ARTIST_IMAGES -> validateArtistImages(jsonElement as JsonArray, errors)
            BackupSection.TRANSITIONS -> validateTransitions(jsonElement as JsonArray, errors)
            BackupSection.GLOBAL_SETTINGS,
            BackupSection.QUICK_FILL,
            BackupSection.EQUALIZER -> {
                validatePreferenceEntries(jsonElement, section.key, errors)
            }
            BackupSection.AUDIO_BOOKMARKS -> validateAudioBookmarks(jsonElement as JsonArray, errors)
        }

        return if (errors.isNotEmpty()) {
            BackupValidationResult.Invalid(errors)
        } else {
            BackupValidationResult.Valid
        }
    }

    private fun validatePlaylistsModule(
        jsonElement: JsonElement,
        errors: MutableList<ValidationError>
    ) {
        if (jsonElement is JsonArray) {
            validatePreferenceEntries(jsonElement, BackupSection.PLAYLISTS.key, errors)
            return
        }

        if (jsonElement !is JsonObject) {
            errors.add(
                ValidationError(
                    "INVALID_PLAYLISTS_PAYLOAD",
                    "Module '${BackupSection.PLAYLISTS.key}' should be a JSON object or legacy array.",
                    module = BackupSection.PLAYLISTS.key
                )
            )
            return
        }

        val playlistsArray = jsonElement["playlists"] as? JsonArray
        if (playlistsArray != null && playlistsArray.size > MAX_ENTRIES_PER_MODULE) {
            errors.add(
                ValidationError(
                    "TOO_MANY_ENTRIES",
                    "Module '${BackupSection.PLAYLISTS.key}' has ${playlistsArray.size} playlists (max $MAX_ENTRIES_PER_MODULE).",
                    module = BackupSection.PLAYLISTS.key
                )
            )
            return
        }

        playlistsArray?.forEachIndexed { index, element ->
            if (element !is JsonObject) {
                errors.add(
                    ValidationError(
                        "INVALID_PLAYLIST_ENTRY",
                        "Playlists[$index] is not a JSON object.",
                        module = BackupSection.PLAYLISTS.key,
                        severity = Severity.WARNING
                    )
                )
                return@forEachIndexed
            }
            val id = readStringField(element, "id")
            val name = readStringField(element, "name")
            if (id.isNullOrBlank()) {
                errors.add(
                    ValidationError(
                        "MISSING_PLAYLIST_ID",
                        "Playlists[$index] is missing id.",
                        module = BackupSection.PLAYLISTS.key,
                        severity = Severity.WARNING
                    )
                )
            }
            if (name.isNullOrBlank()) {
                errors.add(
                    ValidationError(
                        "MISSING_PLAYLIST_NAME",
                        "Playlists[$index] is missing name.",
                        module = BackupSection.PLAYLISTS.key,
                        severity = Severity.WARNING
                    )
                )
            }
        }

        val sortOption = readStringField(jsonElement, "playlistsSortOption")
        if (sortOption != null && sortOption.length > 200) {
            errors.add(
                ValidationError(
                    "INVALID_SORT_OPTION",
                    "playlistsSortOption looks invalid (too long).",
                    module = BackupSection.PLAYLISTS.key,
                    severity = Severity.WARNING
                )
            )
        }
    }

    private fun validateFavorites(array: JsonArray, errors: MutableList<ValidationError>) {
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val songId = readNumericField(element, "songId", "song_id")
            if (!songId.present || songId.value == null || songId.value <= 0L) {
                errors.add(
                    ValidationError(
                        "INVALID_SONG_ID",
                        "Favorites[$i]: invalid songId",
                        module = "favorites",
                        severity = Severity.WARNING
                    )
                )
            }
        }
    }

    private fun validateLyrics(array: JsonArray, errors: MutableList<ValidationError>) {
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val content = readStringField(element, "content") ?: ""
            if (content.length > MAX_STRING_LENGTH) {
                errors.add(ValidationError("LYRICS_TOO_LONG", "Lyrics[$i]: content exceeds max length", module = "lyrics", severity = Severity.WARNING))
            }
        }
    }

    private fun validateSearchHistory(array: JsonArray, errors: MutableList<ValidationError>) {
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val query = readStringField(element, "query") ?: ""
            if (query.length > 500) {
                errors.add(ValidationError("QUERY_TOO_LONG", "SearchHistory[$i]: query exceeds 500 chars", module = "search_history", severity = Severity.WARNING))
            }
        }
    }

    private fun validateEngagementStats(array: JsonArray, errors: MutableList<ValidationError>) {
        val seenSongIds = mutableSetOf<String>()
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) {
                errors.add(
                    ValidationError(
                        "INVALID_ENGAGEMENT_ENTRY",
                        "EngagementStats[$i]: entry is not a JSON object",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
                return@forEachIndexed
            }
            val songId = readStringField(element, "songId", "song_id")?.trim()
            if (songId.isNullOrEmpty()) {
                errors.add(
                    ValidationError(
                        "MISSING_SONG_ID",
                        "EngagementStats[$i]: missing songId",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            } else if (!seenSongIds.add(songId)) {
                errors.add(
                    ValidationError(
                        "DUPLICATE_SONG_ID",
                        "EngagementStats[$i]: duplicate songId '$songId'",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            }

            val playCount = readNumericField(element, "play_count", "playCount", "score", "plays")
            if (playCount.present && playCount.value == null) {
                errors.add(
                    ValidationError(
                        "INVALID_PLAY_COUNT",
                        "EngagementStats[$i]: play count is not numeric",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            } else if ((playCount.value ?: 0L) < 0L) {
                errors.add(
                    ValidationError(
                        "NEGATIVE_PLAY_COUNT",
                        "EngagementStats[$i]: negative play count",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            }

            val totalDuration = readNumericField(
                element,
                "total_play_duration_ms",
                "totalPlayDurationMs",
                "totalDuration",
                "total_duration",
                "durationMs",
                "duration_ms"
            )
            if (totalDuration.present && totalDuration.value == null) {
                errors.add(
                    ValidationError(
                        "INVALID_TOTAL_DURATION",
                        "EngagementStats[$i]: total duration is not numeric",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            } else if ((totalDuration.value ?: 0L) < 0L) {
                errors.add(
                    ValidationError(
                        "NEGATIVE_TOTAL_DURATION",
                        "EngagementStats[$i]: negative total duration",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            }

            val lastPlayed = readNumericField(
                element,
                "last_played_timestamp",
                "lastPlayedTimestamp",
                "lastPlayedAt",
                "last_played_at",
                "timestamp"
            )
            if (lastPlayed.present && lastPlayed.value == null) {
                errors.add(
                    ValidationError(
                        "INVALID_LAST_PLAYED_TIMESTAMP",
                        "EngagementStats[$i]: last played timestamp is not numeric",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            } else if ((lastPlayed.value ?: 0L) < 0L) {
                errors.add(
                    ValidationError(
                        "NEGATIVE_LAST_PLAYED_TIMESTAMP",
                        "EngagementStats[$i]: negative last played timestamp",
                        module = "engagement_stats",
                        severity = Severity.WARNING
                    )
                )
            }
        }
    }

    private fun validatePlaybackHistory(array: JsonArray, errors: MutableList<ValidationError>) {
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val durationMs = (element["durationMs"] as? JsonPrimitive)?.longOrNull ?: 0L
            if (durationMs < 0) {
                errors.add(ValidationError("NEGATIVE_DURATION", "PlaybackHistory[$i]: negative duration", module = "playback_history", severity = Severity.WARNING))
            }
        }
    }

    private fun validateArtistImages(array: JsonArray, errors: MutableList<ValidationError>) {
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val imageUrl = readStringField(element, "imageUrl") ?: ""
            if (imageUrl.isNotEmpty() && !imageUrl.startsWith("https://")) {
                errors.add(ValidationError("INSECURE_URL", "ArtistImages[$i]: URL is not HTTPS", module = "artist_images", severity = Severity.WARNING))
            }
            if (imageUrl.length > 2000) {
                errors.add(ValidationError("URL_TOO_LONG", "ArtistImages[$i]: URL exceeds 2000 chars", module = "artist_images", severity = Severity.WARNING))
            }
        }
    }

    private fun validateTransitions(array: JsonArray, errors: MutableList<ValidationError>) {
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val settings = element["settings"] as? JsonObject
            if (settings != null) {
                val durationMs = (settings["durationMs"] as? JsonPrimitive)?.intOrNull ?: 0
                if (durationMs < 0 || durationMs > 30_000) {
                    errors.add(ValidationError("INVALID_TRANSITION_DURATION", "Transitions[$i]: duration out of range", module = "transitions", severity = Severity.WARNING))
                }
            }
        }
    }

    private fun validateAudioBookmarks(array: JsonArray, errors: MutableList<ValidationError>) {
        array.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val songId = readStringField(element, "songId", "song_id")
            if (songId.isNullOrBlank()) {
                errors.add(ValidationError("MISSING_SONG_ID", "AudioBookmarks[$i]: missing songId", module = "audio_bookmarks", severity = Severity.WARNING))
            }
            val timestamp = readNumericField(element, "timestampMs", "timestamp_ms")
            if (timestamp.present && (timestamp.value == null || timestamp.value < 0)) {
                errors.add(ValidationError("INVALID_TIMESTAMP", "AudioBookmarks[$i]: invalid timestampMs", module = "audio_bookmarks", severity = Severity.WARNING))
            }
        }
    }

    private fun validatePreferenceEntries(jsonElement: JsonElement, moduleKey: String, errors: MutableList<ValidationError>) {
        if (jsonElement !is JsonArray) return
        jsonElement.forEachIndexed { i, element ->
            if (element !is JsonObject) return@forEachIndexed
            val key = readStringField(element, "key")
            val type = readStringField(element, "type")
            if (key.isNullOrBlank()) {
                errors.add(ValidationError("MISSING_PREF_KEY", "Preference[$i]: missing key", module = moduleKey, severity = Severity.WARNING))
            }
            if (type == null || type !in VALID_PREF_TYPES) {
                errors.add(ValidationError("INVALID_PREF_TYPE", "Preference[$i]: invalid type '$type'", module = moduleKey, severity = Severity.WARNING))
            }
        }
    }

    private fun readStringField(obj: JsonObject, vararg keys: String): String? {
        return keys.asSequence()
            .mapNotNull { key ->
                (obj[key] as? JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.contentOrNull
            }
            .firstOrNull()
    }

    private fun readNumericField(obj: JsonObject, vararg keys: String): NumericFieldResult {
        keys.forEach { key ->
            val primitive = obj[key] as? JsonPrimitive ?: return@forEach
            val parsed = primitive.longOrNull
                ?: primitive.contentOrNull?.toLongOrNull()
            return NumericFieldResult(present = true, value = parsed)
        }
        return NumericFieldResult(present = false, value = null)
    }
}
