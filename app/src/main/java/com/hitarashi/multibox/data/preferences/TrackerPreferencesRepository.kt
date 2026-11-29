package com.hitarashi.multibox.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.hitarashi.multibox.core.clients.MediaTrackerProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class TrackerProviderPreferences(
    val scrobbleEnabled: Boolean = true,
    val pushWatchedEnabled: Boolean = true,
    val twoWayWatchedPull: Boolean = true,
    val watchlistSyncEnabled: Boolean = true,
    val ratingSyncEnabled: Boolean = true
)

/**
 * Per-provider scrobble and sync toggles for Trakt, Simkl, MDBList, and AniList.
 * UI exposes only the switches matching each provider's [MediaTrackerProvider.capabilities].
 */
@Singleton
class TrackerPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    fun preferencesFlow(provider: MediaTrackerProvider): Flow<TrackerProviderPreferences> =
        dataStore.data.map { prefs -> readFromPreferences(prefs, provider) }

    val allPreferencesFlow: Flow<Map<MediaTrackerProvider, TrackerProviderPreferences>> =
        dataStore.data.map { prefs ->
            MediaTrackerProvider.entries.associateWith { provider ->
                readFromPreferences(prefs, provider)
            }
        }

    suspend fun getPreferences(provider: MediaTrackerProvider): TrackerProviderPreferences =
        readFromPreferences(dataStore.data.first(), provider)

    suspend fun setScrobbleEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        dataStore.edit { it[scrobbleKey(provider)] = enabled }
    }

    suspend fun setPushWatchedEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        dataStore.edit { it[pushWatchedKey(provider)] = enabled }
    }

    suspend fun setTwoWayWatchedPull(provider: MediaTrackerProvider, enabled: Boolean) {
        dataStore.edit { it[pullWatchedKey(provider)] = enabled }
    }

    suspend fun setWatchlistSyncEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        dataStore.edit { it[watchlistSyncKey(provider)] = enabled }
    }

    suspend fun setRatingSyncEnabled(provider: MediaTrackerProvider, enabled: Boolean) {
        dataStore.edit { it[ratingSyncKey(provider)] = enabled }
    }

    private fun readFromPreferences(
        prefs: Preferences,
        provider: MediaTrackerProvider
    ): TrackerProviderPreferences {
        val caps = provider.capabilities
        return TrackerProviderPreferences(
            scrobbleEnabled = caps.supportsScrobble && (prefs[scrobbleKey(provider)] ?: true),
            pushWatchedEnabled = caps.supportsWatchedPush && (prefs[pushWatchedKey(provider)] ?: true),
            twoWayWatchedPull = caps.supportsTwoWayWatchedPull && (prefs[pullWatchedKey(provider)] ?: true),
            watchlistSyncEnabled = caps.supportsWatchlistSync && (prefs[watchlistSyncKey(provider)] ?: true),
            ratingSyncEnabled = caps.supportsRatingSync && (prefs[ratingSyncKey(provider)] ?: true)
        )
    }

    private fun scrobbleKey(p: MediaTrackerProvider) = booleanPreferencesKey("tracker_${p.id}_scrobble")
    private fun pushWatchedKey(p: MediaTrackerProvider) = booleanPreferencesKey("tracker_${p.id}_push_watched")
    private fun pullWatchedKey(p: MediaTrackerProvider) = booleanPreferencesKey("tracker_${p.id}_pull_watched")
    private fun watchlistSyncKey(p: MediaTrackerProvider) = booleanPreferencesKey("tracker_${p.id}_watchlist_sync")
    private fun ratingSyncKey(p: MediaTrackerProvider) = booleanPreferencesKey("tracker_${p.id}_rating_sync")
}
