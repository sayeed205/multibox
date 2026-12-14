package com.hitarashi.multibox.core.telegram

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.Audio
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatFolderInfo
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatType
import dev.g000sha256.tdl.dto.ChatTypePrivate
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.Chats
import dev.g000sha256.tdl.dto.Document
import dev.g000sha256.tdl.dto.File as TdFile
import dev.g000sha256.tdl.dto.FormattedText
import dev.g000sha256.tdl.dto.FoundChatMessages
import dev.g000sha256.tdl.dto.LocalFile
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.Messages
import dev.g000sha256.tdl.dto.Ok
import dev.g000sha256.tdl.dto.RemoteFile
import dev.g000sha256.tdl.dto.Update
import dev.g000sha256.tdl.dto.UpdateNewMessage
import dev.g000sha256.tdl.dto.User
import dev.g000sha256.tdl.dto.UserType
import dev.g000sha256.tdl.dto.UserTypeBot
import dev.g000sha256.tdl.dto.UserTypeRegular
import dev.g000sha256.tdl.dto.Usernames
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class TdlibMediaCatalogGatewayTest {

    private class TestEnv {
        val updatesFlow = MutableSharedFlow<Update>(extraBufferCapacity = 16)
        val chatFoldersFlow = MutableStateFlow<List<ChatFolderInfo>>(emptyList())
        val currentUserFlow = MutableStateFlow<TelegramSessionUser?>(
            TelegramSessionUser(42L, "Test", "User", "test_user", "+1555")
        )
        val client: TdlClient = mockk(relaxed = true)
        val credentialStore: TelegramCredentialStore = mockk(relaxed = true)
        val authGateway: TdlibAuthGateway = spyk(
            TdlibAuthGateway(
                platformConfig = TelegramPlatformConfig(
                    preferencesFilePath = "/tmp/tg-prefs.preferences_pb",
                    tdlibDatabaseDirectory = "/tmp/tg-db",
                    tdlibFilesDirectory = "/tmp/tg-files",
                    deviceModel = "Test",
                    systemVersion = "1.0"
                ),
                appScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
                credentialStore = credentialStore,
                clientFactory = { client }
            ).apply { attachClientForTesting(client) }
        ) {
            every { updates } returns updatesFlow
            every { chatFolders } returns chatFoldersFlow
            every { currentUser } returns currentUserFlow
        }
        val gateway = TdlibMediaCatalogGateway(authGateway)
    }

    private fun <T> tdlSuccess(value: T): TdlResult<T> = mockk<TdlResult.Success<T>> {
        every { result } returns value
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> tdlFailure(code: Int, message: String): TdlResult<T> = mockk<TdlResult.Failure> {
        every { this@mockk.code } returns code
        every { this@mockk.message } returns message
    } as TdlResult<T>

    private fun makeRemoteFile(
        id: Int,
        uniqueId: String,
        size: Long = 1024L,
        expected: Long = 2048L,
        local: LocalFile = makeLocalFile()
    ): TdFile = TdFile(
        id = id,
        size = size,
        expectedSize = expected,
        local = local,
        remote = RemoteFile(
            id = "r_$id",
            uniqueId = uniqueId,
            isUploadingActive = false,
            isUploadingCompleted = true,
            uploadedSize = size
        )
    )

    private fun makeLocalFile(
        path: String = "",
        isDownloadingActive: Boolean = false,
        isDownloadingCompleted: Boolean = false,
        downloadOffset: Long = 0L,
        downloadedPrefixSize: Long = 0L,
        downloadedSize: Long = 0L
    ): LocalFile = LocalFile(
        path = path,
        canBeDownloaded = true,
        canBeDeleted = false,
        isDownloadingActive = isDownloadingActive,
        isDownloadingCompleted = isDownloadingCompleted,
        downloadOffset = downloadOffset,
        downloadedPrefixSize = downloadedPrefixSize,
        downloadedSize = downloadedSize
    )

    private fun makeAudio(
        duration: Int = 0,
        title: String = "",
        performer: String = "",
        fileName: String = "",
        mimeType: String = "",
        file: TdFile = makeRemoteFile(id = 1, uniqueId = "u1")
    ): Audio = Audio(
        duration = duration,
        title = title,
        performer = performer,
        fileName = fileName,
        mimeType = mimeType,
        albumCoverMinithumbnail = null,
        albumCoverThumbnail = null,
        externalAlbumCovers = emptyArray(),
        audio = file
    )

    private fun makeDocument(
        fileName: String = "",
        mimeType: String = "",
        file: TdFile = makeRemoteFile(id = 2, uniqueId = "u2")
    ): Document = Document(
        fileName = fileName,
        mimeType = mimeType,
        minithumbnail = null,
        thumbnail = null,
        document = file
    )

    private fun makeMessage(
        id: Long,
        chatId: Long = -1001L,
        date: Int = 1_700_000_000,
        isOutgoing: Boolean = false,
        isChannelPost: Boolean = false,
        content: MessageContent
    ): Message = mockk(relaxed = true) {
        every { this@mockk.id } returns id
        every { this@mockk.chatId } returns chatId
        every { this@mockk.date } returns date
        every { this@mockk.isOutgoing } returns isOutgoing
        every { this@mockk.isChannelPost } returns isChannelPost
        every { this@mockk.content } returns content
    }

    private fun makeChat(
        id: Long,
        title: String = "",
        type: ChatType = ChatTypePrivate(id)
    ): Chat = mockk(relaxed = true) {
        every { this@mockk.id } returns id
        every { this@mockk.title } returns title
        every { this@mockk.type } returns type
    }

    private fun makeUser(
        id: Long,
        firstName: String = "",
        lastName: String = "",
        editableUsername: String = "",
        type: UserType = UserTypeRegular()
    ): User = mockk(relaxed = true) {
        every { this@mockk.id } returns id
        every { this@mockk.firstName } returns firstName
        every { this@mockk.lastName } returns lastName
        every { this@mockk.type } returns type
        every { this@mockk.usernames } returns Usernames(
            activeUsernames = if (editableUsername.isBlank()) emptyArray() else arrayOf(editableUsername),
            disabledUsernames = emptyArray(),
            editableUsername = editableUsername,
            collectibleUsernames = emptyArray(),
            secondaryUsername = ""
        )
    }

    private fun botUserType(): UserTypeBot = mockk(relaxed = true)

    @Test
    fun `listChats loads chats, distinguishes channels, skips single-chat failure, and clamps limit`() = runTest {
        val env = TestEnv()
        coEvery { env.client.loadChats(any(), any()) } returns tdlFailure(404, "EOF")
        coEvery { env.client.getChats(any(), any()) } returns tdlSuccess(Chats(3, longArrayOf(10L, 20L, 30L)))
        coEvery { env.client.getChat(10L) } returns tdlSuccess(
            makeChat(id = 10L, title = "Hi-Res Channel", type = ChatTypeSupergroup(100L, true))
        )
        coEvery { env.client.getChat(20L) } returns tdlSuccess(
            makeChat(id = 20L, title = "", type = ChatTypeSupergroup(200L, false))
        )
        coEvery { env.client.getChat(30L) } returns tdlFailure(400, "missing")

        val result = env.gateway.listChats(limit = 500)

        assertThat(result.isSuccess).isTrue()
        val chats = result.getOrThrow()
        assertThat(chats).hasSize(2)
        assertThat(chats[0].chatId).isEqualTo(10L)
        assertThat(chats[0].title).isEqualTo("Hi-Res Channel")
        assertThat(chats[0].isChannel).isTrue()
        assertThat(chats[1].chatId).isEqualTo(20L)
        assertThat(chats[1].title).isEqualTo("Chat 20")
        assertThat(chats[1].isChannel).isFalse()

        coVerify {
            env.client.getChats(any<ChatListMain>(), 200)
        }
    }

    @Test
    fun `listChats propagates failure when GetChats fails`() = runTest {
        val env = TestEnv()
        coEvery { env.client.loadChats(any(), any()) } returns tdlSuccess(Ok())
        coEvery { env.client.getChats(any(), any()) } returns tdlFailure(400, "Not ready")

        val result = env.gateway.listChats(10)

        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `scanChatAudioMessages extracts audio, skips non-audio documents and nulls`() = runTest {
        val env = TestEnv()
        val audioFile = makeRemoteFile(id = 1, uniqueId = "u1", size = 3000L, expected = 2000L)
        val audioMsg = makeMessage(
            id = 101L,
            date = 1_700_000_000,
            content = MessageAudio(
                audio = makeAudio(
                    duration = 210,
                    title = "Fallback Title",
                    fileName = "",
                    mimeType = "audio/mp4",
                    file = audioFile
                ),
                caption = FormattedText("""{"codec":"alac","track_id":"555"}""", emptyArray())
            )
        )
        val docAudioByCaption = makeMessage(
            id = 100L,
            date = 1_700_000_001,
            content = MessageDocument(
                document = makeDocument(
                    fileName = "unknown.bin",
                    mimeType = "application/octet-stream",
                    file = makeRemoteFile(id = 2, uniqueId = "u2")
                ),
                caption = FormattedText("""{"codec":"ec-3","track_id":"555"}""", emptyArray())
            )
        )
        val nonAudioDoc = makeMessage(
            id = 98L,
            date = 1_700_000_003,
            content = MessageDocument(
                document = makeDocument(
                    fileName = "readme.txt",
                    mimeType = "text/plain",
                    file = makeRemoteFile(id = 4, uniqueId = "u4")
                ),
                caption = FormattedText("", emptyArray())
            )
        )
        val textMsg = makeMessage(
            id = 97L,
            content = MessageText(FormattedText("", emptyArray()), null, null)
        )

        coEvery {
            env.client.getChatHistory(-1001L, 0L, 0, any(), false)
        } returns tdlSuccess(Messages(4, arrayOf(audioMsg, docAudioByCaption, nonAudioDoc, textMsg)))
        coEvery {
            env.client.getChatHistory(-1001L, 97L, 0, any(), false)
        } returns tdlSuccess(Messages(0, emptyArray()))

        val result = env.gateway.scanChatAudio(chatId = -1001L, maxMessages = 10)

        assertThat(result.isSuccess).isTrue()
        val list = result.getOrThrow().messages
        assertThat(list).hasSize(2)
        assertThat(list[0].fileName).isEqualTo("Fallback Title")
        assertThat(list[0].fileSizeBytes).isEqualTo(3000L)
        assertThat(list[0].durationSec).isEqualTo(210)
        assertThat(list[1].fileName).isEqualTo("unknown.bin")
        assertThat(list[1].fileSizeBytes).isEqualTo(2048L)
    }

    @Test
    fun `scanChatAudioMessages paginates across full pages and recognizes audio extensions and mimes`() = runTest {
        val env = TestEnv()
        val page1Msgs = Array(100) { idx ->
            makeMessage(
                id = (1000 - idx).toLong(),
                date = 1_700_000_000 + idx,
                content = MessageDocument(
                    document = makeDocument(
                        fileName = if (idx % 2 == 0) "track_$idx.ec3" else "",
                        mimeType = if (idx % 2 == 0) "" else "audio/eac3",
                        file = makeRemoteFile(id = idx + 1, uniqueId = "u_$idx")
                    ),
                    caption = FormattedText("caption", emptyArray())
                )
            )
        }
        val page2Msg = makeMessage(
            id = 50L,
            date = 1_700_001_000,
            content = MessageDocument(
                document = makeDocument(
                    fileName = "bonus.m4a",
                    mimeType = "application/octet-stream",
                    file = makeRemoteFile(id = 500, uniqueId = "u500")
                ),
                caption = FormattedText("", emptyArray())
            )
        )

        coEvery { env.client.getChatHistory(-1001L, 0L, 0, any(), false) } returns tdlSuccess(Messages(100, Array<Message?>(page1Msgs.size) { page1Msgs[it] }))
        coEvery { env.client.getChatHistory(-1001L, 901L, 0, any(), false) } returns tdlSuccess(Messages(1, arrayOf(page2Msg)))
        coEvery { env.client.getChatHistory(-1001L, 50L, 0, any(), false) } returns tdlSuccess(Messages(0, emptyArray()))

        val result = env.gateway.scanChatAudio(chatId = -1001L, maxMessages = 150)

        assertThat(result.isSuccess).isTrue()
        val messages = result.getOrThrow().messages
        assertThat(messages).hasSize(101)
        assertThat(messages[1].fileName).isEqualTo("track_999")
        assertThat(messages.last().fileName).isEqualTo("bonus.m4a")
    }

    @Test
    fun `listKnownBots filters private bot accounts and searchBotByUsername rejects non-bot chats`() = runTest {
        val env = TestEnv()
        coEvery { env.client.loadChats(any(), any()) } returns tdlSuccess(Ok())
        coEvery { env.client.getChats(any<ChatListMain>(), any()) } returns tdlSuccess(Chats(2, longArrayOf(100L, 200L)))
        coEvery { env.client.getChats(any<ChatListArchive>(), any()) } returns tdlSuccess(Chats(0, longArrayOf()))
        coEvery { env.client.getChat(100L) } returns tdlSuccess(makeChat(100L, "Multibox Bot", ChatTypePrivate(100L)))
        coEvery { env.client.getChat(200L) } returns tdlSuccess(makeChat(200L, "Human", ChatTypePrivate(200L)))
        coEvery { env.client.getUser(100L) } returns tdlSuccess(
            makeUser(100L, firstName = "Multibox", lastName = "Bot", editableUsername = "multibox_bot", type = botUserType())
        )
        coEvery { env.client.getUser(200L) } returns tdlSuccess(
            makeUser(200L, firstName = "Human", type = UserTypeRegular())
        )

        val bots = env.gateway.listKnownBots().getOrThrow()
        assertThat(bots).containsExactly(
            TelegramBotSummary(100L, 100L, "Multibox Bot", "multibox_bot")
        )

        coEvery { env.client.searchPublicChat("multibox_bot") } returns tdlSuccess(
            makeChat(100L, "Multibox Bot", ChatTypePrivate(100L))
        )
        assertThat(env.gateway.searchBotByUsername("@multibox_bot").getOrThrow().botUserId).isEqualTo(100L)

        coEvery { env.client.searchPublicChat("human") } returns tdlSuccess(
            makeChat(200L, "Human", ChatTypePrivate(200L))
        )
        assertThat(env.gateway.searchBotByUsername("@human").isFailure).isTrue()
    }

    @Test
    fun `listKnownBots paginates LoadChats and includes bots from Archive chat list`() = runTest {
        val env = TestEnv()
        coEvery { env.client.loadChats(match { it is ChatListMain }, any()) } returnsMany listOf(
            tdlSuccess(Ok()),
            tdlSuccess(Ok())
        )
        coEvery { env.client.getChats(match { it is ChatListMain }, any()) } returnsMany listOf(
            tdlSuccess(Chats(1, longArrayOf(100L))),
            tdlSuccess(Chats(2, longArrayOf(100L, 101L))),
            tdlSuccess(Chats(2, longArrayOf(100L, 101L)))
        )
        coEvery { env.client.loadChats(match { it is ChatListArchive }, any()) } returns tdlSuccess(Ok())
        coEvery { env.client.getChats(match { it is ChatListArchive }, any()) } returns tdlSuccess(Chats(1, longArrayOf(300L)))

        coEvery { env.client.getChat(100L) } returns tdlSuccess(makeChat(100L, "Main Bot 1", ChatTypePrivate(100L)))
        coEvery { env.client.getChat(101L) } returns tdlSuccess(makeChat(101L, "Main Bot 2", ChatTypePrivate(101L)))
        coEvery { env.client.getChat(300L) } returns tdlSuccess(makeChat(300L, "Archived Bot", ChatTypePrivate(300L)))
        coEvery { env.client.getUser(100L) } returns tdlSuccess(makeUser(100L, firstName = "Main One", type = botUserType()))
        coEvery { env.client.getUser(101L) } returns tdlSuccess(makeUser(101L, firstName = "Main Two", type = botUserType()))
        coEvery { env.client.getUser(300L) } returns tdlSuccess(makeUser(300L, firstName = "Archive Bot", type = botUserType()))

        val bots = env.gateway.listKnownBots().getOrThrow()

        assertThat(bots.map { it.botUserId }).containsExactly(100L, 101L, 300L).inOrder()
    }

    @Test
    fun `connectBot automates send, join, delete, mute, and Multibox folder creation`() = runTest {
        val env = TestEnv()
        val bot = TelegramBotSummary(botUserId = 100L, chatId = 100L, title = "Multibox", username = "multibox_bot")

        coEvery { env.client.createPrivateChat(100L, false) } returns tdlSuccess(makeChat(100L, "Multibox"))
        coEvery {
            env.client.sendMessage(100L, null, null, null, null, any())
        } returns tdlSuccess(
            makeMessage(id = 10L, chatId = 100L, date = 1_700_000_000, isOutgoing = true, content = MessageText(FormattedText("/connect", emptyArray()), null, null))
        )
        val botReply = makeMessage(
            id = 11L,
            chatId = 100L,
            date = 1_700_000_001,
            isOutgoing = false,
            content = MessageText(
                FormattedText(
                    """
                        Join: https://t.me/+Req123
                        MULTIBOX_CONFIG:{"channels":[{"id":-100111,"purpose":"music","title":"ALAC"}]}
                    """.trimIndent(),
                    emptyArray()
                ),
                null,
                null
            )
        )
        coEvery { env.client.getChatHistory(100L, any(), any(), any(), false) } returns tdlSuccess(Messages(1, arrayOf(botReply)))
        coEvery { env.client.joinChatByInviteLink("https://t.me/+Req123") } returns tdlFailure(400, "INVITE_REQUEST_SENT")
        coEvery { env.client.deleteMessages(100L, any(), any()) } returns tdlSuccess(Ok())
        coEvery { env.client.getChat(-100111L) } returns tdlSuccess(makeChat(-100111L, "ALAC"))
        coEvery { env.client.setChatNotificationSettings(-100111L, any()) } returns tdlSuccess(Ok())
        coEvery { env.client.createChatFolder(any()) } returns tdlSuccess(mockk(relaxed = true))

        val outcome = env.gateway.connectBot(bot).getOrThrow() as BotHandshakeOutcome.Connected

        assertThat(outcome.channels).containsExactly(
            TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "ALAC")
        )
        assertThat(outcome.joinedCount).isEqualTo(1)
        assertThat(outcome.mutedCount).isEqualTo(1)
        assertThat(outcome.folderUpdated).isTrue()

        coVerify {
            env.client.deleteMessages(100L, match { it.contentEquals(longArrayOf(10L, 11L)) }, true)
            env.client.setChatNotificationSettings(-100111L, match { it.muteFor == Int.MAX_VALUE })
            env.client.createChatFolder(match { it.includedChatIds.contentEquals(longArrayOf(-100111L, 100L)) })
        }
    }

    @Test
    fun `incomingNewMessages emits self channel posts and falls back cleanly on JSON captions`() = runTest {
        val env = TestEnv()
        var emitted: TelegramIncomingChannelMessage? = null
        val job = launch { emitted = env.gateway.incomingNewMessages.first() }
        testScheduler.advanceUntilIdle()

        // Outgoing non-channel DM must remain ignored
        env.updatesFlow.emit(
            UpdateNewMessage(
                makeMessage(
                    id = 1L,
                    chatId = 100L,
                    isOutgoing = true,
                    isChannelPost = false,
                    content = MessageText(FormattedText("/connect", emptyArray()), null, null)
                )
            )
        )
        // Admin's own channel upload (isOutgoing = true AND isChannelPost = true) with blank tags & JSON caption MUST emit
        env.updatesFlow.emit(
            UpdateNewMessage(
                makeMessage(
                    id = 99L,
                    chatId = -100111L,
                    isOutgoing = true,
                    isChannelPost = true,
                    content = MessageAudio(
                        audio = makeAudio(fileName = ""),
                        caption = FormattedText("""{"codec":"alac","track_id":"555"}""", emptyArray())
                    )
                )
            )
        )
        testScheduler.advanceUntilIdle()
        job.cancel()

        assertThat(emitted).isNotNull()
        assertThat(emitted?.chatId).isEqualTo(-100111L)
        assertThat(emitted?.messageId).isEqualTo(99L)
        assertThat(emitted?.previewText).isEqualTo("New audio track added")
    }

    @Test
    fun `ensureLocalFile downloads via fileId or refreshes stale fileId using GetMessage`() = runTest {
        val tempFile = File.createTempFile("tg_audio_test", ".m4a").apply { deleteOnExit() }
        val env = TestEnv()
        coEvery { env.client.getMessage(-100L, 7L) } returns tdlSuccess(
            makeMessage(
                id = 7L,
                chatId = -100L,
                content = MessageAudio(
                    audio = makeAudio(file = makeRemoteFile(id = 77, uniqueId = "u77")),
                    caption = FormattedText("", emptyArray())
                )
            )
        )
        coEvery { env.client.downloadFile(77, any(), any(), any(), true) } returns tdlSuccess(
            makeRemoteFile(
                id = 77,
                uniqueId = "u77",
                local = makeLocalFile(path = tempFile.absolutePath, isDownloadingCompleted = true)
            )
        )

        val resolved = env.gateway.ensureLocalFile(fileId = 10, chatId = -100L, messageId = 7L)

        assertThat(resolved.getOrNull()).isEqualTo(tempFile.absolutePath)
    }

    @Test
    fun `awaitFileBytes returns partial prefix range before full file download finishes`() = runTest {
        val tempFile = File.createTempFile("tg_partial_test", ".m4a").apply {
            writeBytes(ByteArray(4096) { 7 })
            deleteOnExit()
        }
        val env = TestEnv()
        coEvery {
            env.client.downloadFile(55, any(), 1024L, any(), false)
        } returns tdlSuccess(
            makeRemoteFile(
                id = 55,
                uniqueId = "u55",
                size = 1_000_000L,
                expected = 1_000_000L,
                local = makeLocalFile(
                    path = tempFile.absolutePath,
                    isDownloadingActive = true,
                    isDownloadingCompleted = false,
                    downloadOffset = 1024L,
                    downloadedPrefixSize = 2048L
                )
            )
        )

        val state = env.gateway.awaitFileBytes(fileId = 55, position = 1024L).getOrThrow()

        assertThat(state.totalSize).isEqualTo(1_000_000L)
        assertThat(state.isDownloadingCompleted).isFalse()
        assertThat(state.availableBytesFrom(1024L)).isEqualTo(2048L)
        assertThat(state.availableBytesFrom(4096L)).isEqualTo(0L)
    }

    @Test
    fun `awaitFileBytes reasserts stream offset if TDLib downloadOffset drifts away`() = runTest {
        val tempFile = File.createTempFile("tg_reassert_test", ".m4a").apply {
            writeBytes(ByteArray(4096) { 3 })
            deleteOnExit()
        }
        val env = TestEnv()
        var downloadOffsetRequests = 0
        coEvery {
            env.client.downloadFile(77, any(), 3000L, any(), false)
        } answers {
            downloadOffsetRequests++
            if (downloadOffsetRequests == 1) {
                tdlSuccess(
                    makeRemoteFile(
                        id = 77,
                        uniqueId = "u77",
                        size = 4096L,
                        expected = 4096L,
                        local = makeLocalFile(
                            path = tempFile.absolutePath,
                            isDownloadingActive = true,
                            isDownloadingCompleted = false,
                            downloadOffset = 0L,
                            downloadedPrefixSize = 512L
                        )
                    )
                )
            } else {
                tdlSuccess(
                    makeRemoteFile(
                        id = 77,
                        uniqueId = "u77",
                        size = 4096L,
                        expected = 4096L,
                        local = makeLocalFile(
                            path = tempFile.absolutePath,
                            isDownloadingActive = true,
                            isDownloadingCompleted = false,
                            downloadOffset = 3000L,
                            downloadedPrefixSize = 1096L
                        )
                    )
                )
            }
        }
        coEvery { env.client.getFile(77) } returns tdlSuccess(
            makeRemoteFile(
                id = 77,
                uniqueId = "u77",
                size = 4096L,
                expected = 4096L,
                local = makeLocalFile(
                    path = tempFile.absolutePath,
                    isDownloadingActive = true,
                    isDownloadingCompleted = false,
                    downloadOffset = 0L,
                    downloadedPrefixSize = 512L
                )
            )
        )

        val state = env.gateway.awaitFileBytes(fileId = 77, position = 3000L, timeoutMs = 5_000L).getOrThrow()

        assertThat(downloadOffsetRequests).isAtLeast(2)
        assertThat(state.availableBytesFrom(3000L)).isEqualTo(1096L)
    }

    @Test
    fun `addProfileAudio and removeProfileAudio dispatch TDLib profile audio calls and validate fileId`() = runTest {
        val env = TestEnv()
        coEvery { env.client.addProfileAudio(any()) } returns tdlSuccess(Ok())
        coEvery { env.client.removeProfileAudio(99) } returns tdlSuccess(Ok())

        assertThat(env.gateway.addProfileAudio(99).isSuccess).isTrue()
        assertThat(env.gateway.removeProfileAudio(99).isSuccess).isTrue()
        assertThat(env.gateway.addProfileAudio(0).isFailure).isTrue()
        assertThat(env.gateway.removeProfileAudio(-1).isFailure).isTrue()

        coVerify(exactly = 1) {
            env.client.addProfileAudio(any())
            env.client.removeProfileAudio(99)
        }
    }

    @Test
    fun `scanChatMediaHistory prefers server-fresh SearchChatMessages document captions over cached GetChatHistory`() = runTest {
        val env = TestEnv()
        val staleMsg = makeMessage(
            id = 200L,
            date = 1_700_000_000,
            content = MessageDocument(
                document = makeDocument("ep01.mks", "application/octet-stream", makeRemoteFile(7, "u7")),
                caption = FormattedText("""{"type":"anime","ids":{"anilist":1},"s":1,"e":1,"kind":"sub","lang":"eng"}""", emptyArray())
            )
        )
        val freshMsg = makeMessage(
            id = 200L,
            date = 1_700_000_000,
            content = MessageDocument(
                document = makeDocument("ep01.mks", "application/octet-stream", makeRemoteFile(7, "u7")),
                caption = FormattedText("""{"type":"anime","ids":{"anilist":1},"s":1,"e":1,"kind":"sub","lang":"eng","subs":["ENG: Full"]}""", emptyArray())
            )
        )
        coEvery { env.client.openChat(-1001L) } returns tdlSuccess(Ok())
        coEvery { env.client.closeChat(-1001L) } returns tdlSuccess(Ok())
        coEvery {
            env.client.searchChatMessages(-1001L, null, any(), null, 0L, 0, any(), any())
        } returns tdlSuccess(FoundChatMessages(1, arrayOf(freshMsg), 0L))
        coEvery {
            env.client.getChatHistory(-1001L, any(), 0, any(), false)
        } returnsMany listOf(
            tdlSuccess(Messages(1, arrayOf(staleMsg))),
            tdlSuccess(Messages(0, emptyArray()))
        )

        val result = env.gateway.scanChatMedia(chatId = -1001L, maxMessages = 50).getOrThrow()

        assertThat(result.messages).hasSize(1)
        assertThat(result.messages.single().caption).contains(""""subs":["ENG: Full"]""")
    }

    @Test
    fun `scanChatMediaHistory continues paging when TDLib returns short non-empty pages`() = runTest {
        val env = TestEnv()
        fun docMsg(idVal: Long) = makeMessage(
            id = idVal,
            date = 1_700_000_000,
            content = MessageDocument(
                document = makeDocument("ep_$idVal.mks", "application/octet-stream", makeRemoteFile(idVal.toInt(), "u$idVal")),
                caption = FormattedText("""{"type":"show","ids":{"tmdb":1396},"s":1,"e":1,"kind":"sub","lang":"eng"}""", emptyArray())
            )
        )
        val msg2 = docMsg(200L)
        val msg1 = docMsg(100L)
        coEvery { env.client.openChat(-1001L) } returns tdlSuccess(Ok())
        coEvery { env.client.closeChat(-1001L) } returns tdlSuccess(Ok())
        coEvery {
            env.client.searchChatMessages(-1001L, null, any(), null, 0L, 0, any(), any())
        } returns tdlSuccess(FoundChatMessages(0, emptyArray(), 0L))
        coEvery { env.client.getChatHistory(-1001L, 0L, 0, any(), false) } returns tdlSuccess(Messages(1, arrayOf(msg2)))
        coEvery { env.client.getChatHistory(-1001L, 200L, 0, any(), false) } returns tdlSuccess(Messages(1, arrayOf(msg1)))
        coEvery { env.client.getChatHistory(-1001L, 100L, 0, any(), false) } returns tdlSuccess(Messages(0, emptyArray()))

        val result = env.gateway.scanChatMedia(chatId = -1001L, maxMessages = 100).getOrThrow()

        assertThat(result.reachedHistoryEnd).isTrue()
        assertThat(result.messages.map { it.messageId }).containsExactly(200L, 100L).inOrder()
    }

    @Test
    fun `scanChatMediaPage resumes strictly below beforeMessageId without triggering SearchChatMessages`() = runTest {
        val env = TestEnv()
        fun docMsg(idVal: Long) = makeMessage(
            id = idVal,
            chatId = -1001L,
            date = 1_700_000_000,
            content = MessageDocument(
                document = makeDocument("ep_$idVal.mks", "application/octet-stream", makeRemoteFile(idVal.toInt(), "u$idVal")),
                caption = FormattedText("""{"type":"show","ids":{"tmdb":1396},"s":1,"e":1,"kind":"sub","lang":"eng"}""", emptyArray())
            )
        )
        val msg300 = docMsg(300L)
        val msg200 = docMsg(200L)
        coEvery { env.client.openChat(-1001L) } returns tdlSuccess(Ok())
        coEvery { env.client.closeChat(-1001L) } returns tdlSuccess(Ok())
        coEvery { env.client.getChatHistory(-1001L, 300L, 0, any(), false) } returns tdlSuccess(Messages(2, arrayOf(msg300, msg200)))
        coEvery { env.client.getChatHistory(-1001L, 200L, 0, any(), false) } returns tdlSuccess(Messages(0, emptyArray()))

        val result = env.gateway.scanChatMediaPage(chatId = -1001L, beforeMessageId = 300L, maxMessages = 500).getOrThrow()

        assertThat(result.reachedHistoryEnd).isTrue()
        assertThat(result.messages.map { it.messageId }).containsExactly(200L)
        coVerify(exactly = 0) {
            env.client.searchChatMessages(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }
}
