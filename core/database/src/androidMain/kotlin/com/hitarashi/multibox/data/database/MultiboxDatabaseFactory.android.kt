package com.hitarashi.multibox.data.database

import android.content.Context
import androidx.room.Room

fun createMultiboxDatabase(
    context: Context,
    name: String = "multibox_database",
    fallbackToDestructiveMigration: Boolean = false
): MultiboxDatabase {
    val appContext = context.applicationContext
    val dbFile = appContext.getDatabasePath(name)
    return Room.databaseBuilder<MultiboxDatabase>(
        context = appContext,
        name = dbFile.absolutePath
    ).configureMultiboxDatabase(fallbackToDestructiveMigration = fallbackToDestructiveMigration)
}

fun createInMemoryMultiboxDatabase(context: Context): MultiboxDatabase =
    Room.inMemoryDatabaseBuilder<MultiboxDatabase>(context.applicationContext)
        .configureMultiboxDatabase(fallbackToDestructiveMigration = true)
