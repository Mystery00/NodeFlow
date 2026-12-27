package app.mystery0.nodeflow.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test

class SearchHistoryStoreTest {
    @Test
    fun trimsDeduplicatesAndDropsOldestWithoutChangingOtherPreferences() = runTest {
        val data = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                transform(data.value).also { data.value = it }
        }
        val other = stringPreferencesKey("other")
        data.edit { it[other] = "keep" }
        val store = SearchHistoryStore(data)
        (1..16).forEach { store.record("Q$it") }
        store.record("  q4  ")
        store.record("  ")
        val remaining = (16 downTo 2).filterNot { it == 4 }.map { "Q$it" }
        assertThat(store.recentQueries.first()).containsExactlyElementsIn(listOf("q4") + remaining).inOrder()
        store.remove("Q4")
        assertThat(store.recentQueries.first()).containsExactlyElementsIn(remaining).inOrder()
        store.record("多行\n关键词")
        assertThat(store.recentQueries.first().first()).isEqualTo("多行\n关键词")
        store.clearAll()
        assertThat(store.recentQueries.first()).isEmpty()
        assertThat(data.data.first()[other]).isEqualTo("keep")
    }
}
