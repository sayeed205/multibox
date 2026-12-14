package com.hitarashi.multibox.shared.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.hitarashi.multibox.data.preferences.MixPreferences
import com.hitarashi.multibox.data.preferences.createPreferencesDataStore
import java.io.File
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformPreferencesModule(): Module = module {
    single<DataStore<Preferences>> {
        val appContext = get<Context>().applicationContext
        createPreferencesDataStore {
            File(appContext.filesDir, "datastore/settings.preferences_pb").apply { parentFile?.mkdirs() }.absolutePath
        }
    }
    single {
        val appContext = get<Context>().applicationContext
        MixPreferences(
            dataStore = createPreferencesDataStore {
                File(appContext.filesDir, "datastore/smart_mix.preferences_pb").apply { parentFile?.mkdirs() }.absolutePath
            }
        )
    }
}
