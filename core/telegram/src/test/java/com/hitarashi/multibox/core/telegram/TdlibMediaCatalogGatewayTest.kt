package com.hitarashi.multibox.core.telegram

import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.jupiter.api.Test

class TdlibMediaCatalogGatewayTest {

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
        val authGateway = mockk<TdlibAuthGateway>()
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
        val authGateway = mockk<TdlibAuthGateway>()
        coEvery { authGateway.sendRequest<TdApi.Ok>(any<TdApi.LoadChats>()) } returns TdApi.Ok()
        coEvery { authGateway.sendRequest<TdApi.Chats>(any<TdApi.GetChats>()) } throws IllegalStateException("Not ready")

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.listChats(10)

        assertThat(result.isFailure).isTrue()
    }

    @Test
    fun `scanChatAudioMessages extracts audio, skips non-audio documents and nulls`() = runTest {
        val authGateway = mockk<TdlibAuthGateway>()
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

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.scanChatAudioMessages(chatId = -1001L, maxMessages = 10)

        assertThat(result.isSuccess).isTrue()
        val list = result.getOrThrow()
        assertThat(list).hasSize(2)
        assertThat(list[0].fileName).isEqualTo("Fallback Title")
        assertThat(list[0].fileSizeBytes).isEqualTo(3000L)
        assertThat(list[0].durationSec).isEqualTo(210)
        assertThat(list[1].fileName).isEqualTo("unknown.bin")
        assertThat(list[1].fileSizeBytes).isEqualTo(2048L)
    }

    @Test
    fun `scanChatAudioMessages paginates across full pages and recognizes audio extensions and mimes`() = runTest {
        val authGateway = mockk<TdlibAuthGateway>()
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

        val gateway = TdlibMediaCatalogGateway(authGateway)
        val result = gateway.scanChatAudioMessages(chatId = -1001L, maxMessages = 150)

        assertThat(result.isSuccess).isTrue()
        val messages = result.getOrThrow()
        assertThat(messages).hasSize(101)
        assertThat(messages[1].fileName).isEqualTo("track_999")
        assertThat(messages.last().fileName).isEqualTo("bonus.m4a")
    }
}
