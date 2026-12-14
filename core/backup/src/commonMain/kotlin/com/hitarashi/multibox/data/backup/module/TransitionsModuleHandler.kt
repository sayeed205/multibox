package com.hitarashi.multibox.data.backup.module

import com.hitarashi.multibox.data.backup.model.BackupSection
import com.hitarashi.multibox.data.database.TransitionDao
import com.hitarashi.multibox.data.database.TransitionRuleEntity
import com.hitarashi.multibox.utils.platformIoDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Transition rules, as an array of [TransitionRuleEntity] (the shape every version reads).
 *
 * Each pair rule also carries its songs' metadata under [FROM_SONG]/[TO_SONG]: rules name songs
 * by MediaStore id, which differs on another device, so without it a restore elsewhere left
 * every custom transition pointing at songs that aren't there. Older versions ignore the extra
 * fields, and backups without them restore their ids unchanged.
 */
class TransitionsModuleHandler(
    private val transitionDao: TransitionDao,
    private val songResolver: BackupSongResolver,
    json: Json
) : BackupModuleHandler {

    private val backupJson = Json(json) {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

    override val section = BackupSection.TRANSITIONS

    override suspend fun export(): String = withContext(platformIoDispatcher) {
        val rules = transitionDao.getAllRulesOnce()
        val metadata = songResolver.metadataFor(rules.flatMap { listOfNotNull(it.fromTrackId, it.toTrackId) })
        val array = buildJsonArray {
            rules.forEach { rule ->
                val baseObj = backupJson.encodeToJsonElement(rule).jsonObject
                val enriched = buildJsonObject {
                    baseObj.forEach { (key, value) -> put(key, value) }
                    rule.fromTrackId?.let(metadata::get)?.let {
                        put(FROM_SONG, backupJson.encodeToJsonElement(it))
                    }
                    rule.toTrackId?.let(metadata::get)?.let {
                        put(TO_SONG, backupJson.encodeToJsonElement(it))
                    }
                }
                add(enriched)
            }
        }
        backupJson.encodeToString(JsonArray.serializer(), array)
    }

    override suspend fun countEntries(): Int = withContext(platformIoDispatcher) {
        transitionDao.getAllRulesOnce().size
    }

    // Rollback restores this device's own rules, so its ids need no matching.
    override suspend fun snapshot(): String = withContext(platformIoDispatcher) {
        backupJson.encodeToString(transitionDao.getAllRulesOnce())
    }

    override suspend fun restore(payload: String) = withContext(platformIoDispatcher) {
        val array = backupJson.parseToJsonElement(payload).jsonArray
        val remapped = remapSongIds(array)
        val rules: List<TransitionRuleEntity> = backupJson.decodeFromJsonElement(remapped)
        // Matching can fold two songs into one, or two rules onto the same pair.
        val valid = rules
            .filter { it.fromTrackId == null || it.fromTrackId != it.toTrackId }
            .distinctBy { Triple(it.playlistId, it.fromTrackId, it.toTrackId) }
        transitionDao.replaceAllRules(valid)
    }

    override suspend fun rollback(snapshot: String) = restore(snapshot)

    /**
     * Points each rule at this library's ids. A song the library can't match (not scanned yet,
     * or ambiguous) keeps its backup id: that is the old behaviour, and still right on the
     * device the backup came from.
     */
    private suspend fun remapSongIds(rules: JsonArray): JsonArray {
        val objects = rules.mapNotNull { it as? JsonObject }
        if (objects.none { FROM_SONG in it || TO_SONG in it }) return rules
        val library = songResolver.library()
        return JsonArray(
            objects.map { obj ->
                val updated = obj.toMutableMap()
                remap(updated, library, idField = "fromTrackId", songField = FROM_SONG)
                remap(updated, library, idField = "toTrackId", songField = TO_SONG)
                JsonObject(updated)
            }
        )
    }

    private fun remap(
        obj: MutableMap<String, kotlinx.serialization.json.JsonElement>,
        library: BackupSongResolver.Library,
        idField: String,
        songField: String
    ) {
        val meta = (obj.remove(songField) as? JsonObject)
            ?.let { runCatching { backupJson.decodeFromJsonElement<BackupSongMetadata>(it) }.getOrNull() }
            ?: return
        val id = (obj[idField] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return
        library.resolve(id, meta)?.let { obj[idField] = JsonPrimitive(it) }
    }

    private companion object {
        const val FROM_SONG = "fromSong"
        const val TO_SONG = "toSong"
    }
}
