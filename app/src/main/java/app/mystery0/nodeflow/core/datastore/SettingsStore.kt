package app.mystery0.nodeflow.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.PinnedHomeNode
import app.mystery0.nodeflow.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsStore(
    private val store: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.nodeFlowDataStore)

    val settings: Flow<AppSettings> = store.data.map { preferences ->
        val themeMode = preferences[Keys.themeMode]
            ?.let { value -> runCatching { ThemeMode.valueOf(value) }.getOrNull() }
            ?: ThemeMode.System
        AppSettings(
            themeMode = themeMode,
            dynamicColor = preferences[Keys.dynamicColor] ?: true,
            pinnedHomeNode = preferences[Keys.pinnedHomeNodeName]
                ?.takeIf { it.isNotBlank() }
                ?.let { name ->
                    PinnedHomeNode(
                        name = name,
                        title = preferences[Keys.pinnedHomeNodeTitle]
                            ?.takeIf { it.isNotBlank() }
                            ?: name,
                        avatarUrl = preferences[Keys.pinnedHomeNodeAvatarUrl]
                            ?.takeIf { it.isNotBlank() },
                    )
                },
            customImageHosts = decodeCustomImageHosts(preferences[Keys.customImageHosts]),
            replyImageHost = preferences[Keys.replyImageHost] ?: "v2ex",
            showMemberTags = preferences[Keys.showMemberTags] ?: true,
            echEnabled = preferences[Keys.echEnabled] ?: false,
            echPreferredIp = preferences[Keys.echPreferredIp].orEmpty(),
            echFallbackDns = preferences[Keys.echFallbackDns].orEmpty(),
            notificationReminder = preferences[Keys.notificationReminder] ?: false,
        )
    }

    suspend fun setThemeMode(themeMode: ThemeMode) {
        store.edit { preferences ->
            preferences[Keys.themeMode] = themeMode.name
        }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        store.edit { preferences ->
            preferences[Keys.dynamicColor] = enabled
        }
    }

    suspend fun setPinnedHomeNode(node: PinnedHomeNode?) {
        store.edit { preferences ->
            if (node == null) {
                preferences.remove(Keys.pinnedHomeNodeName)
                preferences.remove(Keys.pinnedHomeNodeTitle)
                preferences.remove(Keys.pinnedHomeNodeAvatarUrl)
            } else {
                preferences[Keys.pinnedHomeNodeName] = node.name
                preferences[Keys.pinnedHomeNodeTitle] = node.title
                node.avatarUrl
                    ?.takeIf { it.isNotBlank() }
                    ?.let { preferences[Keys.pinnedHomeNodeAvatarUrl] = it }
                    ?: preferences.remove(Keys.pinnedHomeNodeAvatarUrl)
            }
        }
    }

    suspend fun setReplyImageHost(hostId: String) {
        store.edit { preferences ->
            preferences[Keys.replyImageHost] = hostId
        }
    }

    suspend fun setShowMemberTags(enabled: Boolean) {
        store.edit { preferences ->
            preferences[Keys.showMemberTags] = enabled
        }
    }

    suspend fun setNotificationReminder(enabled: Boolean) {
        store.edit { preferences ->
            preferences[Keys.notificationReminder] = enabled
        }
    }

    suspend fun setCustomImageHosts(hosts: List<String>) {
        store.edit { preferences ->
            if (hosts.isEmpty()) {
                preferences.remove(Keys.customImageHosts)
            } else {
                preferences[Keys.customImageHosts] = encodeCustomImageHosts(hosts)
            }
        }
    }

    suspend fun setEchEnabled(enabled: Boolean) {
        store.edit { it[Keys.echEnabled] = enabled }
    }

    suspend fun setEchFallbackDns(server: String) {
        store.edit { it[Keys.echFallbackDns] = server }
    }

    suspend fun setEchPreferredIp(ip: String) {
        store.edit { it[Keys.echPreferredIp] = ip.trim() }
    }

    private object Keys {
        val echPreferredIp = stringPreferencesKey("ech_preferred_ip")
        val echEnabled = booleanPreferencesKey("ech_enabled")
        val echFallbackDns = stringPreferencesKey("ech_fallback_dns")
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val pinnedHomeNodeName = stringPreferencesKey("pinned_home_node_name")
        val pinnedHomeNodeTitle = stringPreferencesKey("pinned_home_node_title")
        val pinnedHomeNodeAvatarUrl = stringPreferencesKey("pinned_home_node_avatar_url")
        val customImageHosts = stringPreferencesKey("custom_image_hosts")
        val replyImageHost = stringPreferencesKey("reply_image_host")
        val showMemberTags = booleanPreferencesKey("polish_member_tags_enabled")
        val notificationReminder = booleanPreferencesKey("notification_reminder")
    }
}

/** 域名列表 ↔ DataStore 字符串的序列化，换行分隔。 */
internal fun encodeCustomImageHosts(hosts: List<String>): String = hosts.joinToString("\n")

internal fun decodeCustomImageHosts(raw: String?): List<String> =
    raw.orEmpty().split('\n').map(String::trim).filter(String::isNotEmpty)
