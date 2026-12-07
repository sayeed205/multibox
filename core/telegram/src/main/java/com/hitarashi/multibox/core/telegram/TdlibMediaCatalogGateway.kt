package com.hitarashi.multibox.core.telegram

import com.hitarashi.multibox.core.model.telegram.BotHandshakeConfigParser
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.ParsedBotConnectReply
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramAudioScanResult
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamState
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.core.model.telegram.TelegramMediaCatalogGateway
import com.hitarashi.multibox.core.model.telegram.TelegramMediaScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.drinkless.tdlib.TdApi
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * TDLib implementation for bot handshake, folder/mute automation, chat listing,
 * live channel notifications, and audio caption scanning.
 */
@Singleton
internal class TdlibMediaCatalogGateway @Inject constructor(
    private val authGateway: TdlibAuthGateway
) : TelegramMediaCatalogGateway {

    override val incomingNewMessages: Flow<TelegramIncomingChannelMessage> = authGateway.updates
        .filterIsInstance<TdApi.UpdateNewMessage>()
        .mapNotNull { update ->
            val msg = update.message ?: return@mapNotNull null
            if (msg.isOutgoing && !msg.isChannelPost) return@mapNotNull null
            val preview = extractMessagePreview(msg) ?: return@mapNotNull null
            TelegramIncomingChannelMessage(
                chatId = msg.chatId,
                messageId = msg.id,
                previewText = preview,
                rawCaption = extractMessageCaption(msg),
                fileName = extractMessageFileName(msg),
                audioMessage = extractAudioMessage(msg.chatId, msg),
                mediaMessage = extractMediaMessage(msg.chatId, msg)
            )
        }

    override val channelMutations: Flow<TelegramChannelMutation> = authGateway.updates
        .mapNotNull { update ->
            when (update) {
                is TdApi.UpdateDeleteMessages -> {
                    if (!update.isPermanent || update.fromCache) return@mapNotNull null
                    val ids = update.messageIds?.toList().orEmpty()
                    if (ids.isEmpty()) return@mapNotNull null
                    TelegramChannelMutation.Deleted(chatId = update.chatId, messageIds = ids)
                }
                is TdApi.UpdateMessageContent -> {
                    val nowEpoch = System.currentTimeMillis() / 1000L
                    val audio = extractAudioFromContent(
                        chatId = update.chatId,
                        messageId = update.messageId,
                        dateEpochSec = nowEpoch,
                        content = update.newContent
                    )
                    val media = extractMediaFromContent(
                        chatId = update.chatId,
                        messageId = update.messageId,
                        dateEpochSec = nowEpoch,
                        content = update.newContent
                    )
                    TelegramChannelMutation.Edited(
                        chatId = update.chatId,
                        messageId = update.messageId,
                        audioMessage = audio,
                        mediaMessage = media
                    )
                }
                else -> null
            }
        }

    override val fileStreamUpdates: Flow<TelegramFileStreamState> = authGateway.updates
        .filterIsInstance<TdApi.UpdateFile>()
        .mapNotNull { update -> update.file?.toStreamState() }

    override suspend fun listChats(limit: Int): Result<List<TelegramChatSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeLimit = limit.coerceIn(1, 200)
                warmMainChatList(safeLimit)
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

    override suspend fun listKnownBots(limit: Int): Result<List<TelegramBotSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeLimit = limit.coerceIn(1, 200)
                warmMainChatList(safeLimit)
                val chats = authGateway.sendRequest<TdApi.Chats>(
                    TdApi.GetChats(TdApi.ChatListMain(), safeLimit)
                )
                (chats.chatIds ?: LongArray(0)).toList().mapNotNull { chatId ->
                    runCatching {
                        val chat = authGateway.sendRequest<TdApi.Chat>(TdApi.GetChat(chatId))
                        val privateChat = chat.type as? TdApi.ChatTypePrivate ?: return@mapNotNull null
                        val user = authGateway.sendRequest<TdApi.User>(TdApi.GetUser(privateChat.userId))
                        if (user.type !is TdApi.UserTypeBot) return@mapNotNull null
                        user.toBotSummary(chatId = chat.id, fallbackTitle = chat.title)
                    }.getOrNull()
                }.distinctBy { it.botUserId }
            }
        }

    override suspend fun searchBotByUsername(username: String): Result<TelegramBotSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalized = username.trim().removePrefix("@")
                require(normalized.isNotBlank()) { "Enter a bot @username." }

                val chat = authGateway.sendRequest<TdApi.Chat>(TdApi.SearchPublicChat(normalized))
                val privateChat = chat.type as? TdApi.ChatTypePrivate
                    ?: throw IllegalArgumentException("@$normalized is not a Telegram bot.")
                val user = authGateway.sendRequest<TdApi.User>(TdApi.GetUser(privateChat.userId))
                if (user.type !is TdApi.UserTypeBot) {
                    throw IllegalArgumentException("@$normalized is a user account, not a bot.")
                }
                user.toBotSummary(chatId = chat.id, fallbackTitle = chat.title)
            }
        }

    override suspend fun connectBot(bot: TelegramBotSummary): Result<BotHandshakeOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                val botChat = authGateway.sendRequest<TdApi.Chat>(
                    TdApi.CreatePrivateChat(bot.botUserId, false)
                )
                val sentMsg = authGateway.sendRequest<TdApi.Message>(
                    TdApi.SendMessage(
                        botChat.id,
                        null,
                        null,
                        null,
                        null,
                        TdApi.InputMessageText(
                            TdApi.FormattedText("/connect", emptyArray()),
                            null,
                            false
                        )
                    )
                )

                val replyTriple = awaitBotConnectReply(botChat.id, sentMsg.id, sentMsg.date)
                    ?: return@runCatching BotHandshakeOutcome.TimedOut(
                        bot = bot,
                        message = "Bot did not reply in time. Make sure the bot is running and retry."
                    )

                val (replyMsgId, rawReplyText, parsed) = replyTriple
                if (parsed.isUnauthorized) {
                    val user = authGateway.currentUser.value
                    return@runCatching BotHandshakeOutcome.Unauthorized(
                        bot = bot,
                        message = rawReplyText,
                        userId = user?.id,
                        username = user?.username
                    )
                }

                if (parsed.isEmptyChannels || parsed.channels.isEmpty()) {
                    return@runCatching BotHandshakeOutcome.EmptyChannels(
                        bot = bot,
                        message = rawReplyText
                    )
                }

                var joinedCount = 0
                for (link in parsed.inviteLinks) {
                    val joined = requestJoinWithInviteLink(link)
                    if (joined) joinedCount++
                }

                if (parsed.inviteLinks.isNotEmpty()) {
                    // Brief pause allows the bot's chat_join_request handler to auto-approve & scrub links.
                    delay(1_200L)
                }

                // Scrub both our outgoing /connect command and the bot config reply so DM stays clean.
                runCatching {
                    authGateway.sendRequest<TdApi.Ok>(
                        TdApi.DeleteMessages(botChat.id, longArrayOf(sentMsg.id, replyMsgId), true)
                    )
                }

                val channelIds = parsed.channels.map { it.chatId }.distinct()
                var mutedCount = 0
                for (channelId in channelIds) {
                    if (muteChannelForever(channelId)) mutedCount++
                }

                val folderChatIds = (channelIds + botChat.id).distinct()
                val folderResult = ensureMultiboxChatFolder(folderChatIds)
                BotHandshakeOutcome.Connected(
                    bot = bot.copy(chatId = botChat.id),
                    channels = parsed.channels,
                    joinedCount = joinedCount,
                    folderUpdated = folderResult.isSuccess,
                    mutedCount = mutedCount,
                    folderWarning = folderResult.exceptionOrNull()?.localizedMessage
                )
            }
        }

    override suspend fun scanChatAudioMessages(
        chatId: Long,
        maxMessages: Int
    ): Result<List<TelegramCatalogAudioMessage>> =
        scanChatAudioHistory(chatId, maxMessages).map { it.messages }

    override suspend fun scanChatAudioHistory(
        chatId: Long,
        maxMessages: Int
    ): Result<TelegramAudioScanResult> = scanChatHistoryItems(chatId, maxMessages, ::extractAudioMessage)
        .map { (messages, reachedHistoryEnd, oldestSeenMessageId) ->
            TelegramAudioScanResult(
                messages = messages,
                reachedHistoryEnd = reachedHistoryEnd,
                oldestScannedMessageId = oldestSeenMessageId
            )
        }

    override suspend fun scanChatAudioSince(
        chatId: Long,
        afterMessageId: Long,
        maxMessages: Int
    ): Result<TelegramAudioScanResult> = scanChatHistorySinceItems(
        chatId = chatId,
        afterMessageId = afterMessageId,
        maxMessages = maxMessages
    ) { cid, msg -> extractAudioMessage(cid, msg) }.map { (messages, reachedHistoryEnd, oldestSeenMessageId) ->
        TelegramAudioScanResult(
            messages = messages,
            reachedHistoryEnd = reachedHistoryEnd,
            oldestScannedMessageId = oldestSeenMessageId
        )
    }

    override suspend fun scanChatMediaHistory(
        chatId: Long,
        maxMessages: Int
    ): Result<TelegramMediaScanResult> = withContext(Dispatchers.IO) {
        val opened = runCatching {
            authGateway.sendRequest<TdApi.Ok>(TdApi.OpenChat(chatId))
        }.isSuccess
        try {
            // Query server-backed document index so edited captions are always refreshed
            // even when TDLib already cached older GetChatHistory pages locally.
            val freshDocs = fetchFreshDocumentMessages(chatId, maxMessages)
            scanChatHistoryItems(chatId, maxMessages) { cid, msg ->
                extractMediaMessage(cid, freshDocs[msg.id] ?: msg)
            }.map { (messages, reachedHistoryEnd, oldestSeenMessageId) ->
                TelegramMediaScanResult(
                    messages = messages,
                    reachedHistoryEnd = reachedHistoryEnd,
                    oldestScannedMessageId = oldestSeenMessageId
                )
            }
        } finally {
            if (opened) {
                runCatching { authGateway.sendRequest<TdApi.Ok>(TdApi.CloseChat(chatId)) }
            }
        }
    }

    override suspend fun scanChatMediaSince(
        chatId: Long,
        afterMessageId: Long,
        maxMessages: Int
    ): Result<TelegramMediaScanResult> = withContext(Dispatchers.IO) {
        val rawResult = scanChatHistorySinceItems(
            chatId = chatId,
            afterMessageId = afterMessageId,
            maxMessages = maxMessages
        ) { _, msg -> msg }
        rawResult.map { (rawMsgs, reachedHistoryEnd, oldestSeenMessageId) ->
            if (rawMsgs.isEmpty()) {
                TelegramMediaScanResult(
                    messages = emptyList(),
                    reachedHistoryEnd = reachedHistoryEnd,
                    oldestScannedMessageId = oldestSeenMessageId
                )
            } else {
                val freshById = HashMap<Long, TdApi.Message>(rawMsgs.size)
                rawMsgs.map { it.id }.chunked(100).forEach { idChunk ->
                    runCatching {
                        authGateway.sendRequest<TdApi.Messages>(
                            TdApi.GetMessages(chatId, idChunk.toLongArray())
                        )
                    }.getOrNull()?.messages.orEmpty().filterNotNull().forEach { freshMsg ->
                        freshById[freshMsg.id] = freshMsg
                    }
                }
                val extracted = rawMsgs.mapNotNull { raw ->
                    extractMediaMessage(chatId, freshById[raw.id] ?: raw)
                }
                TelegramMediaScanResult(
                    messages = extracted,
                    reachedHistoryEnd = reachedHistoryEnd,
                    oldestScannedMessageId = oldestSeenMessageId
                )
            }
        }
    }

    private suspend fun <T> scanChatHistorySinceItems(
        chatId: Long,
        afterMessageId: Long,
        maxMessages: Int,
        extractor: (Long, TdApi.Message) -> T?
    ): Result<HistoryScanPageResult<T>> = withContext(Dispatchers.IO) {
        runCatching {
            val collected = mutableListOf<T>()
            val seenIds = HashSet<Long>()
            var fromMessageId = 0L
            var remaining = maxMessages.coerceIn(1, 10_000)
            var reachedBoundary = false
            var oldestSeenMessageId: Long? = null

            while (remaining > 0) {
                val pageLimit = minOf(remaining, 100)
                val page = authGateway.sendRequest<TdApi.Messages>(
                    TdApi.GetChatHistory(chatId, fromMessageId, 0, pageLimit, false)
                )
                val msgs = page.messages
                if (msgs.isNullOrEmpty()) {
                    reachedBoundary = true
                    break
                }

                var newlySeen = 0
                for (msg in msgs) {
                    oldestSeenMessageId = oldestSeenMessageId?.let { minOf(it, msg.id) } ?: msg.id
                    if (msg.id <= afterMessageId) {
                        reachedBoundary = true
                        continue
                    }
                    if (seenIds.add(msg.id)) {
                        newlySeen++
                        extractor(chatId, msg)?.let(collected::add)
                    }
                }

                val oldestId = msgs.last().id
                if (reachedBoundary || oldestId == fromMessageId || newlySeen == 0) {
                    reachedBoundary = true
                    break
                }
                fromMessageId = oldestId
                remaining -= newlySeen
            }
            HistoryScanPageResult(
                items = collected,
                reachedHistoryEnd = reachedBoundary,
                oldestSeenMessageId = oldestSeenMessageId
            )
        }
    }

    private suspend fun fetchFreshDocumentMessages(
        chatId: Long,
        maxMessages: Int
    ): Map<Long, TdApi.Message> {
        val fresh = HashMap<Long, TdApi.Message>()
        var fromMessageId = 0L
        var remaining = maxMessages.coerceIn(1, 10_000)
        while (remaining > 0) {
            val pageLimit = minOf(remaining, 100)
            val found = runCatching {
                authGateway.sendRequest<TdApi.FoundChatMessages>(
                    TdApi.SearchChatMessages(
                        chatId,
                        null,
                        "",
                        null,
                        fromMessageId,
                        0,
                        pageLimit,
                        TdApi.SearchMessagesFilterDocument()
                    )
                )
            }.getOrNull() ?: break
            val msgs = found.messages
            if (msgs.isNullOrEmpty()) break
            msgs.forEach { msg -> fresh[msg.id] = msg }
            val nextId = found.nextFromMessageId
            if (nextId == 0L || nextId == fromMessageId) break
            fromMessageId = nextId
            remaining -= msgs.size
        }
        return fresh
    }

    private data class HistoryScanPageResult<T>(
        val items: List<T>,
        val reachedHistoryEnd: Boolean,
        val oldestSeenMessageId: Long?
    )

    private suspend fun <T> scanChatHistoryItems(
        chatId: Long,
        maxMessages: Int,
        extractor: (Long, TdApi.Message) -> T?
    ): Result<HistoryScanPageResult<T>> = withContext(Dispatchers.IO) {
        runCatching {
            val collected = mutableListOf<T>()
            val seenIds = HashSet<Long>()
            var fromMessageId = 0L
            var remaining = maxMessages.coerceIn(1, 10_000)
            var reachedHistoryEnd = false
            var oldestSeenMessageId: Long? = null

            while (remaining > 0) {
                val pageLimit = minOf(remaining, 100)
                val page = authGateway.sendRequest<TdApi.Messages>(
                    TdApi.GetChatHistory(chatId, fromMessageId, 0, pageLimit, false)
                )
                val msgs = page.messages
                if (msgs.isNullOrEmpty()) {
                    reachedHistoryEnd = true
                    break
                }

                var newlySeen = 0
                msgs.forEach { msg ->
                    oldestSeenMessageId = oldestSeenMessageId?.let { minOf(it, msg.id) } ?: msg.id
                    if (seenIds.add(msg.id)) {
                        newlySeen++
                        extractor(chatId, msg)?.let(collected::add)
                    }
                }

                val oldestId = msgs.last().id
                if (oldestId == fromMessageId || newlySeen == 0) {
                    reachedHistoryEnd = true
                    break
                }
                fromMessageId = oldestId
                remaining -= newlySeen
            }
            HistoryScanPageResult(
                items = collected,
                reachedHistoryEnd = reachedHistoryEnd,
                oldestSeenMessageId = oldestSeenMessageId
            )
        }
    }

    override suspend fun warmChats(chatIds: List<Long>) {
        withContext(Dispatchers.IO) {
            chatIds.distinct().forEach { chatId ->
                runCatching {
                    authGateway.sendRequest<TdApi.Chat>(TdApi.GetChat(chatId))
                    authGateway.sendRequest<TdApi.Messages>(
                        TdApi.GetChatHistory(chatId, 0L, 0, 1, false)
                    )
                }.onFailure { err ->
                    Timber.d(err, "Failed warming chat %d", chatId)
                }
            }
        }
    }

    override suspend fun fetchRecentIncomingTexts(chatId: Long, limit: Int): List<Pair<Long, String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeLimit = limit.coerceIn(1, 50)
                val history = authGateway.sendRequest<TdApi.Messages>(
                    TdApi.GetChatHistory(chatId, 0L, 0, safeLimit, false)
                )
                history.messages
                    ?.filter { !it.isOutgoing }
                    ?.mapNotNull { msg ->
                        val text = extractMessageText(msg)?.trim()?.takeIf { it.isNotEmpty() }
                            ?: return@mapNotNull null
                        msg.id to text
                    }
                    .orEmpty()
            }.getOrDefault(emptyList())
        }

    override suspend fun deleteChatMessages(chatId: Long, messageIds: LongArray): Boolean =
        withContext(Dispatchers.IO) {
            if (messageIds.isEmpty()) return@withContext true
            runCatching {
                authGateway.sendRequest<TdApi.Ok>(
                    TdApi.DeleteMessages(chatId, messageIds, true)
                )
                true
            }.getOrDefault(false)
        }

    override suspend fun ensureLocalFile(
        fileId: Int,
        chatId: Long?,
        messageId: Long?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedFileId = resolvePlayableFileId(fileId, chatId, messageId).getOrThrow()
            downloadSync(resolvedFileId)
                ?: throw IllegalStateException("Failed downloading Telegram file $resolvedFileId.")
        }
    }

    override suspend fun downloadMessageThumbnail(
        chatId: Long,
        messageId: Long,
        fileId: Int
    ): String? = withContext(Dispatchers.IO) {
        if (fileId > 0) {
            runCatching { downloadSync(fileId) }.getOrNull()?.let { return@withContext it }
        }
        runCatching {
            val msg = runCatching {
                authGateway.sendRequest<TdApi.Message>(TdApi.GetMessage(chatId, messageId))
            }.getOrElse {
                runCatching { authGateway.sendRequest<TdApi.Chat>(TdApi.GetChat(chatId)) }
                authGateway.sendRequest<TdApi.Message>(TdApi.GetMessage(chatId, messageId))
            }
            val thumbFileId = when (val c = msg.content) {
                is TdApi.MessageVideo -> c.video?.thumbnail?.file?.id
                is TdApi.MessageDocument -> c.document?.thumbnail?.file?.id
                else -> null
            } ?: return@runCatching null
            downloadSync(thumbFileId)
        }.getOrNull()
    }

    override suspend fun resolvePlayableFileId(
        fileId: Int,
        chatId: Long?,
        messageId: Long?
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (chatId != null && messageId != null) {
                val fromMessage = runCatching {
                    val msg = runCatching {
                        authGateway.sendRequest<TdApi.Message>(TdApi.GetMessage(chatId, messageId))
                    }.getOrElse {
                        // Load chat into TDLib session if GetMessage raced before GetChat.
                        runCatching { authGateway.sendRequest<TdApi.Chat>(TdApi.GetChat(chatId)) }
                        authGateway.sendRequest<TdApi.Message>(TdApi.GetMessage(chatId, messageId))
                    }
                    extractMediaMessage(chatId, msg)?.let { it.fileId to it.fileSizeBytes }
                        ?: extractAudioMessage(chatId, msg)?.let { it.fileId to it.fileSizeBytes }
                }.getOrNull()
                if (fromMessage != null) {
                    Timber.d(
                        "Resolved Telegram media message chat=%d msg=%d -> fileId=%d (cached=%d, size=%d)",
                        chatId,
                        messageId,
                        fromMessage.first,
                        fileId,
                        fromMessage.second
                    )
                    return@runCatching fromMessage.first
                }
            } else if (fileId > 0) {
                val existing = runCatching {
                    authGateway.sendRequest<TdApi.File>(TdApi.GetFile(fileId))
                }.getOrNull()
                if (existing != null) return@runCatching existing.id
            }

            throw IllegalStateException(
                "Telegram file $fileId (chat=$chatId, msg=$messageId) has no playable audio stream."
            )
        }
    }

    override suspend fun requestFileStream(
        fileId: Int,
        offset: Long
    ): Result<TelegramFileStreamState> = withContext(Dispatchers.IO) {
        runCatching {
            authGateway.sendRequest<TdApi.File>(
                TdApi.DownloadFile(
                    /* fileId = */ fileId,
                    /* priority = */ 32,
                    /* offset = */ offset.coerceAtLeast(0L),
                    /* limit = */ 0L,
                    /* synchronous = */ false
                )
            ).toStreamState()
        }
    }

    override suspend fun cancelFileDownload(fileId: Int): Boolean = withContext(Dispatchers.IO) {
        if (fileId <= 0) return@withContext false
        runCatching {
            authGateway.sendRequest<TdApi.Ok>(
                TdApi.CancelDownloadFile(fileId, false)
            )
            true
        }.getOrDefault(false)
    }

    override suspend fun addProfileAudio(fileId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(fileId > 0) { "Invalid Telegram fileId=$fileId for profile audio." }
            authGateway.sendRequest<TdApi.Ok>(TdApi.AddProfileAudio(fileId))
            Unit
        }
    }

    override suspend fun removeProfileAudio(fileId: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(fileId > 0) { "Invalid Telegram fileId=$fileId for profile audio." }
            authGateway.sendRequest<TdApi.Ok>(TdApi.RemoveProfileAudio(fileId))
            Unit
        }
    }

    override suspend fun awaitFileBytes(
        fileId: Int,
        position: Long,
        timeoutMs: Long
    ): Result<TelegramFileStreamState> = withContext(Dispatchers.IO) {
        runCatching {
            val safePos = position.coerceAtLeast(0L)
            var state = requestFileStream(fileId, safePos).getOrThrow()
            if (hasReadableBytes(state, safePos) || isPastEof(state, safePos)) {
                return@runCatching state
            }

            val deadlineMs = System.currentTimeMillis() + timeoutMs.coerceAtLeast(1_000L)
            while (System.currentTimeMillis() < deadlineMs) {
                val updated = withTimeoutOrNull(180L) {
                    authGateway.updates
                        .filterIsInstance<TdApi.UpdateFile>()
                        .filter { it.file.id == fileId }
                        .firstOrNull()
                }
                state = updated?.file?.toStreamState()
                    ?: authGateway.sendRequest<TdApi.File>(TdApi.GetFile(fileId)).toStreamState()

                if (hasReadableBytes(state, safePos) || isPastEof(state, safePos)) {
                    return@runCatching state
                }
            }
            throw IllegalStateException(
                "Timed out waiting for Telegram file $fileId at byte offset $safePos."
            )
        }
    }

    private fun TdApi.File.toStreamState(): TelegramFileStreamState = TelegramFileStreamState(
        fileId = id,
        totalSize = if (size > 0L) size else expectedSize,
        localPath = local?.path?.takeIf { it.isNotBlank() },
        downloadOffset = local?.downloadOffset ?: 0L,
        downloadedPrefixSize = local?.downloadedPrefixSize ?: 0L,
        isDownloadingCompleted = local?.isDownloadingCompleted == true
    )

    private fun hasReadableBytes(state: TelegramFileStreamState, position: Long): Boolean {
        val path = state.localPath ?: return false
        if (state.availableBytesFrom(position) <= 0L) return false
        return File(path).exists()
    }

    private fun isPastEof(state: TelegramFileStreamState, position: Long): Boolean =
        state.isDownloadingCompleted && state.totalSize > 0L && position >= state.totalSize

    private suspend fun downloadSync(fileId: Int): String? {
        val file = authGateway.sendRequest<TdApi.File>(
            TdApi.DownloadFile(
                /* fileId = */ fileId,
                /* priority = */ 32,
                /* offset = */ 0L,
                /* limit = */ 0L,
                /* synchronous = */ true
            )
        )
        val path = file.local?.path?.takeIf { it.isNotBlank() } ?: return null
        val completed = file.local?.isDownloadingCompleted == true
        return path.takeIf { completed && File(path).exists() }
    }

    private suspend fun warmMainChatList(safeLimit: Int) {
        runCatching {
            authGateway.sendRequest<TdApi.Ok>(
                TdApi.LoadChats(TdApi.ChatListMain(), safeLimit)
            )
        }
    }

    private suspend fun awaitBotConnectReply(
        chatId: Long,
        sentMsgId: Long,
        sentMsgDateSec: Int
    ): Triple<Long, String, ParsedBotConnectReply>? {
        val minDate = sentMsgDateSec - 2
        repeat(24) { attempt ->
            val history = runCatching {
                authGateway.sendRequest<TdApi.Messages>(
                    TdApi.GetChatHistory(chatId, 0L, 0, 10, false)
                )
            }.getOrNull()

            val match = history?.messages
                ?.asSequence()
                ?.filter { !it.isOutgoing && (it.id > sentMsgId || it.date >= minDate) }
                ?.mapNotNull { msg ->
                    val text = extractMessageText(msg) ?: return@mapNotNull null
                    val parsed = BotHandshakeConfigParser.parseReply(text) ?: return@mapNotNull null
                    Triple(msg.id, text, parsed)
                }
                ?.firstOrNull()

            if (match != null) return match
            if (attempt < 23) delay(500L)
        }
        return null
    }

    private suspend fun requestJoinWithInviteLink(link: String): Boolean {
        return try {
            authGateway.sendRequest<TdApi.Chat>(TdApi.JoinChatByInviteLink(link))
            true
        } catch (err: TdlibRequestException) {
            val msg = err.message.orEmpty()
            msg.contains("INVITE_REQUEST_SENT", ignoreCase = true) ||
                msg.contains("USER_ALREADY_PARTICIPANT", ignoreCase = true)
        } catch (err: Exception) {
            Timber.w(err, "Failed joining invite link")
            false
        }
    }

    private suspend fun muteChannelForever(chatId: Long): Boolean {
        return runCatching {
            // Ensure chat is loaded in TDLib before applying notification settings.
            runCatching { authGateway.sendRequest<TdApi.Chat>(TdApi.GetChat(chatId)) }
            val mutedSettings = TdApi.ChatNotificationSettings(
                /* useDefaultMuteFor = */ false,
                /* muteFor = */ Int.MAX_VALUE,
                /* useDefaultSound = */ true,
                /* soundId = */ 0L,
                /* useDefaultShowPreview = */ true,
                /* showPreview = */ false,
                /* useDefaultMuteStories = */ false,
                /* muteStories = */ true,
                /* useDefaultStorySound = */ true,
                /* storySoundId = */ 0L,
                /* useDefaultShowStoryPoster = */ true,
                /* showStoryPoster = */ false,
                /* useDefaultDisablePinnedMessageNotifications = */ false,
                /* disablePinnedMessageNotifications = */ true,
                /* useDefaultDisableMentionNotifications = */ false,
                /* disableMentionNotifications = */ true
            )
            authGateway.sendRequest<TdApi.Ok>(
                TdApi.SetChatNotificationSettings(chatId, mutedSettings)
            )
            true
        }.onFailure { err ->
            Timber.w(err, "Unable to mute chat %d", chatId)
        }.getOrDefault(false)
    }

    private suspend fun ensureMultiboxChatFolder(channelIds: List<Long>): Result<Unit> = runCatching {
        if (channelIds.isEmpty()) return@runCatching

        // Ensure TDLib knows about all target chats (including the bot DM) before modifying folders.
        channelIds.distinct().forEach { chatId ->
            runCatching { authGateway.sendRequest<TdApi.Chat>(TdApi.GetChat(chatId)) }
        }

        val existingInfo = authGateway.chatFolders.value.firstOrNull { info ->
            info.name?.text?.text.equals(MULTIBOX_FOLDER_NAME, ignoreCase = true)
        }

        if (existingInfo != null) {
            val current = authGateway.sendRequest<TdApi.ChatFolder>(
                TdApi.GetChatFolder(existingInfo.id)
            )
            val mergedIds = (current.includedChatIds.toList() + channelIds).distinct().toLongArray()
            current.includedChatIds = mergedIds
            authGateway.sendRequest<TdApi.ChatFolderInfo>(
                TdApi.EditChatFolder(existingInfo.id, current)
            )
            Timber.i(
                "Updated Multibox folder (id=%d) with %d chats",
                existingInfo.id,
                mergedIds.size
            )
        } else {
            val folder = TdApi.ChatFolder(
                /* name = */ TdApi.ChatFolderName(TdApi.FormattedText(MULTIBOX_FOLDER_NAME, emptyArray()), false),
                /* icon = */ TdApi.ChatFolderIcon(),
                /* colorId = */ -1,
                /* isShareable = */ false,
                /* pinnedChatIds = */ LongArray(0),
                /* includedChatIds = */ channelIds.distinct().toLongArray(),
                /* excludedChatIds = */ LongArray(0),
                /* excludeMuted = */ false,
                /* excludeRead = */ false,
                /* excludeArchived = */ false,
                /* includeContacts = */ false,
                /* includeNonContacts = */ false,
                /* includeBots = */ false,
                /* includeGroups = */ false,
                /* includeChannels = */ false
            )
            val created = authGateway.sendRequest<TdApi.ChatFolderInfo>(TdApi.CreateChatFolder(folder))
            Timber.i(
                "Created Multibox folder (id=%d) with %d chats",
                created.id,
                channelIds.distinct().size
            )
        }
    }.onFailure { err ->
        Timber.w(err, "ensureMultiboxChatFolder failed for %d chats", channelIds.distinct().size)
    }

    private fun TdApi.User.toBotSummary(chatId: Long?, fallbackTitle: String): TelegramBotSummary {
        val uname = usernames?.editableUsername?.takeIf { it.isNotBlank() }
            ?: usernames?.activeUsernames?.firstOrNull { it.isNotBlank() }
        val displayTitle = listOfNotNull(
            firstName?.takeIf { it.isNotBlank() },
            lastName?.takeIf { it.isNotBlank() }
        ).joinToString(" ").ifBlank { fallbackTitle.ifBlank { uname ?: "Bot $id" } }
        return TelegramBotSummary(
            botUserId = id,
            chatId = chatId,
            title = displayTitle,
            username = uname
        )
    }

    private fun extractMessageText(msg: TdApi.Message): String? =
        (msg.content as? TdApi.MessageText)?.text?.text

    private fun extractMessageCaption(msg: TdApi.Message): String? = when (val c = msg.content) {
        is TdApi.MessageAudio -> c.caption?.text?.trim()?.takeIf { it.isNotEmpty() }
        is TdApi.MessageDocument -> c.caption?.text?.trim()?.takeIf { it.isNotEmpty() }
        is TdApi.MessageVideo -> c.caption?.text?.trim()?.takeIf { it.isNotEmpty() }
        is TdApi.MessagePhoto -> c.caption?.text?.trim()?.takeIf { it.isNotEmpty() }
        else -> null
    }

    private fun extractMessageFileName(msg: TdApi.Message): String? = when (val c = msg.content) {
        is TdApi.MessageAudio -> c.audio?.fileName?.trim()?.takeIf { it.isNotEmpty() }
        is TdApi.MessageDocument -> c.document?.fileName?.trim()?.takeIf { it.isNotEmpty() }
        is TdApi.MessageVideo -> c.video?.fileName?.trim()?.takeIf { it.isNotEmpty() }
        else -> null
    }

    private fun extractMessagePreview(msg: TdApi.Message): String? {
        val raw = when (val c = msg.content) {
            is TdApi.MessageAudio -> {
                val title = c.audio?.title?.takeIf { it.isNotBlank() }
                val performer = c.audio?.performer?.takeIf { it.isNotBlank() }
                val caption = c.caption?.text?.trim().orEmpty()
                listOfNotNull(performer, title).joinToString(" – ")
                    .ifBlank {
                        caption.takeUnless { it.startsWith("{") }
                            ?: c.audio?.fileName?.takeIf { it.isNotBlank() }
                            ?: "New audio track added"
                    }
            }
            is TdApi.MessageDocument -> {
                val caption = c.caption?.text?.trim().orEmpty()
                caption.takeUnless { it.startsWith("{") }
                    ?: c.document?.fileName?.takeIf { it.isNotBlank() }
                    ?: "New file added"
            }
            is TdApi.MessageVideo -> {
                val caption = c.caption?.text?.trim().orEmpty()
                caption.takeUnless { it.startsWith("{") }
                    ?: c.video?.fileName?.takeIf { it.isNotBlank() }
                    ?: "New video added"
            }
            is TdApi.MessagePhoto -> c.caption?.text?.trim().orEmpty().ifBlank { "New photo added" }
            is TdApi.MessageText -> c.text?.text?.trim().orEmpty()
            else -> ""
        }
        return raw.trim().takeIf { it.isNotEmpty() }?.take(140)
    }

    private fun extractAudioMessage(chatId: Long, msg: TdApi.Message): TelegramCatalogAudioMessage? =
        extractAudioFromContent(
            chatId = chatId,
            messageId = msg.id,
            dateEpochSec = msg.date.toLong(),
            content = msg.content
        )

    private fun extractAudioFromContent(
        chatId: Long,
        messageId: Long,
        dateEpochSec: Long,
        content: TdApi.MessageContent?
    ): TelegramCatalogAudioMessage? {
        return when (content) {
            is TdApi.MessageAudio -> {
                val audio = content.audio ?: return null
                val file = audio.audio ?: return null
                TelegramCatalogAudioMessage(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = file.id,
                    uniqueFileId = file.remote?.uniqueId.orEmpty(),
                    fileName = audio.fileName.orEmpty().ifBlank {
                        audio.title.orEmpty().ifBlank { "track_${messageId}.m4a" }
                    },
                    mimeType = audio.mimeType,
                    fileSizeBytes = maxOf(file.size, file.expectedSize),
                    durationSec = audio.duration,
                    caption = content.caption?.text.orEmpty(),
                    dateEpochSec = dateEpochSec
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
                    messageId = messageId,
                    fileId = file.id,
                    uniqueFileId = file.remote?.uniqueId.orEmpty(),
                    fileName = doc.fileName.orEmpty().ifBlank { "track_${messageId}" },
                    mimeType = doc.mimeType,
                    fileSizeBytes = maxOf(file.size, file.expectedSize),
                    durationSec = 0,
                    caption = content.caption?.text.orEmpty(),
                    dateEpochSec = dateEpochSec
                )
            }
            else -> null
        }
    }

    private fun extractMediaMessage(chatId: Long, msg: TdApi.Message): TelegramCatalogMediaMessage? =
        extractMediaFromContent(
            chatId = chatId,
            messageId = msg.id,
            dateEpochSec = msg.date.toLong(),
            content = msg.content
        )

    private fun extractMediaFromContent(
        chatId: Long,
        messageId: Long,
        dateEpochSec: Long,
        content: TdApi.MessageContent?
    ): TelegramCatalogMediaMessage? {
        return when (content) {
            is TdApi.MessageVideo -> {
                val video = content.video ?: return null
                val file = video.video ?: return null
                val thumb = video.thumbnail?.takeIf { it.file != null }
                TelegramCatalogMediaMessage(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = file.id,
                    uniqueFileId = file.remote?.uniqueId.orEmpty(),
                    fileName = video.fileName.orEmpty().ifBlank { "video_${messageId}.mp4" },
                    mimeType = video.mimeType,
                    fileSizeBytes = maxOf(file.size, file.expectedSize),
                    durationSec = video.duration,
                    width = video.width,
                    height = video.height,
                    thumbnailFileId = thumb?.file?.id,
                    thumbnailWidth = thumb?.width ?: 0,
                    thumbnailHeight = thumb?.height ?: 0,
                    caption = content.caption?.text.orEmpty(),
                    dateEpochSec = dateEpochSec
                )
            }
            is TdApi.MessageAudio -> {
                val audio = content.audio ?: return null
                val file = audio.audio ?: return null
                TelegramCatalogMediaMessage(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = file.id,
                    uniqueFileId = file.remote?.uniqueId.orEmpty(),
                    fileName = audio.fileName.orEmpty().ifBlank {
                        audio.title.orEmpty().ifBlank { "audio_${messageId}.m4a" }
                    },
                    mimeType = audio.mimeType,
                    fileSizeBytes = maxOf(file.size, file.expectedSize),
                    durationSec = audio.duration,
                    caption = content.caption?.text.orEmpty(),
                    dateEpochSec = dateEpochSec
                )
            }
            is TdApi.MessageDocument -> {
                val doc = content.document ?: return null
                val file = doc.document ?: return null
                val caption = content.caption?.text.orEmpty()
                if (!looksLikeSplitMediaDocument(doc.fileName, doc.mimeType, caption)) {
                    return null
                }
                val thumb = doc.thumbnail?.takeIf { it.file != null }
                TelegramCatalogMediaMessage(
                    chatId = chatId,
                    messageId = messageId,
                    fileId = file.id,
                    uniqueFileId = file.remote?.uniqueId.orEmpty(),
                    fileName = doc.fileName.orEmpty().ifBlank { "media_${messageId}" },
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

    private companion object {
        const val MULTIBOX_FOLDER_NAME = "Multibox"
    }
}
