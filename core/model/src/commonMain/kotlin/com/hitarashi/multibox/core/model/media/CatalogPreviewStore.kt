package com.hitarashi.multibox.core.model.media

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update

class CatalogPreviewStore<Hit : Any, Model : Any>(
    private val keyOfHit: (Hit) -> String,
    private val buildModel: (key: String, hit: Hit?, existing: Model?) -> Model
) {
    private val hitsByKey = MutableStateFlow<Map<String, Hit>>(emptyMap())
    private val modelsFlow = MutableStateFlow<Map<String, Model>>(emptyMap())

    fun stageHit(hit: Hit): String {
        val key = keyOfHit(hit)
        hitsByKey.update { it + (key to hit) }
        if (modelsFlow.value[key] == null) {
            val initial = buildModel(key, hit, null)
            modelsFlow.update { it + (key to initial) }
        }
        return key
    }

    fun currentModel(key: String): Model? = modelsFlow.value[key]

    fun currentHit(key: String): Hit? = hitsByKey.value[key]

    fun clear() {
        hitsByKey.value = emptyMap()
        modelsFlow.value = emptyMap()
    }

    fun updateModel(key: String, transform: (Model) -> Model) {
        modelsFlow.update { current ->
            val prev = current[key] ?: return@update current
            current + (key to transform(prev))
        }
    }

    fun observeOrPreview(
        key: String,
        localFlow: Flow<Model?>,
        hasLocalEntity: suspend () -> Boolean,
        ensureLoaded: suspend () -> Unit
    ): Flow<Model?> =
        combine(localFlow, modelsFlow) { local, previews ->
            local ?: previews[key]
        }.onStart {
            if (key.isNotBlank() && !hasLocalEntity()) {
                ensureLoaded()
            }
        }

    suspend fun refresh(
        key: String,
        force: Boolean = true,
        isResolved: (Model) -> Boolean,
        canResolveWithoutHit: (String) -> Boolean = { false },
        fetchAndResolve: suspend (hit: Hit?, existing: Model?) -> Model?
    ): Result<Unit> = runCatching {
        val hit = hitsByKey.value[key]
        val existing = modelsFlow.value[key]
        if (!force && existing != null && isResolved(existing)) {
            return@runCatching
        }
        if (existing == null && hit == null && !canResolveWithoutHit(key)) {
            return@runCatching
        }
        if (existing == null && (hit != null || canResolveWithoutHit(key))) {
            val optimistic = buildModel(key, hit, null)
            modelsFlow.update { it + (key to optimistic) }
        }
        val resolved = fetchAndResolve(hit, existing) ?: return@runCatching
        modelsFlow.update { it + (key to resolved) }
    }
}
