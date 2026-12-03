package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.countdownPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "countdown_preferences"
)

data class UserPreferences(
    val darkMode: Boolean = false,
    val sortOption: SortOption = SortOption.SOONEST,
    val filterOption: FilterOption = FilterOption.ALL,
    val useLocalMode: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val SORT_OPTION = stringPreferencesKey("sort_option")
        val FILTER_OPTION = stringPreferencesKey("filter_option")
        val USE_LOCAL_MODE = booleanPreferencesKey("use_local_mode")
    }

    val preferencesFlow: Flow<UserPreferences> =
        context.countdownPreferencesDataStore.data.map { prefs ->
            UserPreferences(
                darkMode = prefs[Keys.DARK_MODE] ?: false,
                sortOption = SortOption.fromKey(prefs[Keys.SORT_OPTION]),
                filterOption = FilterOption.fromKey(prefs[Keys.FILTER_OPTION]),
                useLocalMode = prefs[Keys.USE_LOCAL_MODE] ?: false
            )
        }

    suspend fun setDarkMode(enabled: Boolean) {
        context.countdownPreferencesDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun setSortOption(option: SortOption) {
        context.countdownPreferencesDataStore.edit { prefs ->
            prefs[Keys.SORT_OPTION] = option.key
        }
    }

    suspend fun setFilterOption(option: FilterOption) {
        context.countdownPreferencesDataStore.edit { prefs ->
            prefs[Keys.FILTER_OPTION] = option.key
        }
    }

    suspend fun setUseLocalMode(enabled: Boolean) {
        context.countdownPreferencesDataStore.edit { prefs ->
            prefs[Keys.USE_LOCAL_MODE] = enabled
        }
    }
}
