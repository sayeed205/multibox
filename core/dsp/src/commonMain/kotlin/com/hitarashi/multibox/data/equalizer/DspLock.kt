package com.hitarashi.multibox.data.equalizer

internal expect class DspLock() {
    fun <T> withLock(block: () -> T): T
}
