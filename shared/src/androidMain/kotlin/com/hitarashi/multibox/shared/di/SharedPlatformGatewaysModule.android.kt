package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.shared.presentation.viewmodel.DefaultSmartMixTextProvider
import com.hitarashi.multibox.shared.presentation.viewmodel.SmartMixTextProvider
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformGatewaysModule(): Module = module {
    single<SmartMixTextProvider> { DefaultSmartMixTextProvider }
}
