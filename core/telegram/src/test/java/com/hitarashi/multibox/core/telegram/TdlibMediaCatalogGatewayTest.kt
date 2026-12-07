package com.hitarashi.multibox.core.telegram

import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.core.model.telegram.BotHandshakeOutcome
import com.hitarashi.multibox.core.model.telegram.TelegramBotSummary
import com.hitarashi.multibox.core.model.telegram.TelegramChannelPurpose
import com.hitarashi.multibox.core.model.telegram.TelegramSessionUser
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.jupiter.api.Test
import java.io.File

class TdlibMediaCatalogGatewayTest {

    private fun stubAuthGateway(): TdlibAuthGateway = mockk {
        every { updates } returns MutableSharedFlow()
        every { chatFolders } returns MutableStateFlow(emptyList())
        every { currentUser } returns MutableStateFlow(
            TelegramSessionUser(42L, "Test", "User", "test_user", "+1555")
        )
    }

    private fun makeRemoteFile(id: Int, uniqueId: String, size: Long = 1024L, expected: Long = 2048L): TdApi.File {
        return TdApi.File().apply {
            this.id = id
            this.size = size
            this.expectedSize = expected
            this.remote = TdApi.RemoteFile().apply {
                this.uniqueId = uniqueId
            }
        }
    }

