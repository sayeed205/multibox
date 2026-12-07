package com.hitarashi.multibox.core.telegram.di

import com.hitarashi.multibox.core.model.telegram.TelegramAuthGateway
import com.hitarashi.multibox.core.model.telegram.TelegramBotGateway
import com.hitarashi.multibox.core.model.telegram.TelegramChannelFeedGateway
import com.hitarashi.multibox.core.model.telegram.TelegramFileStreamGateway
import com.hitarashi.multibox.core.model.telegram.TelegramProfileAudioGateway
import com.hitarashi.multibox.core.telegram.TdlibAuthGateway
import com.hitarashi.multibox.core.telegram.TdlibMediaCatalogGateway
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal abstract class TelegramModule {

    @Binds
    @Singleton
    abstract fun bindTelegramAuthGateway(impl: TdlibAuthGateway): TelegramAuthGateway

    @Binds
    @Singleton
    abstract fun bindTelegramBotGateway(impl: TdlibMediaCatalogGateway): TelegramBotGateway

    @Binds
    @Singleton
    abstract fun bindTelegramChannelFeedGateway(impl: TdlibMediaCatalogGateway): TelegramChannelFeedGateway

    @Binds
    @Singleton
    abstract fun bindTelegramFileStreamGateway(impl: TdlibMediaCatalogGateway): TelegramFileStreamGateway

    @Binds
    @Singleton
    abstract fun bindTelegramProfileAudioGateway(impl: TdlibMediaCatalogGateway): TelegramProfileAudioGateway
}
