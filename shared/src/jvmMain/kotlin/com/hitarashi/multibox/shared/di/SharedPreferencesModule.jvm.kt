package com.hitarashi.multibox.shared.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.hitarashi.multibox.data.preferences.MixPreferences
import com.hitarashi.multibox.data.preferences.createPreferencesDataStore
import java.io.File
import org.koin.core.module.Module
import org.koin.dsl.module

private fun jvmPreferencesDir(): File = File(
    System.getProperty("user.home") ?: ".",
    ".multibox/datastore"
).apply { mkdirs() }

internal actual fun platformPreferencesModule(): Module = module {
    single<DataStore<Preferences>> {
        createPreferencesDataStore {
            File(jvmPreferencesDir(), "settings.preferences_pb").absolutePath
        }
    }
    single {
        MixPreferences(
            dataStore = createPreferencesDataStore {
                File(jvmPreferencesDir(), "smart_mix.preferences_pb").absolutePath
            }
        )
    }
}
