package com.hitarashi.multibox.shared

import com.hitarashi.multibox.data.database.FavoritesDao
import com.hitarashi.multibox.data.database.MultiboxDatabase
import com.hitarashi.multibox.data.database.MusicDao
import com.hitarashi.multibox.data.database.createInMemoryMultiboxDatabase
import com.hitarashi.multibox.shared.di.sharedFoundationModules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SharedDatabaseKoinTest {

    @Test
    fun sharedDatabaseModuleResolvesAllDaosOnJvm() = runTest {
        val overrideDb = module {
            single<MultiboxDatabase> { createInMemoryMultiboxDatabase() }
        }
        val app = koinApplication {
            allowOverride(true)
            modules(sharedFoundationModules() + overrideDb)
        }
        val koin = app.koin
        val db = koin.get<MultiboxDatabase>()
        assertNotNull(koin.get<FavoritesDao>())
        val musicDao = koin.get<MusicDao>()
        assertEquals(0, musicDao.getSongCount().first())
        db.close()
        app.close()
    }
}
