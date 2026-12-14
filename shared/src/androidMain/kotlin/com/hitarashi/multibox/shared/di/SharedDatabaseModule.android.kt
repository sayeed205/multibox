package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.data.database.createMultiboxDatabase
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformDatabaseModule(): Module = module {
    single { createMultiboxDatabase(context = get()) }
}
