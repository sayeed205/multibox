package com.hitarashi.multibox.utils

expect fun normalizeNfc(text: String): String

expect fun normalizeNfkd(text: String): String

expect fun repairUtf8MojibakePlatform(text: String): String?

expect fun isCombiningMarkAt(text: String, index: Int): Boolean
