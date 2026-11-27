package com.hitarashi.multibox.core.telegram

import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TDLib implementation for discovering accessible chats and scanning audio/document messages
 * for caption metadata (`{"codec": "...", "track_id": "..."}`).
 */
@Singleton
internal class TdlibMediaCatalogGateway @Inject constructor(
    private val authGateway: TdlibAuthGateway
) : TelegramMediaCatalogGateway {

    override suspend fun listChats(limit: Int): Result<List<TelegramChatSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeLimit = limit.coerceIn(1, 200)
                // Warm the main chat list cache cleanly; TDLib throws 404 when end of list is reached.
                runCatching {
                    authGateway.sendRequest<TdApi.Ok>(
                        TdApi.LoadChats(TdApi.ChatListMain(), safeLimit)
                    )
                }
                val chats = authGateway.sendRequest<TdApi.Chats>(
                    TdApi.GetChats(TdApi.ChatListMain(), safeLimit)
                )
                (chats.chatIds ?: LongArray(0)).toList().mapNotNull { chatId ->
                    runCatching {
                        val chat = authGateway.sendRequest<TdApi.Chat>(TdApi.GetChat(chatId))
                        val isChannel = (chat.type as? TdApi.ChatTypeSupergroup)?.isChannel == true
                        TelegramChatSummary(
                            chatId = chat.id,
                            title = chat.title.ifBlank { "Chat $chatId" },
                            isChannel = isChannel
                        )
                    }.onFailure { err ->
                        Timber.w(err, "Skipping unreadable TDLib chat %d", chatId)
                    }.getOrNull()
                }
            }
        }

    override suspend fun scanChatAudioMessages(
        chatId: Long,
        maxMessages: Int
    ): Result<List<TelegramCatalogAudioMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            val collected = mutableListOf<TelegramCatalogAudioMessage>()
            var fromMessageId = 0L
            var remaining = maxMessages.coerceIn(1, 1000)

            while (remaining > 0) {
                val pageLimit = minOf(remaining, 100)
                val page = authGateway.sendRequest<TdApi.Messages>(
                    TdApi.GetChatHistory(chatId, fromMessageId, 0, pageLimit, false)
                )
                val msgs = page.messages
                if (msgs.isNullOrEmpty()) break

                msgs.forEach { msg ->
                    extractAudioMessage(chatId, msg)?.let(collected::add)
                }

                val oldestId = msgs.last().id
                if (oldestId == fromMessageId || msgs.size < pageLimit) break
                fromMessageId = oldestId
                remaining -= msgs.size
            }
            collected
        }
    }

    private fun extractAudioMessage(chatId: Long, msg: TdApi.Message): TelegramCatalogAudioMessage? {
        return when (val content = msg.content) {
            is TdApi.MessageAudio -> {
                val audio = content.audio ?: return null
                val file = audio.audio ?: return null
                TelegramCatalogAudioMessage(
                    chatId = chatId,
                    messageId = msg.id,
                    fileId = file.id,
                    uniqueFileId = file.remote?.uniqueId.orEmpty(),
                    fileName = audio.fileName.ifBlank { audio.title.ifBlank { "track_${msg.id}.m4a" } },
                    mimeType = audio.mimeType,
                    fileSizeBytes = maxOf(file.size, file.expectedSize),
                    durationSec = audio.duration,
                    caption = content.caption?.text.orEmpty(),
                    dateEpochSec = msg.date.toLong()
                )
            }
            is TdApi.MessageDocument -> {
                val doc = content.document ?: return null
                val file = doc.document ?: return null
                if (!looksLikeAudioDocument(doc.fileName, doc.mimeType, content.caption?.text)) {
                    return null
                }
                TelegramCatalogAudioMessage(
                    chatId = chatId,
                    messageId = msg.id,
                    fileId = file.id,
                    uniqueFileId = file.remote?.uniqueId.orEmpty(),
                    fileName = doc.fileName.ifBlank { "track_${msg.id}" },
                    mimeType = doc.mimeType,
                    fileSizeBytes = maxOf(file.size, file.expectedSize),
                    durationSec = 0,
                    caption = content.caption?.text.orEmpty(),
                    dateEpochSec = msg.date.toLong()
                )
            }
            else -> null
        }
    }

    private fun looksLikeAudioDocument(fileName: String?, mimeType: String?, caption: String?): Boolean {
        if (!caption.isNullOrBlank() && caption.contains("track_id")) return true
        val mime = mimeType.orEmpty().lowercase()
        if (mime.startsWith("audio/")) return true
        val name = fileName.orEmpty().lowercase()
        return name.endsWith(".m4a") ||
            name.endsWith(".alac") ||
            name.endsWith(".aac") ||
            name.endsWith(".ec3") ||
            name.endsWith(".eac3") ||
            name.endsWith(".flac") ||
            name.endsWith(".mp3")
    }
}
