package com.hitarashi.multibox.data.database

import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.hitarashi.multibox.utils.platformIoDispatcher

/** Applies Multibox's shared Room driver, migrations, callbacks, and WAL configuration. */
fun RoomDatabase.Builder<MultiboxDatabase>.configureMultiboxDatabase(
    fallbackToDestructiveMigration: Boolean = false
): MultiboxDatabase {
    setDriver(BundledSQLiteDriver())
    setQueryCoroutineContext(platformIoDispatcher)
    addCallback(MultiboxDatabase.createRuntimeArtifactsCallback())
    addMigrations(MultiboxDatabase.MIGRATION_1_2, MultiboxDatabase.MIGRATION_2_3)
    setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
    if (fallbackToDestructiveMigration) {
        fallbackToDestructiveMigration(dropAllTables = true)
    }
    return build()
}
