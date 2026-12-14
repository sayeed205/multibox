package com.hitarashi.multibox.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import okio.Path.Companion.toPath

fun createPreferencesDataStore(produceFilePath: () -> String): DataStore<Preferences> =
    PreferenceDataStoreFactory.createWithPath { produceFilePath().toPath() }
