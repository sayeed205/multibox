package com.hitarashi.multibox.data.backup.format

import com.hitarashi.multibox.data.backup.model.BackupManifest
import com.hitarashi.multibox.data.backup.model.BackupModuleInfo
import com.hitarashi.multibox.data.backup.model.DeviceInfo
import com.hitarashi.multibox.data.backup.module.PlaylistsModuleHandler
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okio.ByteString.Companion.encodeUtf8

/**
 * Converts v1/v2 AppDataBackupPayload JSON into v3-compatible manifest + module map.
 */
class LegacyPayloadAdapter(
    private val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }
) {

    /**
     * Adapts a legacy backup JSON (v1 or v2) into a v3 manifest + per-module JSON map.
     */
    fun adapt(legacyJson: String): Pair<BackupManifest, Map<String, String>> {
        val root = json.parseToJsonElement(legacyJson).jsonObject
        val formatVersion = root["formatVersion"]?.jsonPrimitive?.intOrNull ?: 1
        val exportedAt = root["exportedAtEpochMs"]?.jsonPrimitive?.longOrNull ?: 0L
        val availableSections = (root["availableSections"] as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            ?.toSet()
            ?: emptySet()

        val modules = mutableMapOf<String, String>()
        val modulesInfo = mutableMapOf<String, BackupModuleInfo>()

        if (formatVersion == 1) {
            val preferences = root["preferences"] as? JsonArray
            if (preferences != null && preferences.isNotEmpty()) {
                val (playlistEntries, globalEntries) = splitLegacyPreferences(preferences)
                if (playlistEntries.isNotEmpty() && "playlists" in availableSections) {
                    val serialized = json.encodeToString(JsonArray.serializer(), playlistEntries)
                    modules["playlists"] = serialized
                    modulesInfo["playlists"] = buildModuleInfo(serialized)
                }
                if (globalEntries.isNotEmpty() && "global_settings" in availableSections) {
                    val serialized = json.encodeToString(JsonArray.serializer(), globalEntries)
                    modules["global_settings"] = serialized
                    modulesInfo["global_settings"] = buildModuleInfo(serialized)
                }
            }
        } else {
            extractJsonArrayModule(root, "playlists", "playlists", availableSections, modules, modulesInfo)
            extractJsonArrayModule(root, "globalSettings", "global_settings", availableSections, modules, modulesInfo)
        }

        extractJsonArrayModule(root, "favorites", "favorites", availableSections, modules, modulesInfo)
        extractJsonArrayModule(root, "lyrics", "lyrics", availableSections, modules, modulesInfo)
        extractJsonArrayModule(root, "searchHistory", "search_history", availableSections, modules, modulesInfo)
        extractJsonArrayModule(root, "transitions", "transitions", availableSections, modules, modulesInfo)
        extractJsonArrayModule(root, "engagementStats", "engagement_stats", availableSections, modules, modulesInfo)
        extractJsonArrayModule(root, "playbackHistory", "playback_history", availableSections, modules, modulesInfo)

        val manifest = BackupManifest(
            schemaVersion = formatVersion,
            appVersion = "legacy",
            appVersionCode = 0,
            createdAt = exportedAt,
            deviceInfo = DeviceInfo(),
            modules = modulesInfo
        )

        return manifest to modules
    }

    private fun splitLegacyPreferences(preferences: JsonArray): Pair<JsonArray, JsonArray> {
        val playlistEntries = mutableListOf<JsonElement>()
        val globalEntries = mutableListOf<JsonElement>()
        preferences.forEach { element ->
            val obj = element.jsonObject
            val key = obj["key"]?.jsonPrimitive?.contentOrNull ?: ""
            if (key in PlaylistsModuleHandler.PLAYLIST_KEYS) {
                playlistEntries.add(element)
            } else {
                globalEntries.add(element)
            }
        }
        return JsonArray(playlistEntries) to JsonArray(globalEntries)
    }

    private fun extractJsonArrayModule(
        root: JsonObject,
        jsonField: String,
        moduleKey: String,
        availableSections: Set<String>,
        modules: MutableMap<String, String>,
        modulesInfo: MutableMap<String, BackupModuleInfo>
    ) {
        val array = root[jsonField] as? JsonArray
        if (array != null && array.isNotEmpty() && moduleKey in availableSections) {
            val serialized = json.encodeToString(JsonArray.serializer(), array)
            modules[moduleKey] = serialized
            modulesInfo[moduleKey] = buildModuleInfo(serialized)
        }
    }

    private fun buildModuleInfo(payload: String): BackupModuleInfo {
        val encoded = payload.encodeUtf8()
        return BackupModuleInfo(
            checksum = "sha256:${encoded.sha256().hex()}",
            entryCount = countEntries(payload),
            sizeBytes = encoded.size.toLong()
        )
    }

    private fun countEntries(payload: String): Int {
        return try {
            val trimmed = payload.trim()
            if (trimmed.startsWith("[")) {
                json.parseToJsonElement(trimmed).jsonArray.size
            } else {
                1
            }
        } catch (_: Exception) {
            0
        }
    }
}
