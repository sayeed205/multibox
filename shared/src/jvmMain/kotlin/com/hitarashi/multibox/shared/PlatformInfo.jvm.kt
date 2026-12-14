package com.hitarashi.multibox.shared

actual fun currentPlatformLabel(): String =
    "Desktop JVM (${System.getProperty("os.name")} / ${System.getProperty("os.arch")})"
