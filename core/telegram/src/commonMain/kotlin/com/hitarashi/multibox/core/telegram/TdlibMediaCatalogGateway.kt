package com.hitarashi.multibox.core.telegram

import co.touchlab.kermit.Logger
import com.hitarashi.multibox.core.model.telegram.BotHandshakeConfigParser
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.ParsedBotConnectReply
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramAudioScanResult
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogAudioMessage
import com.hitarashi.multibox.core.model.telegram.TelegramCatalogMediaMessage
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelMutation
import com.hitarashi.multibox.core.model.telegram.TelegramChatSummary
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamState
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.core.model.telegram.TelegramMediaScanResult
import com.hitarashi.multibox.core.model.telegram.TelegramProfileAudioGateway
import com.hitarashi.multibox.utils.platformIoDispatcher
import dev.g000sha256.tdl.dto.ChatFolder
import dev.g000sha256.tdl.dto.ChatFolderIcon
import dev.g000sha256.tdl.dto.ChatFolderName
import dev.g000sha256.tdl.dto.ChatList
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatNotificationSettings
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.File
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.InputAudio
import dev.g000sha256.tdl.dto.InputFileId
import dev.g000sha256.tdl.dto.InputMessageText
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.SearchMessagesFilterDocument
import dev.g000sha256.tdl.dto.UpdateDeleteMessages
import dev.g000sha256.tdl.dto.UpdateFile
import dev.g000sha256.tdl.dto.UpdateMessageContent
import dev.g000sha256.tdl.dto.UpdateNewMessage
import dev.g000sha256.tdl.dto.User
import dev.g000sha256.tdl.dto.UserTypeBot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

