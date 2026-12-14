package com.hitarashi.multibox.core.telegram

import com.hitarashi.multibox.core.model.applemusic.MusicChannelFileFilter
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.MessageVideo

internal fun extractMessageText(msg: Message): String? =
    (msg.content as? MessageText)?.text?.text

internal fun extractMessageCaption(msg: Message): String? = when (val c = msg.content) {
    is MessageAudio -> c.caption.text.trim().takeIf { it.isNotEmpty() }
    is MessageDocument -> c.caption.text.trim().takeIf { it.isNotEmpty() }
    is MessageVideo -> c.caption.text.trim().takeIf { it.isNotEmpty() }
    is MessagePhoto -> c.caption.text.trim().takeIf { it.isNotEmpty() }
    else -> null
}

internal fun extractMessageFileName(msg: Message): String? = when (val c = msg.content) {
    is MessageAudio -> c.audio.fileName.trim().takeIf { it.isNotEmpty() }
    is MessageDocument -> c.document.fileName.trim().takeIf { it.isNotEmpty() }
    is MessageVideo -> c.video.fileName.trim().takeIf { it.isNotEmpty() }
    else -> null
}

internal fun extractMessagePreview(msg: Message): String? {
    val raw = when (val c = msg.content) {
        is MessageAudio -> {
            val title = c.audio.title.takeIf { it.isNotBlank() }
            val performer = c.audio.performer.takeIf { it.isNotBlank() }
            val caption = c.caption.text.trim()
            listOfNotNull(performer, title).joinToString(" \u2013 ")
                .ifBlank {
                    caption.takeUnless { it.startsWith("{") }
                        ?: c.audio.fileName.takeIf { it.isNotBlank() }
                        ?: "New audio track added"
                }
        }
        is MessageDocument -> {
            val caption = c.caption.text.trim()
            caption.takeUnless { it.startsWith("{") }
                ?: c.document.fileName.takeIf { it.isNotBlank() }
                ?: "New file added"
        }
        is MessageVideo -> {
            val caption = c.caption.text.trim()
            caption.takeUnless { it.startsWith("{") }
                ?: c.video.fileName.takeIf { it.isNotBlank() }
                ?: "New video added"
        }
        is MessagePhoto -> c.caption.text.trim().ifBlank { "New photo added" }
        is MessageText -> c.text.text.trim()
        else -> ""
    }
    return raw.trim().takeIf { it.isNotEmpty() }?.take(140)
}

internal fun extractAudioMessage(chatId: Long, msg: Message): TelegramCatalogAudioMessage? =
    extractAudioFromContent(
        chatId = chatId,
        messageId = msg.id,
        dateEpochSec = msg.date.toLong(),
        content = msg.content
    )

internal fun extractAudioFromContent(
    chatId: Long,
    messageId: Long,
    dateEpochSec: Long,
    content: MessageContent
): TelegramCatalogAudioMessage? {
    return when (content) {
        is MessageAudio -> {
            val audio = content.audio
            val file = audio.audio
            TelegramCatalogAudioMessage(
                chatId = chatId,
                messageId = messageId,
                fileId = file.id,
                uniqueFileId = file.remote.uniqueId,
                fileName = audio.fileName.ifBlank {
                    audio.title.ifBlank { "track_${messageId}.m4a" }
                },
                mimeType = audio.mimeType,
                fileSizeBytes = maxOf(file.size, file.expectedSize),
                durationSec = audio.duration,
                caption = content.caption.text,
                dateEpochSec = dateEpochSec
            )
        }
        is MessageDocument -> {
            val doc = content.document
            val file = doc.document
            if (!looksLikeAudioDocument(doc.fileName, doc.mimeType, content.caption.text)) {
                return null
            }
            TelegramCatalogAudioMessage(
                chatId = chatId,
                messageId = messageId,
                fileId = file.id,
                uniqueFileId = file.remote.uniqueId,
                fileName = doc.fileName.ifBlank { "track_${messageId}" },
                mimeType = doc.mimeType,
                fileSizeBytes = maxOf(file.size, file.expectedSize),
                durationSec = 0,
                caption = content.caption.text,
                dateEpochSec = dateEpochSec
            )
        }
        else -> null
    }
}

internal fun extractMediaMessage(chatId: Long, msg: Message): TelegramCatalogMediaMessage? =
    extractMediaFromContent(
        chatId = chatId,
        messageId = msg.id,
        dateEpochSec = msg.date.toLong(),
        content = msg.content
    )

