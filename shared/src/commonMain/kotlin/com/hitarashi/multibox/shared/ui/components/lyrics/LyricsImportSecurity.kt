package com.hitarashi.multibox.shared.ui.components.lyrics

import com.hitarashi.multibox.shared.ui.components.PickedFilePayload
import com.hitarashi.multibox.utils.LyricsImportFailureReason
import com.hitarashi.multibox.utils.LyricsImportValidationResult
import com.hitarashi.multibox.utils.LyricsUtils
import com.hitarashi.multibox.utils.ValidatedLyricsImport

object LyricsImportSecurity {
    const val MAX_LYRICS_FILE_BYTES = 256 * 1024
    const val MAX_TTML_FILE_BYTES = 1024 * 1024
    const val MAX_LYRICS_TEXT_CHARS = 50_000

    private enum class LyricsDocumentFormat(
        val extension: String,
        val allowedMimeTypes: Set<String>
    ) {
        LRC(
            extension = "lrc",
            allowedMimeTypes = setOf(
                "text/plain",
                "text/x-lrc",
                "application/octet-stream",
                "application/x-subrip",
                "application/lrc",
                "application/x-lrc"
            )
        ),
        TTML(
            extension = "ttml",
            allowedMimeTypes = setOf(
                "application/ttml+xml",
                "application/xml",
                "text/xml",
                "text/plain",
                "application/octet-stream"
            )
        )
    }

    fun pickerMimeTypes(): List<String> =
        LyricsDocumentFormat.entries
            .flatMap { it.allowedMimeTypes }
            .distinct()

    fun validatePickedPayload(picked: PickedFilePayload): LyricsImportValidationResult {
        val format = resolveDocumentFormat(picked.fileName)
            ?: return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.UNSUPPORTED_EXTENSION)

        if (!hasSupportedMimeType(format, picked.mimeType)) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.UNSUPPORTED_MIME_TYPE)
        }
        val maxBytes = maxFileBytesFor(format)
        if (picked.exceedsLimit || (picked.reportedSizeBytes != null && picked.reportedSizeBytes > maxBytes)) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.FILE_TOO_LARGE)
        }
        val payload = picked.bytes
            ?: return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.EMPTY_CONTENT)
        if (payload.isEmpty()) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.EMPTY_CONTENT)
        }
        if (payload.size > maxBytes) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.FILE_TOO_LARGE)
        }
        val decoded = decodeUtfText(payload)
            ?: return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.INVALID_ENCODING)
        if (format == LyricsDocumentFormat.TTML && decoded.contains("<!DOCTYPE", ignoreCase = true)) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.INVALID_LYRICS_CONTENT)
        }
        val sanitized = sanitizeImportedLyrics(decoded)
        val validation = validateImportedLrcContent(sanitized)
        return validation
    }

    fun validateImportedLrcContent(rawText: String): LyricsImportValidationResult {
        val sanitized = sanitizeImportedLyrics(rawText)
        if (sanitized.isBlank()) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.EMPTY_CONTENT)
        }
        if (sanitized.length > MAX_LYRICS_TEXT_CHARS) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.FILE_TOO_LARGE)
        }

        val parsed = LyricsUtils.parseLyrics(sanitized)
        if (parsed.synced.isNullOrEmpty()) {
            return LyricsImportValidationResult.Invalid(LyricsImportFailureReason.INVALID_LYRICS_CONTENT)
        }

        return LyricsImportValidationResult.Valid(
            ValidatedLyricsImport(
                sanitizedContent = sanitized,
                parsedLyrics = parsed
            )
        )
    }

    fun messageFor(reason: LyricsImportFailureReason): String = when (reason) {
        LyricsImportFailureReason.UNSUPPORTED_EXTENSION -> "Only .lrc and .ttml lyrics files are supported."
        LyricsImportFailureReason.UNSUPPORTED_MIME_TYPE -> "The selected file type is not a supported lyrics file."
        LyricsImportFailureReason.FILE_TOO_LARGE -> "Lyrics file is too large."
        LyricsImportFailureReason.EMPTY_CONTENT -> "Lyrics file is empty."
        LyricsImportFailureReason.INVALID_ENCODING -> "Lyrics file could not be decoded safely."
        LyricsImportFailureReason.INVALID_LYRICS_CONTENT -> "File does not contain valid lyrics."
    }

    private fun resolveDocumentFormat(fileName: String?): LyricsDocumentFormat? {
        val ext = fileName?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase()
            ?: return null
        return LyricsDocumentFormat.entries.firstOrNull { it.extension == ext }
    }

    private fun hasSupportedMimeType(format: LyricsDocumentFormat, mimeType: String?): Boolean {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (normalized.isBlank()) return true
        return normalized in format.allowedMimeTypes
    }

    private fun maxFileBytesFor(format: LyricsDocumentFormat): Int =
        if (format == LyricsDocumentFormat.TTML) MAX_TTML_FILE_BYTES else MAX_LYRICS_FILE_BYTES

    private fun decodeUtfText(payload: ByteArray): String? {
        return runCatching {
            val offset = if (payload.size >= 3 &&
                payload[0] == 0xEF.toByte() &&
                payload[1] == 0xBB.toByte() &&
                payload[2] == 0xBF.toByte()
            ) 3 else 0
            payload.decodeToString(startIndex = offset, throwOnInvalidSequence = true)
        }.getOrNull()
    }

    private fun sanitizeImportedLyrics(rawText: String): String {
        return rawText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lineSequence()
            .map { rawLine ->
                rawLine.trimEnd('\uFEFF').filterNot { ch ->
                    ch.isISOControl() && ch != '\t'
                }
            }
            .joinToString("\n")
            .trim()
    }
}
