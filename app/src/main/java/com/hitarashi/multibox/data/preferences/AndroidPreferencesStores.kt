package com.hitarashi.multibox.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

val Context.smartMixDataStore: DataStore<Preferences> by preferencesDataStore(name = "smart_mix")

/**
 * Synchronous read of the folder-cover-art opt-in for Coil fetchers and the ContentProvider
 * running off the main thread.
 */
fun readUseFolderAlbumArtBlocking(context: Context): Boolean = runBlocking {
    runCatching {
        context.applicationContext.dataStore.data.first()[UserPreferencesRepository.USE_FOLDER_ALBUM_ART_KEY]
    }.getOrNull() ?: false
}
