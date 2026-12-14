package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.core.telegram.createJvmTelegramPlatformConfig
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformTelegramModule(): Module = module {
    single { createJvmTelegramPlatformConfig() }
}