internal fun extractMediaFromContent(
    chatId: Long,
    messageId: Long,
    dateEpochSec: Long,
    content: MessageContent
): TelegramCatalogMediaMessage? {
    return when (content) {
        is MessageVideo -> {
            val video = content.video
            val file = video.video
            val thumb = video.thumbnail
            TelegramCatalogMediaMessage(
                chatId = chatId,
                messageId = messageId,
                fileId = file.id,
                uniqueFileId = file.remote.uniqueId,
                fileName = video.fileName.ifBlank { "video_${messageId}.mp4" },
                mimeType = video.mimeType,
                fileSizeBytes = maxOf(file.size, file.expectedSize),
                durationSec = video.duration,
                width = video.width,
                height = video.height,
                thumbnailFileId = thumb?.file?.id,
                thumbnailWidth = thumb?.width ?: 0,
                thumbnailHeight = thumb?.height ?: 0,
                caption = content.caption.text,
                dateEpochSec = dateEpochSec
            )
        }
        is MessageAudio -> {
            val audio = content.audio
            val file = audio.audio
            TelegramCatalogMediaMessage(
                chatId = chatId,
                messageId = messageId,
                fileId = file.id,
                uniqueFileId = file.remote.uniqueId,
                fileName = audio.fileName.ifBlank {
                    audio.title.ifBlank { "audio_${messageId}.m4a" }
                },
                mimeType = audio.mimeType,
                fileSizeBytes = maxOf(file.size, file.expectedSize),
                durationSec = audio.duration,
                caption = content.caption.text,
                dateEpochSec = dateEpochSec
            )
        }
        is MessageDocument -> {
            val doc = content.document
            val file = doc.document
            val caption = content.caption.text
            if (!looksLikeSplitMediaDocument(doc.fileName, doc.mimeType, caption)) {
                return null
            }
            val thumb = doc.thumbnail
            TelegramCatalogMediaMessage(
                chatId = chatId,
                messageId = messageId,
                fileId = file.id,
                uniqueFileId = file.remote.uniqueId,
                fileName = doc.fileName.ifBlank { "media_${messageId}" },
                mimeType = doc.mimeType,
                fileSizeBytes = maxOf(file.size, file.expectedSize),
                durationSec = 0,
                thumbnailFileId = thumb?.file?.id,
                thumbnailWidth = thumb?.width ?: 0,
                thumbnailHeight = thumb?.height ?: 0,
                caption = caption,
                dateEpochSec = dateEpochSec
            )
        }
        else -> null
    }
}

private fun looksLikeSplitMediaDocument(
    fileName: String?,
    mimeType: String?,
    caption: String?
): Boolean {
    if (!caption.isNullOrBlank()) {
        if (caption.contains("\"kind\"")) return true
        if (caption.contains("\"type\"") && caption.contains("\"ids\"")) return true
    }
    val mime = mimeType.orEmpty().lowercase()
    if (mime.startsWith("video/") ||
        mime.startsWith("audio/") ||
        mime == "application/epub+zip" ||
        mime == "application/pdf" ||
        mime.contains("comicbook") ||
        mime.contains("cbz") ||
        mime.contains("cbr")
    ) {
        return true
    }
    val name = fileName.orEmpty().lowercase()
    return name.endsWith(".mkv") ||
        name.endsWith(".mks") ||
        name.endsWith(".mka") ||
        name.endsWith(".mp4") ||
        name.endsWith(".webm") ||
        name.endsWith(".mov") ||
        name.endsWith(".avi") ||
        name.endsWith(".m4v") ||
        name.endsWith(".ts") ||
        name.endsWith(".m4a") ||
        name.endsWith(".aac") ||
        name.endsWith(".ec3") ||
        name.endsWith(".eac3") ||
        name.endsWith(".ac3") ||
        name.endsWith(".flac") ||
        name.endsWith(".opus") ||
        name.endsWith(".ogg") ||
        name.endsWith(".mp3") ||
        name.endsWith(".ass") ||
        name.endsWith(".ssa") ||
        name.endsWith(".srt") ||
        name.endsWith(".vtt") ||
        name.endsWith(".sup") ||
        name.endsWith(".cbz") ||
        name.endsWith(".cbr") ||
        name.endsWith(".cb7") ||
        name.endsWith(".cbt") ||
        name.endsWith(".epub") ||
        name.endsWith(".pdf")
}

private fun looksLikeAudioDocument(fileName: String?, mimeType: String?, caption: String?): Boolean {
    if (MusicChannelFileFilter.isArchiveFile(fileName, mimeType)) {
        return false
    }
    if (MusicChannelFileFilter.isAudioFile(fileName, mimeType)) {
        return true
    }
    return !caption.isNullOrBlank() && caption.contains("track_id")
}