    @Test
    fun `listChats loads chats, distinguishes channels, skips single-chat failure, and clamps limit`() = runTest {
        val authGateway = stubAuthGateway()
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.LoadChats>()) } throws IllegalStateException("404 EOF")
        coEvery { authGateway.sendRequest<TdApi.Chats>(any<TdApi.GetChats>()) } returns TdApi.Chats(3, longArrayOf(10L, 20L, 30L))

        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 10L }) } returns TdApi.Chat().apply {
            id = 10L
            title = "Hi-Res Channel"
            type = TdApi.ChatTypeSupergroup(100L, true)
        }
        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 20L }) } returns TdApi.Chat().apply {
            id = 20L
            title = ""
            type = TdApi.ChatTypeSupergroup(200L, false)
        }
        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 30L }) } throws RuntimeException("missing")

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.listChats(limit = 500)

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
            authGateway.sendRequest<TdApi.Chats>(match { it is TdApi.GetChats && it.limit == 200 })
        }
    }

    @Test
    fun `listChats propagates failure when GetChats throws`() = runTest {
        val authGateway = stubAuthGateway()
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.LoadChats>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.Chats>(any<TdApi.GetChats>()) } throws IllegalStateException("Not ready")

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.listChats(10)

        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `scanChatAudioMessages extracts audio, skips non-audio documents and nulls`() = runTest {
        val authGateway = stubAuthGateway()
        val audioFile = makeRemoteFile(id = 1, uniqueId = "u1", size = 3000L, expected = 2000L)
        val audioMsg = TdApi.Message().apply {
            id = 101L
            date = 1_700_000_000
            content = TdApi.MessageAudio().apply {
                audio = TdApi.Audio().apply {
                    duration = 210
                    title = "Fallback Title"
                    fileName = ""
                    mimeType = "audio/mp4"
                    this.audio = audioFile
                }
                caption = TdApi.FormattedText().apply { text = """{"codec":"alac","track_id":"555"}""" }
            }
        }
        val docAudioByCaption = TdApi.Message().apply {
            id = 100L
            date = 1_700_000_001
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "unknown.bin"
                    mimeType = "application/octet-stream"
                    this.document = makeRemoteFile(id = 2, uniqueId = "u2")
                }
                caption = TdApi.FormattedText().apply { text = """{"codec":"ec-3","track_id":"555"}""" }
            }
        }
        val nonAudioDoc = TdApi.Message().apply {
            id = 98L
            date = 1_700_000_003
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "readme.txt"
                    mimeType = "text/plain"
                    this.document = makeRemoteFile(id = 4, uniqueId = "u4")
                }
            }
        }
        val textMsg = TdApi.Message().apply {
            id = 97L
            content = TdApi.MessageText()
        }

        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 0L })
        } returns TdApi.Messages(4, arrayOf(audioMsg, docAudioByCaption, nonAudioDoc, textMsg))
        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 97L })
        } returns TdApi.Messages(0, emptyArray())

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.scanChatAudio(chatId = -1001L, maxMessages = 10)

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
        val authGateway = stubAuthGateway()
        val page1Msgs = Array(100) { idx ->
            TdApi.Message().apply {
                id = (1000 - idx).toLong()
                date = 1_700_000_000 + idx
                content = TdApi.MessageDocument().apply {
                    document = TdApi.Document().apply {
                        fileName = if (idx % 2 == 0) "track_$idx.ec3" else ""
                        mimeType = if (idx % 2 == 0) "" else "audio/eac3"
                        this.document = makeRemoteFile(id = idx + 1, uniqueId = "u_$idx")
                    }
                    caption = TdApi.FormattedText().apply { text = "caption" }
                }
            }
        }
        val page2Msg = TdApi.Message().apply {
            id = 50L
            date = 1_700_001_000
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "bonus.m4a"
                    mimeType = "application/octet-stream"
                    this.document = makeRemoteFile(id = 500, uniqueId = "u500")
                }
            }
        }

        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 0L })
        } returns TdApi.Messages(100, page1Msgs)

        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 901L })
        } returns TdApi.Messages(1, arrayOf(page2Msg))
        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 50L })
        } returns TdApi.Messages(0, emptyArray())

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.scanChatAudio(chatId = -1001L, maxMessages = 150)

        assertThat(result.isSuccess).isTrue()
        val messages = result.getOrThrow().messages
        assertThat(messages).hasSize(101)
        assertThat(messages[1].fileName).isEqualTo("track_999")
        assertThat(messages.last().fileName).isEqualTo("bonus.m4a")
    }

    @Test
    fun `listKnownBots filters private bot accounts and searchBotByUsername rejects non-bot chats`() = runTest {
        val authGateway = stubAuthGateway()
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.LoadChats>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.Chats>(any<TdApi.GetChats>()) } returns TdApi.Chats(2, longArrayOf(100L, 200L))
        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 100L }) } returns TdApi.Chat().apply {
            id = 100L; title = "Multibox Bot"; type = TdApi.ChatTypePrivate(100L)
        }
        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 200L }) } returns TdApi.Chat().apply {
            id = 200L; title = "Human"; type = TdApi.ChatTypePrivate(200L)
        }
        coEvery { authGateway.sendRequest<TdApi.User>(match { it is TdApi.GetUser && it.userId == 100L }) } returns TdApi.User().apply {
            id = 100L; firstName = "Multibox"; lastName = "Bot"; type = TdApi.UserTypeBot()
            usernames = TdApi.Usernames(arrayOf("multibox_bot"), emptyArray(), "multibox_bot")
        }
        coEvery { authGateway.sendRequest<TdApi.User>(match { it is TdApi.GetUser && it.userId == 200L }) } returns TdApi.User().apply {
            id = 200L; firstName = "Human"; type = TdApi.UserTypeRegular()
        }

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val bots = gateway.listKnownBots().getOrThrow()
        assertThat(bots).containsExactly(
            TelegramBotSummary(100L, 100L, "Multibox Bot", "multibox_bot")
        )

        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.SearchPublicChat && it.username == "multibox_bot" }) } returns TdApi.Chat().apply {
            id = 100L; title = "Multibox Bot"; type = TdApi.ChatTypePrivate(100L)
        }
        assertThat(gateway.searchBotByUsername("@multibox_bot").getOrThrow().botUserId).isEqualTo(100L)

        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.SearchPublicChat && it.username == "human" }) } returns TdApi.Chat().apply {
            id = 200L; title = "Human"; type = TdApi.ChatTypePrivate(200L)
        }
        assertThat(gateway.searchBotByUsername("@human").isFailure).isTrue()
    }

    @Test
    fun `listKnownBots paginates LoadChats and includes bots from Archive chat list`() = runTest {
        val authGateway = stubAuthGateway()
        coEvery {
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.LoadChats && it.chatList is TdApi.ChatListMain })
        } returnsMany listOf(TdApi.Ok(), TdApi.Ok())
        coEvery {
            authGateway.sendRequest<TdApi.Chats>(match { it is TdApi.GetChats && it.chatList is TdApi.ChatListMain })
        } returnsMany listOf(
            TdApi.Chats(1, longArrayOf(100L)),
            TdApi.Chats(2, longArrayOf(100L, 101L)),
            TdApi.Chats(2, longArrayOf(100L, 101L))
        )
        coEvery {
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.LoadChats && it.chatList is TdApi.ChatListArchive })
        } returns TdApi.Ok()
        coEvery {
            authGateway.sendRequest<TdApi.Chats>(match { it is TdApi.GetChats && it.chatList is TdApi.ChatListArchive })
        } returns TdApi.Chats(1, longArrayOf(300L))

        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 100L }) } returns TdApi.Chat().apply {
            id = 100L; title = "Main Bot 1"; type = TdApi.ChatTypePrivate(100L)
        }
        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 101L }) } returns TdApi.Chat().apply {
            id = 101L; title = "Main Bot 2"; type = TdApi.ChatTypePrivate(101L)
        }
        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat && it.chatId == 300L }) } returns TdApi.Chat().apply {
            id = 300L; title = "Archived Bot"; type = TdApi.ChatTypePrivate(300L)
        }
        coEvery { authGateway.sendRequest<TdApi.User>(match { it is TdApi.GetUser && it.userId == 100L }) } returns TdApi.User().apply {
            id = 100L; firstName = "Main One"; type = TdApi.UserTypeBot()
        }
        coEvery { authGateway.sendRequest<TdApi.User>(match { it is TdApi.GetUser && it.userId == 101L }) } returns TdApi.User().apply {
            id = 101L; firstName = "Main Two"; type = TdApi.UserTypeBot()
        }
        coEvery { authGateway.sendRequest<TdApi.User>(match { it is TdApi.GetUser && it.userId == 300L }) } returns TdApi.User().apply {
            id = 300L; firstName = "Archive Bot"; type = TdApi.UserTypeBot()
        }

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val bots = gateway.listKnownBots().getOrThrow()

        assertThat(bots.map { it.botUserId }).containsExactly(100L, 101L, 300L).inOrder()
    }

    @Test
    fun `connectBot automates send, join, delete, mute, and Multibox folder creation`() = runTest {
        val authGateway = stubAuthGateway()
        val bot = TelegramBotSummary(botUserId = 100L, chatId = 100L, title = "Multibox", username = "multibox_bot")

        coEvery { authGateway.sendRequest<TdApi.Chat>(any<TdApi.CreatePrivateChat>()) } returns TdApi.Chat().apply {
            id = 100L; title = "Multibox"
        }
        coEvery { authGateway.sendRequest<TdApi.Message>(any<TdApi.SendMessage>()) } returns TdApi.Message().apply {
            id = 10L; date = 1_700_000_000; isOutgoing = true
        }
        val botReply = TdApi.Message().apply {
            id = 11L
            date = 1_700_000_001
            isOutgoing = false
            content = TdApi.MessageText().apply {
                text = TdApi.FormattedText(
                    """
                        Join: https://t.me/+Req123
                        MULTIBOX_CONFIG:{"channels":[{"id":-100111,"purpose":"music","title":"ALAC"}]}
                    """.trimIndent(),
                    emptyArray()
                )
            }
        }
        coEvery { authGateway.sendRequest<TdApi.Messages>(any<TdApi.GetChatHistory>()) } returns TdApi.Messages(1, arrayOf(botReply))
        coEvery { authGateway.sendRequest<TdApi.Chat>(any<TdApi.JoinChatByInviteLink>()) } throws TdlibRequestException(400, "INVITE_REQUEST_SENT")
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.DeleteMessages>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.Chat>(match { it is TdApi.GetChat }) } returns TdApi.Chat().apply { id = -100111L }
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.SetChatNotificationSettings>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.ChatFolderInfo>(any<TdApi.CreateChatFolder>()) } returns TdApi.ChatFolderInfo()

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val outcome = gateway.connectBot(bot).getOrThrow() as BotHandshakeOutcome.Connected

        assertThat(outcome.channels).containsExactly(
            com.hitarashi.multibox.core.model.telegram.TelegramAssignedChannel(-100111L, TelegramChannelPurpose.MUSIC, "ALAC")
        )
        assertThat(outcome.joinedCount).isEqualTo(1)
        assertThat(outcome.mutedCount).isEqualTo(1)
        assertThat(outcome.folderUpdated).isTrue()

        coVerify {
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.DeleteMessages && it.messageIds.contentEquals(longArrayOf(10L, 11L)) })
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.SetChatNotificationSettings && it.chatId == -100111L && it.notificationSettings.muteFor == Int.MAX_VALUE })
            authGateway.sendRequest<TdApi.ChatFolderInfo>(match { it is TdApi.CreateChatFolder && it.folder.includedChatIds.contentEquals(longArrayOf(-100111L, 100L)) })
        }
    }

    @Test
    fun `incomingNewMessages emits self channel posts and falls back cleanly on JSON captions`() = runTest {
        val updatesFlow = MutableSharedFlow<TdApi.Object>(extraBufferCapacity = 4)
        val authGateway = mockk<TdlibAuthGateway> {
            every { updates } returns updatesFlow
            every { chatFolders } returns MutableStateFlow(emptyList())
            every { currentUser } returns MutableStateFlow(TelegramSessionUser(42L, "Test", "User", "u", "+1"))
        }
        val gateway = TdlibMediaCatalogGateway(authGateway)

        var emitted: com.hitarashi.multibox.core.model.telegram.TelegramIncomingChannelMessage? = null
        val job = launch { emitted = gateway.incomingNewMessages.first() }
        testScheduler.advanceUntilIdle()

        // Outgoing non-channel DM must remain ignored
        updatesFlow.emit(
            TdApi.UpdateNewMessage(
                TdApi.Message().apply {
                    chatId = 100L; id = 1L; isOutgoing = true; isChannelPost = false
                    content = TdApi.MessageText(TdApi.FormattedText("/connect", emptyArray()), null, null)
                }
            )
        )
        // Admin's own channel upload (isOutgoing = true AND isChannelPost = true) with blank tags & JSON caption MUST emit
        updatesFlow.emit(
            TdApi.UpdateNewMessage(
                TdApi.Message().apply {
                    chatId = -100111L; id = 99L; isOutgoing = true; isChannelPost = true
                    content = TdApi.MessageAudio().apply {
                        audio = TdApi.Audio().apply { fileName = "" }
                        caption = TdApi.FormattedText("""{"codec":"alac","track_id":"555"}""", emptyArray())
                    }
                }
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
        val authGateway = stubAuthGateway()
        coEvery {
            authGateway.sendRequest<TdApi.Message>(match { it is TdApi.GetMessage && it.chatId == -100L && it.messageId == 7L })
        } returns TdApi.Message().apply {
            id = 7L
            content = TdApi.MessageAudio().apply {
                audio = TdApi.Audio().apply {
                    audio = makeRemoteFile(id = 77, uniqueId = "u77")
                }
            }
        }
        coEvery {
            authGateway.sendRequest<TdApi.File>(match { it is TdApi.DownloadFile && it.fileId == 77 })
        } returns TdApi.File().apply {
            id = 77
            local = TdApi.LocalFile().apply {
                isDownloadingCompleted = true
                path = tempFile.absolutePath
            }
        }

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val resolved = gateway.ensureLocalFile(fileId = 10, chatId = -100L, messageId = 7L)

        assertThat(resolved.getOrNull()).isEqualTo(tempFile.absolutePath)
    }

    @Test
    fun `awaitFileBytes returns partial prefix range before full file download finishes`() = runTest {
        val tempFile = File.createTempFile("tg_partial_test", ".m4a").apply {
            writeBytes(ByteArray(4096) { 7 })
            deleteOnExit()
        }
        val authGateway = stubAuthGateway()
        coEvery {
            authGateway.sendRequest<TdApi.File>(
                match { it is TdApi.DownloadFile && it.fileId == 55 && !it.synchronous && it.offset == 1024L }
            )
        } returns TdApi.File().apply {
            id = 55
            size = 1_000_000L
            expectedSize = 1_000_000L
            local = TdApi.LocalFile().apply {
                path = tempFile.absolutePath
                isDownloadingActive = true
                isDownloadingCompleted = false
                downloadOffset = 1024L
                downloadedPrefixSize = 2048L
            }
        }

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val state = gateway.awaitFileBytes(fileId = 55, position = 1024L).getOrThrow()

        assertThat(state.totalSize).isEqualTo(1_000_000L)
        assertThat(state.isDownloadingCompleted).isFalse()
        assertThat(state.availableBytesFrom(1024L)).isEqualTo(2048L)
        assertThat(state.availableBytesFrom(4096L)).isEqualTo(0L)
    }

    @Test
    fun `addProfileAudio and removeProfileAudio dispatch TDLib profile audio calls and validate fileId`() = runTest {
        val authGateway = stubAuthGateway()
        coEvery {
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.AddProfileAudio && it.fileId == 99 })
        } returns TdApi.Ok()
        coEvery {
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.RemoveProfileAudio && it.fileId == 99 })
        } returns TdApi.Ok()

        val gateway = TdlibMediaCatalogGateway(authGateway)

        assertThat(gateway.addProfileAudio(99).isSuccess).isTrue()
        assertThat(gateway.removeProfileAudio(99).isSuccess).isTrue()
        assertThat(gateway.addProfileAudio(0).isFailure).isTrue()
        assertThat(gateway.removeProfileAudio(-1).isFailure).isTrue()

        coVerify(exactly = 1) {
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.AddProfileAudio && it.fileId == 99 })
            authGateway.sendRequest<TdApi.Ok>(match { it is TdApi.RemoveProfileAudio && it.fileId == 99 })
        }
    }

    @Test
    fun `scanChatMediaHistory prefers server-fresh SearchChatMessages document captions over cached GetChatHistory`() = runTest {
        val authGateway = stubAuthGateway()
        val staleMsg = TdApi.Message().apply {
            id = 200L
            date = 1_700_000_000
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "ep01.mks"
                    mimeType = "application/octet-stream"
                    this.document = makeRemoteFile(id = 7, uniqueId = "u7")
                }
                caption = TdApi.FormattedText().apply { text = """{"type":"anime","ids":{"anilist":1},"s":1,"e":1,"kind":"sub","lang":"eng"}""" }
            }
        }
        val freshMsg = TdApi.Message().apply {
            id = 200L
            date = 1_700_000_000
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "ep01.mks"
                    mimeType = "application/octet-stream"
                    this.document = makeRemoteFile(id = 7, uniqueId = "u7")
                }
                caption = TdApi.FormattedText().apply { text = """{"type":"anime","ids":{"anilist":1},"s":1,"e":1,"kind":"sub","lang":"eng","subs":["ENG: Full"]}""" }
            }
        }
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.OpenChat>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.CloseChat>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.FoundChatMessages>(any<TdApi.SearchChatMessages>()) } returns TdApi.FoundChatMessages(1, arrayOf(freshMsg), 0L)
        coEvery { authGateway.sendRequest<TdApi.Messages>(any<TdApi.GetChatHistory>()) } returnsMany listOf(
            TdApi.Messages(1, arrayOf(staleMsg)),
            TdApi.Messages(0, emptyArray())
        )

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.scanChatMedia(chatId = -1001L, maxMessages = 50).getOrThrow()

        assertThat(result.messages).hasSize(1)
        assertThat(result.messages.single().caption).contains(""""subs":["ENG: Full"]""")
    }

    @Test
    fun `scanChatMediaHistory continues paging when TDLib returns short non-empty pages`() = runTest {
        val authGateway = stubAuthGateway()
        fun docMsg(idVal: Long) = TdApi.Message().apply {
            id = idVal
            date = 1_700_000_000
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "ep_$idVal.mks"
                    mimeType = "application/octet-stream"
                    this.document = makeRemoteFile(id = idVal.toInt(), uniqueId = "u$idVal")
                }
                caption = TdApi.FormattedText().apply { text = """{"type":"show","ids":{"tmdb":1396},"s":1,"e":1,"kind":"sub","lang":"eng"}""" }
            }
        }
        val msg2 = docMsg(200L)
        val msg1 = docMsg(100L)
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.OpenChat>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.CloseChat>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.FoundChatMessages>(any<TdApi.SearchChatMessages>()) } returns TdApi.FoundChatMessages(0, emptyArray(), 0L)
        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 0L })
        } returns TdApi.Messages(1, arrayOf(msg2))
        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 200L })
        } returns TdApi.Messages(1, arrayOf(msg1))
        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 100L })
        } returns TdApi.Messages(0, emptyArray())

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.scanChatMedia(chatId = -1001L, maxMessages = 100).getOrThrow()

        assertThat(result.reachedHistoryEnd).isTrue()
        assertThat(result.messages.map { it.messageId }).containsExactly(200L, 100L).inOrder()
    }

    @Test
    fun `scanChatMediaPage resumes strictly below beforeMessageId without triggering SearchChatMessages`() = runTest {
        val authGateway = mockk<TdlibAuthGateway>(relaxed = true)
        fun docMsg(idVal: Long): TdApi.Message = TdApi.Message().apply {
            id = idVal
            chatId = -1001L
            date = 1_700_000_000
            content = TdApi.MessageDocument().apply {
                document = TdApi.Document().apply {
                    fileName = "ep_$idVal.mks"
                    mimeType = "application/octet-stream"
                    this.document = makeRemoteFile(id = idVal.toInt(), uniqueId = "u$idVal")
                }
                caption = TdApi.FormattedText().apply {
                    text = """{"type":"show","ids":{"tmdb":1396},"s":1,"e":1,"kind":"sub","lang":"eng"}"""
                }
            }
        }
        val msg300 = docMsg(300L)
        val msg200 = docMsg(200L)
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.OpenChat>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.CloseChat>()) } returns TdApi.Ok()
        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 300L })
        } returns TdApi.Messages(2, arrayOf(msg300, msg200))
        coEvery {
            authGateway.sendRequest<TdApi.Messages>(match { it is TdApi.GetChatHistory && it.fromMessageId == 200L })
        } returns TdApi.Messages(0, emptyArray())

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.scanChatMediaPage(chatId = -1001L, beforeMessageId = 300L, maxMessages = 500).getOrThrow()

        assertThat(result.reachedHistoryEnd).isTrue()
        assertThat(result.messages.map { it.messageId }).containsExactly(200L)
        io.mockk.coVerify(exactly = 0) {
            authGateway.sendRequest<TdApi.FoundChatMessages>(any<TdApi.SearchChatMessages>())
        }
    }
}