@OptIn(ExperimentalTime::class)
class TdlibMediaCatalogGateway(
    private val authGateway: TdlibAuthGateway
) : TelegramBotGateway,
    TelegramChannelFeedGateway,
    TelegramFileStreamGateway,
    TelegramProfileAudioGateway {

    private val logger = Logger.withTag("TdlibMediaCatalog")

    override val incomingNewMessages: Flow<TelegramIncomingChannelMessage> = authGateway.updates
        .filterIsInstance<UpdateNewMessage>()
        .mapNotNull { update ->
            val msg = update.message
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
                is UpdateDeleteMessages -> {
                    if (!update.isPermanent || update.fromCache) return@mapNotNull null
                    val ids = update.messageIds.toList()
                    if (ids.isEmpty()) return@mapNotNull null
                    TelegramChannelMutation.Deleted(chatId = update.chatId, messageIds = ids)
                }
                is UpdateMessageContent -> {
                    val nowEpoch = Clock.System.now().epochSeconds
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
        .filterIsInstance<UpdateFile>()
        .mapNotNull { update -> update.file.toStreamState() }

    override suspend fun listChats(limit: Int): Result<List<TelegramChatSummary>> =
        withContext(platformIoDispatcher) {
            runCatching {
                val safeLimit = limit.coerceIn(1, 200)
                warmMainChatList(safeLimit)
                val chats = authGateway.sendTdl { getChats(ChatListMain(), safeLimit) }
                chats.chatIds.toList().mapNotNull { chatId ->
                    runCatching {
                        val chat = authGateway.sendTdl { getChat(chatId) }
                        val isChannel = (chat.type as? ChatTypeSupergroup)?.isChannel == true
                        TelegramChatSummary(
                            chatId = chat.id,
                            title = chat.title.ifBlank { "Chat $chatId" },
                            isChannel = isChannel
                        )
                    }.onFailure { err ->
                        logger.w(err) { "Skipping unreadable TDLib chat $chatId" }
                    }.getOrNull()
                }
            }
        }

    override suspend fun listKnownBots(limit: Int): Result<List<TelegramBotSummary>> =
        withContext(platformIoDispatcher) {
            runCatching {
                val safeLimit = limit.coerceIn(1, 500)
                val mainIds = loadChatIdsAcrossBatches(ChatListMain(), safeLimit, allowEmptyOnFailure = false)
                val archiveIds = loadChatIdsAcrossBatches(ChatListArchive(), safeLimit, allowEmptyOnFailure = true)
                val allChatIds = (mainIds + archiveIds).distinct()
                allChatIds.mapNotNull { chatId ->
                    runCatching {
                        val chat = authGateway.sendTdl { getChat(chatId) }
                        val privateChat = chat.type as? ChatTypePrivate ?: return@mapNotNull null
                        val user = authGateway.sendTdl { getUser(privateChat.userId) }
                        if (user.type !is UserTypeBot) return@mapNotNull null
                        user.toBotSummary(chatId = chat.id, fallbackTitle = chat.title)
                    }.getOrNull()
                }.distinctBy { it.botUserId }
            }
        }

    override suspend fun searchBotByUsername(username: String): Result<TelegramBotSummary> =
        withContext(platformIoDispatcher) {
            runCatching {
                val normalized = username.trim().removePrefix("@")
                require(normalized.isNotBlank()) { "Enter a bot @username." }

                val chat = authGateway.sendTdl { searchPublicChat(normalized) }
                val privateChat = chat.type as? ChatTypePrivate
                    ?: throw IllegalArgumentException("@$normalized is not a Telegram bot.")
                val user = authGateway.sendTdl { getUser(privateChat.userId) }
                if (user.type !is UserTypeBot) {
                    throw IllegalArgumentException("@$normalized is a user account, not a bot.")
                }
                user.toBotSummary(chatId = chat.id, fallbackTitle = chat.title)
            }
        }

    override suspend fun connectBot(bot: TelegramBotSummary): Result<BotHandshakeOutcome> =
        withContext(platformIoDispatcher) {
            runCatching {
                val botChat = authGateway.sendTdl { createPrivateChat(bot.botUserId, false) }
                val sentMsg = authGateway.sendTdl {
                    sendMessage(
                        chatId = botChat.id,
                        topicId = null,
                        replyTo = null,
                        options = null,
                        replyMarkup = null,
                        inputMessageContent = InputMessageText(
                            text = FormattedText("/connect", emptyArray()),
                            linkPreviewOptions = null,
                            clearDraft = false
                        )
                    )
                }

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
                    delay(1_200L)
                }

                runCatching {
                    authGateway.sendTdl { deleteMessages(botChat.id, longArrayOf(sentMsg.id, replyMsgId), true) }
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
                    folderWarning = folderResult.exceptionOrNull()?.message
                )
            }
        }

    override suspend fun scanChatAudio(
        chatId: Long,
        afterMessageId: Long?,
        maxMessages: Int
    ): Result<TelegramAudioScanResult> = scanChatAudioPage(
        chatId = chatId,
        beforeMessageId = null,
        afterMessageId = afterMessageId,
        maxMessages = maxMessages
    )

    override suspend fun scanChatAudioPage(
        chatId: Long,
        beforeMessageId: Long?,
        afterMessageId: Long?,
        maxMessages: Int
    ): Result<TelegramAudioScanResult> =
        scanChatItems(chatId, afterMessageId, maxMessages, beforeMessageId, ::extractAudioMessage)
            .map { (messages, reachedHistoryEnd, oldestSeenMessageId) ->
                TelegramAudioScanResult(
                    messages = messages,
                    reachedHistoryEnd = reachedHistoryEnd,
                    oldestScannedMessageId = oldestSeenMessageId
                )
            }

    override suspend fun scanChatMedia(
        chatId: Long,
        afterMessageId: Long?,
        maxMessages: Int
    ): Result<TelegramMediaScanResult> = scanChatMediaPage(
        chatId = chatId,
        beforeMessageId = null,
        afterMessageId = afterMessageId,
        maxMessages = maxMessages
    )

    override suspend fun scanChatMediaPage(
        chatId: Long,
        beforeMessageId: Long?,
        afterMessageId: Long?,
        maxMessages: Int
    ): Result<TelegramMediaScanResult> = withContext(platformIoDispatcher) {
        val opened = if (afterMessageId == null) {
            runCatching { authGateway.sendTdl { openChat(chatId) } }.isSuccess
        } else {
            false
        }
        try {
            val freshDocs = if (afterMessageId == null && beforeMessageId == null) {
                fetchFreshDocumentMessages(chatId, maxMessages)
            } else {
                emptyMap()
            }
            val rawResult = scanChatItems(chatId, afterMessageId, maxMessages, beforeMessageId) { _, msg -> msg }
            rawResult.map { (rawMsgs, reachedHistoryEnd, oldestSeenMessageId) ->
                if (rawMsgs.isEmpty()) {
                    TelegramMediaScanResult(
                        messages = emptyList(),
                        reachedHistoryEnd = reachedHistoryEnd,
                        oldestScannedMessageId = oldestSeenMessageId
                    )
                } else {
                    val idsNeedingFresh = rawMsgs.mapNotNull { raw ->
                        if (raw.id in freshDocs) null else raw.id
                    }
                    val freshById = HashMap<Long, Message>(rawMsgs.size).apply {
                        putAll(freshDocs)
                    }
                    idsNeedingFresh.chunked(100).forEach { idChunk ->
                        runCatching {
                            authGateway.sendTdl { getMessages(chatId, idChunk.toLongArray()) }
                        }.getOrNull()?.messages?.filterNotNull().orEmpty().forEach { freshMsg ->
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
        } finally {
            if (opened) {
                runCatching { authGateway.sendTdl { closeChat(chatId) } }
            }
        }
    }

    private suspend fun fetchFreshDocumentMessages(
        chatId: Long,
        maxMessages: Int
    ): Map<Long, Message> {
        val fresh = HashMap<Long, Message>()
        var fromMessageId = 0L
        var remaining = maxMessages.coerceAtLeast(1)
        while (remaining > 0) {
            val pageLimit = minOf(remaining, 100)
            val found = runCatching {
                authGateway.sendTdl {
                    searchChatMessages(
                        chatId = chatId,
                        topicId = null,
                        query = "",
                        senderId = null,
                        fromMessageId = fromMessageId,
                        offset = 0,
                        limit = pageLimit,
                        filter = SearchMessagesFilterDocument()
                    )
                }
            }.getOrNull() ?: break
            val msgs = found.messages
            if (msgs.isEmpty()) break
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

    private suspend fun <T> scanChatItems(
        chatId: Long,
        afterMessageId: Long?,
        maxMessages: Int,
        beforeMessageId: Long? = null,
        extractor: (Long, Message) -> T?
    ): Result<HistoryScanPageResult<T>> = withContext(platformIoDispatcher) {
        runCatching {
            val collected = mutableListOf<T>()
            val seenIds = HashSet<Long>().apply {
                if (beforeMessageId != null) add(beforeMessageId)
            }
            var fromMessageId = beforeMessageId ?: 0L
            var remaining = maxMessages.coerceAtLeast(1)
            var reachedBoundary = false
            var oldestSeenMessageId: Long? = null

            while (remaining > 0) {
                val pageLimit = minOf(remaining, 100)
                val page = authGateway.sendTdl {
                    getChatHistory(chatId, fromMessageId, 0, pageLimit, false)
                }
                val msgs = page.messages.filterNotNull()
                if (msgs.isEmpty()) {
                    reachedBoundary = true
                    break
                }

                var newlySeen = 0
                for (msg in msgs) {
                    oldestSeenMessageId = oldestSeenMessageId?.let { minOf(it, msg.id) } ?: msg.id
                    if (afterMessageId != null && msg.id <= afterMessageId) {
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

    override suspend fun warmChats(chatIds: List<Long>) {
        withContext(platformIoDispatcher) {
            chatIds.distinct().forEach { chatId ->
                runCatching {
                    authGateway.sendTdl { getChat(chatId) }
                    authGateway.sendTdl { getChatHistory(chatId, 0L, 0, 1, false) }
                }.onFailure { err ->
                    logger.d(err) { "Failed warming chat $chatId" }
                }
            }
        }
    }

    override suspend fun fetchRecentIncomingTexts(chatId: Long, limit: Int): List<Pair<Long, String>> =
        withContext(platformIoDispatcher) {
            runCatching {
                val safeLimit = limit.coerceIn(1, 50)
                val history = authGateway.sendTdl { getChatHistory(chatId, 0L, 0, safeLimit, false) }
                history.messages
                    .asSequence()
                    .filterNotNull()
                    .filter { !it.isOutgoing }
                    .mapNotNull { msg ->
                        val text = extractMessageText(msg)?.trim()?.takeIf { it.isNotEmpty() }
                            ?: return@mapNotNull null
                        msg.id to text
                    }
                    .toList()
            }.getOrDefault(emptyList())
        }

    override suspend fun deleteChatMessages(chatId: Long, messageIds: LongArray): Boolean =
        withContext(platformIoDispatcher) {
            if (messageIds.isEmpty()) return@withContext true
            runCatching {
                authGateway.sendTdl { deleteMessages(chatId, messageIds, true) }
                true
            }.getOrDefault(false)
        }

    override suspend fun ensureLocalFile(
        fileId: Int,
        chatId: Long?,
        messageId: Long?
    ): Result<String> = withContext(platformIoDispatcher) {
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
    ): String? = withContext(platformIoDispatcher) {
        if (fileId > 0) {
            runCatching { downloadSync(fileId) }.getOrNull()?.let { return@withContext it }
        }
        runCatching {
            val msg = runCatching {
                authGateway.sendTdl { getMessage(chatId, messageId) }
            }.getOrElse {
                runCatching { authGateway.sendTdl { getChat(chatId) } }
                authGateway.sendTdl { getMessage(chatId, messageId) }
            }
            val thumbFileId = when (val c = msg.content) {
                is MessageVideo -> c.video.thumbnail?.file?.id
                is MessageDocument -> c.document.thumbnail?.file?.id
                else -> null
            } ?: return@runCatching null
            downloadSync(thumbFileId)
        }.getOrNull()
    }

    override suspend fun resolvePlayableFileId(
        fileId: Int,
        chatId: Long?,
        messageId: Long?
    ): Result<Int> = withContext(platformIoDispatcher) {
        runCatching {
            if (chatId != null && messageId != null) {
                val fromMessage = runCatching {
                    val msg = runCatching {
                        authGateway.sendTdl { getMessage(chatId, messageId) }
                    }.getOrElse {
                        runCatching { authGateway.sendTdl { getChat(chatId) } }
                        authGateway.sendTdl { getMessage(chatId, messageId) }
                    }
                    extractMediaMessage(chatId, msg)?.let { it.fileId to it.fileSizeBytes }
                        ?: extractAudioMessage(chatId, msg)?.let { it.fileId to it.fileSizeBytes }
                }.getOrNull()
                if (fromMessage != null) {
                    logger.d {
                        "Resolved Telegram media message chat=$chatId msg=$messageId -> fileId=${fromMessage.first} (cached=$fileId, size=${fromMessage.second})"
                    }
                    return@runCatching fromMessage.first
                }
            } else if (fileId > 0) {
                val existing = runCatching {
                    authGateway.sendTdl { getFile(fileId) }
                }.getOrNull()
                if (existing != null) return@runCatching existing.id
            }

            throw IllegalStateException(
                "Telegram file $fileId (chat=$chatId, msg=$messageId) has no playable file."
            )
        }
    }

    override suspend fun requestFileStream(
        fileId: Int,
        offset: Long
    ): Result<TelegramFileStreamState> = withContext(platformIoDispatcher) {
        runCatching {
            authGateway.sendTdl {
                downloadFile(
                    fileId = fileId,
                    priority = 32,
                    offset = offset.coerceAtLeast(0L),
                    limit = 0L,
                    synchronous = false
                )
            }.toStreamState()
        }
    }

    override suspend fun cancelFileDownload(fileId: Int): Boolean = withContext(platformIoDispatcher) {
        if (fileId <= 0) return@withContext false
        runCatching {
            authGateway.sendTdl { cancelDownloadFile(fileId, false) }
            true
        }.getOrDefault(false)
    }

    override suspend fun addProfileAudio(fileId: Int): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            require(fileId > 0) { "Invalid Telegram fileId=$fileId for profile audio." }
            val inputAudio = InputAudio(
                audio = InputFileId(fileId),
                albumCoverThumbnail = null,
                duration = 0,
                title = "",
                performer = ""
            )
            authGateway.sendTdl { addProfileAudio(inputAudio) }
            Unit
        }
    }

    override suspend fun removeProfileAudio(fileId: Int): Result<Unit> = withContext(platformIoDispatcher) {
        runCatching {
            require(fileId > 0) { "Invalid Telegram fileId=$fileId for profile audio." }
            authGateway.sendTdl { removeProfileAudio(fileId) }
            Unit
        }
    }

    override suspend fun awaitFileBytes(
        fileId: Int,
        position: Long,
        timeoutMs: Long
    ): Result<TelegramFileStreamState> = withContext(platformIoDispatcher) {
        runCatching {
            val safePos = position.coerceAtLeast(0L)
            var state = requestFileStream(fileId, safePos).getOrThrow()
            if (hasReadableBytes(state, safePos) || isPastEof(state, safePos)) {
                return@runCatching state
            }

            var lastStreamRequestAtMs = Clock.System.now().toEpochMilliseconds()
            var pollsSinceRequest = 0
            val deadlineMs = lastStreamRequestAtMs + timeoutMs.coerceAtLeast(1_000L)
            while (true) {
                val nowMs = Clock.System.now().toEpochMilliseconds()
                if (nowMs >= deadlineMs) break

                val updated = withTimeoutOrNull(180L) {
                    authGateway.updates
                        .filterIsInstance<UpdateFile>()
                        .filter { it.file.id == fileId }
                        .firstOrNull()
                }
                state = updated?.file?.toStreamState()
                    ?: authGateway.sendTdl { getFile(fileId) }.toStreamState()

                if (hasReadableBytes(state, safePos) || isPastEof(state, safePos)) {
                    return@runCatching state
                }

                // TDLib keeps one active download window per fileId; if an adjacent open or prefetch
                // reset downloadOffset away from safePos, re-assert the requested byte offset.
                pollsSinceRequest++
                val afterPollMs = Clock.System.now().toEpochMilliseconds()
                if (!state.isDownloadingCompleted &&
                    state.downloadOffset != safePos &&
                    (pollsSinceRequest >= 5 || afterPollMs - lastStreamRequestAtMs >= 1_000L)
                ) {
                    pollsSinceRequest = 0
                    lastStreamRequestAtMs = afterPollMs
                    requestFileStream(fileId, safePos).getOrNull()?.let { refreshed ->
                        state = refreshed
                        if (hasReadableBytes(state, safePos) || isPastEof(state, safePos)) {
                            return@runCatching state
                        }
                    }
                }
            }
            throw IllegalStateException(
                "Timed out waiting for Telegram file $fileId at byte offset $safePos."
            )
        }
    }

    private fun File.toStreamState(): TelegramFileStreamState = TelegramFileStreamState(
        fileId = id,
        totalSize = if (size > 0L) size else expectedSize,
        localPath = local.path.takeIf { it.isNotBlank() },
        downloadOffset = local.downloadOffset,
        downloadedPrefixSize = local.downloadedPrefixSize,
        isDownloadingCompleted = local.isDownloadingCompleted
    )

    private fun hasReadableBytes(state: TelegramFileStreamState, position: Long): Boolean {
        val path = state.localPath ?: return false
        if (state.availableBytesFrom(position) <= 0L) return false
        return telegramFileExists(path)
    }

    private fun isPastEof(state: TelegramFileStreamState, position: Long): Boolean =
        state.isDownloadingCompleted && state.totalSize > 0L && position >= state.totalSize

    private suspend fun downloadSync(fileId: Int): String? {
        val file = authGateway.sendTdl {
            downloadFile(
                fileId = fileId,
                priority = 32,
                offset = 0L,
                limit = 0L,
                synchronous = true
            )
        }
        val path = file.local.path.takeIf { it.isNotBlank() } ?: return null
        val completed = file.local.isDownloadingCompleted
        return path.takeIf { completed && telegramFileExists(path) }
    }

    private suspend fun warmMainChatList(safeLimit: Int) {
        runCatching {
            authGateway.sendTdl { loadChats(ChatListMain(), safeLimit) }
        }
    }

    private suspend fun loadChatIdsAcrossBatches(
        chatList: ChatList,
        maxChats: Int,
        allowEmptyOnFailure: Boolean
    ): List<Long> {
        var lastCount = -1
        repeat(12) {
            val loaded = runCatching { authGateway.sendTdl { loadChats(chatList, 100) } }
            if (loaded.isFailure) return@repeat
            val current = runCatching {
                authGateway.sendTdl { getChats(chatList, maxChats) }
            }.getOrNull()?.chatIds ?: return emptyList()
            if (current.size >= maxChats || current.size <= lastCount) {
                return current.toList()
            }
            lastCount = current.size
        }
        val chatsResult = runCatching { authGateway.sendTdl { getChats(chatList, maxChats) } }
        val chats = if (allowEmptyOnFailure) {
            chatsResult.getOrNull() ?: return emptyList()
        } else {
            chatsResult.getOrThrow()
        }
        return chats.chatIds.toList()
    }

    private suspend fun awaitBotConnectReply(
        chatId: Long,
        sentMsgId: Long,
        sentMsgDateSec: Int
    ): Triple<Long, String, ParsedBotConnectReply>? {
        val minDate = sentMsgDateSec - 2
        repeat(24) { attempt ->
            val history = runCatching {
                authGateway.sendTdl { getChatHistory(chatId, 0L, 0, 10, false) }
            }.getOrNull()

            val match = history?.messages
                ?.asSequence()
                ?.filterNotNull()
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
            authGateway.sendTdl { joinChatByInviteLink(link) }
            true
        } catch (err: TdlibRequestException) {
            val msg = err.message.orEmpty()
            msg.contains("INVITE_REQUEST_SENT", ignoreCase = true) ||
                msg.contains("USER_ALREADY_PARTICIPANT", ignoreCase = true)
        } catch (err: Exception) {
            logger.w(err) { "Failed joining invite link" }
            false
        }
    }

    private suspend fun muteChannelForever(chatId: Long): Boolean {
        return runCatching {
            runCatching { authGateway.sendTdl { getChat(chatId) } }
            val mutedSettings = ChatNotificationSettings(
                useDefaultMuteFor = false,
                muteFor = Int.MAX_VALUE,
                useDefaultSound = true,
                soundId = 0L,
                useDefaultShowPreview = true,
                showPreview = false,
                useDefaultMuteStories = false,
                muteStories = true,
                useDefaultStorySound = true,
                storySoundId = 0L,
                useDefaultShowStoryPoster = true,
                showStoryPoster = false,
                useDefaultDisablePinnedMessageNotifications = false,
                disablePinnedMessageNotifications = true,
                useDefaultDisableMentionNotifications = false,
                disableMentionNotifications = true
            )
            authGateway.sendTdl { setChatNotificationSettings(chatId, mutedSettings) }
            true
        }.onFailure { err ->
            logger.w(err) { "Unable to mute chat $chatId" }
        }.getOrDefault(false)
    }

    private suspend fun ensureMultiboxChatFolder(channelIds: List<Long>): Result<Unit> = runCatching {
        if (channelIds.isEmpty()) return@runCatching

        channelIds.distinct().forEach { chatId ->
            runCatching { authGateway.sendTdl { getChat(chatId) } }
        }

        val existingInfo = authGateway.chatFolders.value.firstOrNull { info ->
            info.name.text.text.equals(MULTIBOX_FOLDER_NAME, ignoreCase = true)
        }

        if (existingInfo != null) {
            val current = authGateway.sendTdl { getChatFolder(existingInfo.id) }
            val mergedIds = (current.includedChatIds.toList() + channelIds).distinct().toLongArray()
            val updated = ChatFolder(
                name = current.name,
                icon = current.icon,
                colorId = current.colorId,
                isShareable = current.isShareable,
                pinnedChatIds = current.pinnedChatIds,
                includedChatIds = mergedIds,
                excludedChatIds = current.excludedChatIds,
                excludeMuted = current.excludeMuted,
                excludeRead = current.excludeRead,
                excludeArchived = current.excludeArchived,
                includeContacts = current.includeContacts,
                includeNonContacts = current.includeNonContacts,
                includeBots = current.includeBots,
                includeGroups = current.includeGroups,
                includeChannels = current.includeChannels
            )
            authGateway.sendTdl { editChatFolder(existingInfo.id, updated) }
            logger.i { "Updated Multibox folder (id=${existingInfo.id}) with ${mergedIds.size} chats" }
        } else {
            val folder = ChatFolder(
                name = ChatFolderName(FormattedText(MULTIBOX_FOLDER_NAME, emptyArray()), false),
                icon = ChatFolderIcon(""),
                colorId = -1,
                isShareable = false,
                pinnedChatIds = LongArray(0),
                includedChatIds = channelIds.distinct().toLongArray(),
                excludedChatIds = LongArray(0),
                excludeMuted = false,
                excludeRead = false,
                excludeArchived = false,
                includeContacts = false,
                includeNonContacts = false,
                includeBots = false,
                includeGroups = false,
                includeChannels = false
            )
            val created = authGateway.sendTdl { createChatFolder(folder) }
            logger.i { "Created Multibox folder (id=${created.id}) with ${channelIds.distinct().size} chats" }
        }
    }.onFailure { err ->
        logger.w(err) { "ensureMultiboxChatFolder failed for ${channelIds.distinct().size} chats" }
    }

    private fun User.toBotSummary(chatId: Long?, fallbackTitle: String): TelegramBotSummary {
        val uname = usernames?.editableUsername?.takeIf { it.isNotBlank() }
            ?: usernames?.activeUsernames?.firstOrNull { it.isNotBlank() }
        val displayTitle = listOfNotNull(
            firstName.takeIf { it.isNotBlank() },
            lastName.takeIf { it.isNotBlank() }
        ).joinToString(" ").ifBlank { fallbackTitle.ifBlank { uname ?: "Bot $id" } }
        return TelegramBotSummary(
            botUserId = id,
            chatId = chatId,
            title = displayTitle,
            username = uname
        )
    }

    private companion object {
        const val MULTIBOX_FOLDER_NAME = "Multibox"
    }
}
