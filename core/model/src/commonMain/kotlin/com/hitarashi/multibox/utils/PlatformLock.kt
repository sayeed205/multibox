package com.hitarashi.multibox.utils

expect class PlatformLock() {
    inline fun <T> withLock(block: () -> T): T
}
