package com.gitstore.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gitstore.app.domain.model.AppSettings
import com.gitstore.app.domain.model.DEFAULT_BACKEND_URL
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.gitStoreDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gitstore_settings"
)

class PreferencesStore(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val stringListSerializer = ListSerializer(String.serializer())

    private object Keys {
        val BACKEND_BASE_URL = stringPreferencesKey("backend_base_url")
        val USE_DIRECT_GITHUB = booleanPreferencesKey("use_direct_github")
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        val SEARCH_HISTORY = stringPreferencesKey("search_history_json")
    }

    val settingsFlow: Flow<AppSettings> = context.gitStoreDataStore.data.map { prefs ->
        val rawHistory = prefs[Keys.SEARCH_HISTORY]
        val history = if (rawHistory.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString(stringListSerializer, rawHistory) }
                .getOrDefault(emptyList())
        }
        AppSettings(
            backendBaseUrl = normalizeBaseUrl(prefs[Keys.BACKEND_BASE_URL] ?: DEFAULT_BACKEND_URL),
            useDirectGitHub = prefs[Keys.USE_DIRECT_GITHUB] ?: false,
            githubToken = prefs[Keys.GITHUB_TOKEN] ?: "",
            includePrereleases = prefs[Keys.INCLUDE_PRERELEASES] ?: false,
            searchHistory = history
        )
    }

    suspend fun updateBackendBaseUrl(url: String) {
        val normalized = normalizeBaseUrl(url)
        context.gitStoreDataStore.edit { prefs ->
            prefs[Keys.BACKEND_BASE_URL] = normalized
        }
    }

    suspend fun updateUseDirectGitHub(enabled: Boolean) {
        context.gitStoreDataStore.edit { prefs ->
            prefs[Keys.USE_DIRECT_GITHUB] = enabled
        }
    }

    suspend fun updateGithubToken(token: String) {
        context.gitStoreDataStore.edit { prefs ->
            prefs[Keys.GITHUB_TOKEN] = token.trim()
        }
    }

    suspend fun updateIncludePrereleases(include: Boolean) {
        context.gitStoreDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_PRERELEASES] = include
        }
    }

    suspend fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        context.gitStoreDataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.SEARCH_HISTORY])
            val updated = buildList {
                add(clean)
                current.filterTo(this) { !it.equals(clean, ignoreCase = true) }
            }.take(MAX_HISTORY_ITEMS)
            prefs[Keys.SEARCH_HISTORY] = json.encodeToString(stringListSerializer, updated)
        }
    }

    suspend fun removeSearchHistoryItem(query: String) {
        context.gitStoreDataStore.edit { prefs ->
            val current = decodeHistory(prefs[Keys.SEARCH_HISTORY])
            val updated = current.filterNot { it.equals(query, ignoreCase = true) }
            prefs[Keys.SEARCH_HISTORY] = json.encodeToString(stringListSerializer, updated)
        }
    }

    suspend fun clearSearchHistory() {
        context.gitStoreDataStore.edit { prefs ->
            prefs[Keys.SEARCH_HISTORY] = json.encodeToString(stringListSerializer, emptyList())
        }
    }

    private fun decodeHistory(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(stringListSerializer, raw) }
            .getOrDefault(emptyList())
    }

    companion object {
        private const val MAX_HISTORY_ITEMS = 15

        fun normalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return DEFAULT_BACKEND_URL
            val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "http://$trimmed"
            }
            return if (withScheme.endsWith('/')) withScheme else "$withScheme/"
        }
    }
}
