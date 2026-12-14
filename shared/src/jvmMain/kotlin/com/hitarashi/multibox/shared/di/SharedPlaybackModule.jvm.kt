package com.hitarashi.multibox.shared.di

import com.hitarashi.multibox.core.playback.AudioPlayerEngine
import com.hitarashi.multibox.core.playback.MpvAudioPlayerEngine
import com.hitarashi.multibox.core.playback.MpvVideoPlayerEngine
import com.hitarashi.multibox.core.playback.TdlibLoopbackStreamServer
import com.hitarashi.multibox.core.playback.VideoPlayerEngine
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformPlaybackModule(): Module = module {
    single { TdlibLoopbackStreamServer(telegramGateway = get()) }
    single<AudioPlayerEngine> { MpvAudioPlayerEngine(loopbackServer = get()) }
    single<VideoPlayerEngine> { MpvVideoPlayerEngine(loopbackServer = get()) }
}
