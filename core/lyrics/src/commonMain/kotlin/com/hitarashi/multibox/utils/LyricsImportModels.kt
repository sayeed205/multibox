package com.hitarashi.multibox.utils

import com.hitarashi.multibox.data.model.Lyrics

data class ValidatedLyricsImport(
    val sanitizedContent: String,
    val parsedLyrics: Lyrics
)

enum class LyricsImportFailureReason {
    UNSUPPORTED_EXTENSION,
    UNSUPPORTED_MIME_TYPE,
    FILE_TOO_LARGE,
    EMPTY_CONTENT,
    INVALID_ENCODING,
    INVALID_LYRICS_CONTENT
}

sealed interface LyricsImportValidationResult {
    data class Valid(val value: ValidatedLyricsImport) : LyricsImportValidationResult
    data class Invalid(val reason: LyricsImportFailureReason) : LyricsImportValidationResult
}
