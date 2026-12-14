package com.hitarashi.multibox.shared

import com.hitarashi.multibox.core.clients.ListenBrainzClient
import com.hitarashi.multibox.core.clients.metadata.AniListMetadataAdapter
import com.hitarashi.multibox.core.lyrics.RemoteLyricsProvider
import com.hitarashi.multibox.core.lyrics.RemoteLyricsRaceEngine
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkParser
import com.hitarashi.multibox.core.model.applemusic.AppleMusicLinkTarget
import com.hitarashi.multibox.lyrics.GoogleLyricsTranslator
import com.hitarashi.multibox.shared.di.sharedFoundationModules
import io.ktor.client.HttpClient
import kotlinx.serialization.json.Json
import org.koin.dsl.koinApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SharedFoundationTest {

    @Test
    fun sharedCoreModuleAndParserResolveCleanly() {
        val app = koinApplication {
            modules(sharedFoundationModules())
        }
        val koin = app.koin
        assertNotNull(koin.get<Json>())
        val httpClient = koin.get<HttpClient>()
        assertNotNull(koin.get<RemoteLyricsRaceEngine>())
        assertNotNull(koin.get<GoogleLyricsTranslator>())
        assertEquals(7, koin.get<List<RemoteLyricsProvider>>().size)
        assertNotNull(koin.get<ListenBrainzClient>())
        assertNotNull(koin.get<AniListMetadataAdapter>())
        assertTrue(currentPlatformLabel().isNotBlank())
        assertIs<AppleMusicLinkTarget.Playlist>(
            AppleMusicLinkParser.parse("https://music.apple.com/us/playlist/todays-hits/pl.f4d106fed2bd41148aaacabb233eb5eb")
        )
        httpClient.close()
        app.close()
    }
}
