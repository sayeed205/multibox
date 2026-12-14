package com.hitarashi.multibox.utils

actual fun beginTraceSection(label: String) = Unit

actual fun endTraceSection() = Unit

actual fun beginAsyncTraceSection(label: String, cookie: Int) = Unit

actual fun endAsyncTraceSection(label: String, cookie: Int) = Unit

actual fun nextTraceCookie(): Int = 0
