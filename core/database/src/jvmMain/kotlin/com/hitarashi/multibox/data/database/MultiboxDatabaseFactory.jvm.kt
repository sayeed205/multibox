package com.hitarashi.multibox.data.database

import androidx.room.Room
import java.io.File

fun createMultiboxDatabase(
    dbFilePath: String = defaultJvmDatabasePath(),
    fallbackToDestructiveMigration: Boolean = false
): MultiboxDatabase {
    val dbFile = File(dbFilePath)
    dbFile.parentFile?.mkdirs()
    return Room.databaseBuilder<MultiboxDatabase>(
        name = dbFile.absolutePath
    ).configureMultiboxDatabase(fallbackToDestructiveMigration = fallbackToDestructiveMigration)
}

fun createInMemoryMultiboxDatabase(): MultiboxDatabase =
    Room.inMemoryDatabaseBuilder<MultiboxDatabase>()
        .configureMultiboxDatabase(fallbackToDestructiveMigration = true)

private fun defaultJvmDatabasePath(): String {
    val userHome = System.getProperty("user.home") ?: "."
    return File(File(userHome, ".multibox"), "multibox_database.db").absolutePath
}
