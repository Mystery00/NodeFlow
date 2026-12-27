package app.mystery0.nodeflow.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

class SearchHistoryStore(private val store: DataStore<Preferences>) {
    private val key = stringPreferencesKey("recent_search_queries")

    val recentQueries: Flow<List<String>> = store.data.map { read(it) }.distinctUntilChanged()

    suspend fun record(query: String) {
        val keyword = query.trim()
        if (keyword.isEmpty()) return
        store.edit { preferences ->
            val other = read(preferences).filterNot { it.equals(keyword, ignoreCase = true) }
            preferences[key] = Json.encodeToString(listOf(keyword) + other.take(14))
        }
    }

    suspend fun remove(query: String) {
        store.edit { preferences ->
            preferences[key] = Json.encodeToString(
                read(preferences).filterNot { it.equals(query.trim(), ignoreCase = true) },
            )
        }
    }

    suspend fun clearAll() {
        store.edit { it.remove(key) }
    }

    private fun read(preferences: Preferences): List<String> {
        val value = preferences[key] ?: return emptyList()
        return try {
            Json.decodeFromString<List<String>>(value)
        } catch (_: SerializationException) {
            emptyList()
        }
    }
}
