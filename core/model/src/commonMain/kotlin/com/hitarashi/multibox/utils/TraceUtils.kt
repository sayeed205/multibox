package com.hitarashi.multibox.utils

expect fun beginTraceSection(label: String)

expect fun endTraceSection()

expect fun beginAsyncTraceSection(label: String, cookie: Int)

expect fun endAsyncTraceSection(label: String, cookie: Int)

expect fun nextTraceCookie(): Int

inline fun <T> traceSection(label: String, block: () -> T): T {
    beginTraceSection(label)
    try {
        return block()
    } finally {
        endTraceSection()
    }
}

suspend fun <T> traceAsyncSection(label: String, block: suspend () -> T): T {
    val cookie = nextTraceCookie()
    beginAsyncTraceSection(label, cookie)
    try {
        return block()
    } finally {
        endAsyncTraceSection(label, cookie)
    }
}
