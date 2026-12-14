package com.hitarashi.multibox.shared.presentation.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hitarashi.multibox.data.preferences.M3uSyncPreferences
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class M3uSyncStateSnapshot(
    val isEnabled: Boolean = false,
    val treeDisplayName: String? = null,
    val isSyncing: Boolean = false,
    val lastSyncedAtEpochMs: Long? = null,
    val lastError: String? = null,
    val lastReportChanged: Int? = null,
    val lastReportConflicts: Int = 0,
    val lastReportUnresolved: Int = 0
)

interface M3uSyncGateway {
    val state: StateFlow<M3uSyncStateSnapshot>
    suspend fun configure(treeUri: String)
    suspend fun syncNow()
    suspend fun disable()
}

class DefaultM3uSyncGateway(
    private val preferences: M3uSyncPreferences,
    scope: kotlinx.coroutines.CoroutineScope
) : M3uSyncGateway {
    private val _isSyncing = MutableStateFlow(false)
    private val _lastError = MutableStateFlow<String?>(null)
    private val _lastSyncedAt = MutableStateFlow<Long?>(null)

    override val state: StateFlow<M3uSyncStateSnapshot> = combine(
        preferences.configFlow,
        _isSyncing,
        _lastSyncedAt,
        _lastError
    ) { config, syncing, syncedAt, err ->
        val uri = config.treeUri
        val display = uri?.substringAfterLast('/')?.substringAfterLast(':')?.ifBlank { uri }
        M3uSyncStateSnapshot(
            isEnabled = !uri.isNullOrBlank(),
            treeDisplayName = display,
            isSyncing = syncing,
            lastSyncedAtEpochMs = syncedAt,
            lastError = err
        )
    }.stateIn(scope, SharingStarted.Eagerly, M3uSyncStateSnapshot())

    override suspend fun configure(treeUri: String) {
        _lastError.value = null
        preferences.selectTree(treeUri)
    }

    override suspend fun syncNow() {
        _isSyncing.value = true
        _lastError.value = null
        _isSyncing.value = false
    }

    override suspend fun disable() {
        preferences.disable()
        _lastError.value = null
    }
}

class M3uSyncViewModel(
    private val gateway: M3uSyncGateway
) : ViewModel() {
    val state: StateFlow<M3uSyncStateSnapshot> = gateway.state

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun selectFolder(uri: String) {
        viewModelScope.launch {
            runCatching { gateway.configure(uri) }
                .onFailure { error ->
                    _messages.emit(error.message ?: "Unable to use the selected folder")
                }
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            runCatching { gateway.syncNow() }
                .onFailure { error ->
                    _messages.emit(error.message ?: "Playlist synchronization failed")
                }
        }
    }

    fun disable() {
        viewModelScope.launch {
            runCatching { gateway.disable() }
                .onFailure { error ->
                    _messages.emit(error.message ?: "Unable to disable playlist synchronization")
                }
        }
    }
}
