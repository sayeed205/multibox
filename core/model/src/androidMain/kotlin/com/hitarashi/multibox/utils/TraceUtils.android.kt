package com.hitarashi.multibox.utils

import android.os.Trace
import java.util.concurrent.atomic.AtomicInteger

private val traceCookieGenerator = AtomicInteger()

actual fun beginTraceSection(label: String) {
    Trace.beginSection(label)
}

actual fun endTraceSection() {
    Trace.endSection()
}

actual fun beginAsyncTraceSection(label: String, cookie: Int) {
    Trace.beginAsyncSection(label, cookie)
}

actual fun endAsyncTraceSection(label: String, cookie: Int) {
    Trace.endAsyncSection(label, cookie)
}

actual fun nextTraceCookie(): Int = traceCookieGenerator.incrementAndGet()
