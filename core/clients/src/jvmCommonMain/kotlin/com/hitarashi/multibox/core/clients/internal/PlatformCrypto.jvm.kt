package com.hitarashi.multibox.core.clients.internal

import java.security.SecureRandom

private val sharedRandom = SecureRandom()

internal actual fun secureRandomBytes(size: Int): ByteArray =
    ByteArray(size).also { sharedRandom.nextBytes(it) }
