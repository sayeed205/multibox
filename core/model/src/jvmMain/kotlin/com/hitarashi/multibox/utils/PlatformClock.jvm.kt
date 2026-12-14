package com.hitarashi.multibox.utils

actual fun platformElapsedRealtimeMs(): Long = System.nanoTime() / 1_000_000L
