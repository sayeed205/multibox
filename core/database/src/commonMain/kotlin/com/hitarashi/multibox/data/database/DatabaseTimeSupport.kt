package com.hitarashi.multibox.data.database

import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

internal val databaseJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

@OptIn(ExperimentalTime::class)
internal fun currentEpochMillis(): Long = Clock.System.now().toEpochMilliseconds()

fun decodeStringListJson(raw: String): List<String> =
    if (raw.isBlank() || raw == "[]") {
        emptyList()
    } else {
        runCatching { databaseJson.decodeFromString<List<String>>(raw) }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
    }

internal fun encodeStringListJson(values: List<String>): String =
    databaseJson.encodeToString(values)
