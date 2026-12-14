package com.hitarashi.multibox.core.playback

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Pure KMP builders and parsers for `mpv --input-ipc-server` JSON IPC commands & events.
 */
object MpvCommandSpec {
    private val json = Json { ignoreUnknownKeys = true }

    fun buildAudioLaunchArgs(socketPath: String): List<String> = listOf(
        "mpv",
        "--no-terminal",
        "--idle=yes",
        "--quiet",
        "--vid=no",
        "--vo=null",
        "--audio-display=no",
        "--input-ipc-server=$socketPath"
    )

    fun buildVideoLaunchArgs(
        socketPath: String,
        windowTitle: String = "Multibox Video",
        windowId: Long? = null
    ): List<String> = buildList {
        add("mpv")
        add("--no-terminal")
        add("--idle=yes")
        add("--keep-open=yes")
        add("--quiet")
        add("--title=$windowTitle")
        add("--sub-auto=fuzzy")
        if (windowId != null) {
            add("--wid=$windowId")
        } else {
            add("--force-window=immediate")
        }
        add("--input-ipc-server=$socketPath")
    }

    fun encodeCommand(requestId: Int, vararg args: Any?): String {
        val jsonArgs = JsonArray(args.map(::toJsonPrimitive))
        val obj = buildJsonObject {
            put("request_id", requestId)
            put("command", jsonArgs)
        }
        return json.encodeToString(JsonObject.serializer(), obj) + "\n"
    }

    fun observePropertyCommand(requestId: Int, observeId: Int, property: String): String =
        encodeCommand(requestId, "observe_property", observeId, property)

    fun loadFileCommand(
        requestId: Int,
        urlOrPath: String,
        mode: String = "replace",
        options: Map<String, String> = emptyMap()
    ): String {
        return if (options.isEmpty()) {
            encodeCommand(requestId, "loadfile", urlOrPath, mode)
        } else {
            val optObj = buildJsonObject {
                options.forEach { (k, v) -> put(k, v) }
            }
            val cmd = JsonArray(
                listOf(
                    JsonPrimitive("loadfile"),
                    JsonPrimitive(urlOrPath),
                    JsonPrimitive(mode),
                    optObj
                )
            )
            val obj = buildJsonObject {
                put("request_id", requestId)
                put("command", cmd)
            }
            json.encodeToString(JsonObject.serializer(), obj) + "\n"
        }
    }

    fun audioAddCommand(
        requestId: Int,
        urlOrPath: String,
        flags: String = "select",
        title: String? = null,
        lang: String? = null
    ): String = encodeCommand(requestId, "audio-add", urlOrPath, flags, title.orEmpty(), lang.orEmpty())

    fun subAddCommand(
        requestId: Int,
        urlOrPath: String,
        flags: String = "select",
        title: String? = null,
        lang: String? = null
    ): String = encodeCommand(requestId, "sub-add", urlOrPath, flags, title.orEmpty(), lang.orEmpty())

    fun setPropertyCommand(requestId: Int, property: String, value: Any): String =
        encodeCommand(requestId, "set_property", property, value)

    fun seekAbsoluteCommand(requestId: Int, seconds: Double): String =
        encodeCommand(requestId, "seek", seconds, "absolute")

    fun stopCommand(requestId: Int): String = encodeCommand(requestId, "stop")

    fun quitCommand(requestId: Int): String = encodeCommand(requestId, "quit")

    sealed interface MpvMessage {
        data class PropertyChange(
            val name: String,
            val doubleValue: Double?,
            val booleanValue: Boolean?,
            val stringValue: String?
        ) : MpvMessage

        data class Event(val name: String, val reason: String? = null) : MpvMessage
        data class CommandReply(val requestId: Int, val error: String) : MpvMessage
    }

    fun parseMessage(line: String): MpvMessage? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        val obj = runCatching { json.parseToJsonElement(trimmed).jsonObject }.getOrNull() ?: return null
        val eventName = obj["event"]?.jsonPrimitive?.contentOrNull
        if (eventName != null) {
            if (eventName == "property-change") {
                val propName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return null
                val dataEl = obj["data"]
                val primitive = dataEl as? JsonPrimitive
                return MpvMessage.PropertyChange(
                    name = propName,
                    doubleValue = primitive?.doubleOrNull,
                    booleanValue = primitive?.booleanOrNull,
                    stringValue = primitive?.contentOrNull
                )
            }
            val reason = obj["reason"]?.jsonPrimitive?.contentOrNull
            return MpvMessage.Event(name = eventName, reason = reason)
        }
        val reqId = obj["request_id"]?.jsonPrimitive?.intOrNull
        val error = obj["error"]?.jsonPrimitive?.contentOrNull
        if (reqId != null && error != null) {
            return MpvMessage.CommandReply(requestId = reqId, error = error)
        }
        return null
    }

    private fun toJsonPrimitive(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        else -> JsonPrimitive(value.toString())
    }
}
