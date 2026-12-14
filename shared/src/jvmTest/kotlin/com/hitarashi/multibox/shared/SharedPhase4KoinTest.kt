package com.hitarashi.multibox.shared

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.hitarashi.multibox.core.model.dsp.EqualizerSettingsStore
import com.hitarashi.multibox.core.model.dsp.UsbDacPreferences
import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.model.telegram.TelegramProfileAudioGateway
import com.hitarashi.multibox.core.telegram.TelegramPlatformConfig
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.database.createInMemoryMultiboxDatabase
import com.hitarashi.multibox.data.equalizer.AutoEqRepository
import com.hitarashi.multibox.data.equalizer.EqualizerManager
import com.hitarashi.multibox.data.preferences.EqualizerPreferencesRepository
import com.hitarashi.multibox.data.preferences.ListenBrainzPreferencesRepository
import com.hitarashi.multibox.data.preferences.M3uSyncPreferences
import com.hitarashi.multibox.data.preferences.MixPreferences
import com.hitarashi.multibox.data.preferences.PlaylistPreferencesRepository
import com.hitarashi.multibox.data.preferences.ThemePreferencesRepository
import com.hitarashi.multibox.data.preferences.TrackerPreferencesRepository
import com.hitarashi.multibox.data.preferences.UserPreferencesRepository
import com.hitarashi.multibox.data.preferences.createPreferencesDataStore
import com.hitarashi.multibox.shared.di.sharedFoundationModules
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SharedPhase4KoinTest {

    @Test
    fun dspPreferencesAndTelegramModulesResolveAndPersistThroughKoin() = runTest {
        val tempDir = Files.createTempDirectory("shared-phase4-koin").toFile()
        try {
            val testDbModule = module {
                single<MultiboxDatabase> { createInMemoryMultiboxDatabase() }
            }
            val testPrefsModule = module {
                single<DataStore<Preferences>> {
                    createPreferencesDataStore { File(tempDir, "settings.preferences_pb").absolutePath }
                }
                single {
                    MixPreferences(
                        dataStore = createPreferencesDataStore {
                            File(tempDir, "smart_mix.preferences_pb").absolutePath
                        }
                    )
                }
            }
            val testTelegramModule = module {
                single {
                    TelegramPlatformConfig(
                        preferencesFilePath = File(tempDir, "tg.preferences_pb").absolutePath,
                        tdlibDatabaseDirectory = File(tempDir, "tdlib").apply { mkdirs() }.absolutePath,
                        tdlibFilesDirectory = File(tempDir, "tdlib_files").apply { mkdirs() }.absolutePath,
                        deviceModel = "Desktop",
                        systemVersion = "Test"
                    )
                }
            }
            val app = koinApplication {
                modules(
                    sharedFoundationModules(
                        databaseModule = testDbModule,
                        preferencesModule = testPrefsModule,
                        telegramModule = testTelegramModule
                    )
                )
            }
            val koin = app.koin

            val userPrefs = koin.get<UserPreferencesRepository>()
            userPrefs.setPlaybackSpeed(1.25f)
            assertEquals(1.25f, userPrefs.playbackSpeedFlow.first())

            assertNotNull(koin.get<ThemePreferencesRepository>())
            assertNotNull(koin.get<PlaylistPreferencesRepository>())
            assertNotNull(koin.get<EqualizerPreferencesRepository>())
            assertNotNull(koin.get<TrackerPreferencesRepository>())
            assertNotNull(koin.get<ListenBrainzPreferencesRepository>())
            assertNotNull(koin.get<M3uSyncPreferences>())
            assertNotNull(koin.get<MixPreferences>())
            assertNotNull(koin.get<UsbDacPreferences>())
            assertNotNull(koin.get<EqualizerSettingsStore>())

            val autoEq = koin.get<AutoEqRepository>()
            assertTrue(autoEq.popularProfiles.isNotEmpty())
            val eqManager = koin.get<EqualizerManager>()
            eqManager.restoreFromPreferences()

            val authGateway = koin.get<TelegramAuthGateway>()
            val botGateway = koin.get<TelegramBotGateway>()
            assertSame<Any>(botGateway, koin.get<TelegramChannelFeedGateway>())
            assertSame<Any>(botGateway, koin.get<TelegramFileStreamGateway>())
            assertSame<Any>(botGateway, koin.get<TelegramProfileAudioGateway>())
            assertNotNull(authGateway)

            koin.get<MultiboxDatabase>().close()
            koin.get<CoroutineScope>().cancel()
            app.close()
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
