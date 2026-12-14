package com.hitarashi.multibox.utils

import java.util.concurrent.locks.ReentrantLock

actual class PlatformLock actual constructor() {
    @PublishedApi
    internal val delegate = ReentrantLock()

    actual inline fun <T> withLock(block: () -> T): T {
        delegate.lock()
        return try {
            block()
        } finally {
            delegate.unlock()
        }
    }
}
