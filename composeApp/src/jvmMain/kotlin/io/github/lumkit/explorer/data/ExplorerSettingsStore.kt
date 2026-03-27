package io.github.lumkit.explorer.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.lumkit.explorer.mvi.ExplorerSettings
import io.github.lumkit.explorer.mvi.FileListDisplayMode
import io.github.lumkit.explorer.mvi.SortMode
import io.github.lumkit.explorer.ui.theme.ExplorerDesign
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import okio.Path.Companion.toPath

class ExplorerSettingsStore(
    settingsDirectory: Path = defaultSettingsDirectory(),
) {
    private val json = Json
    private val dataStore: DataStore<Preferences>

    init {
        Files.createDirectories(settingsDirectory)
        val settingsPath = settingsDirectory.resolve("explorer.preferences_pb")
            .toAbsolutePath()
            .normalize()
        dataStore = dataStoreFor(settingsPath)
    }

    val settings: Flow<ExplorerSettings> = dataStore.data.map { preferences ->
        ExplorerSettings(
            showHidden = preferences[showHiddenKey] ?: false,
            isDarkTheme = preferences[isDarkThemeKey] ?: false,
            width = preferences[widthKey] ?: 800,
            height = preferences[heightKey] ?: 600,
            fileListDisplayMode = preferences[fileListDisplayModeKey]
                ?.let { value -> runCatching { FileListDisplayMode.valueOf(value) }.getOrNull() }
                ?: FileListDisplayMode.List,
            sortMode = preferences[sortModeKey]
                ?.let { value -> runCatching { SortMode.valueOf(value) }.getOrNull() }
                ?: SortMode.NameAsc,
            lastOpenedDirectory = preferences[lastOpenedDirectoryKey].orEmpty(),
            recentDirectories = preferences[recentDirectoriesKey]
                ?.let { value -> runCatching { json.decodeFromString<List<String>>(value) }.getOrNull() }
                .orEmpty(),
            navPanelWidth = (preferences[navPanelWidthKey] ?: 312f).coerceIn(
                ExplorerDesign.NAV_PANEL_MIN_WIDTH,
                ExplorerDesign.NAV_PANEL_MAX_WIDTH
            ),
            securityScopedBookmarks = preferences[securityScopedBookmarksKey]
                ?.let { value -> runCatching { json.decodeFromString<Map<String, String>>(value) }.getOrNull() }
                .orEmpty(),
        )
    }

    suspend fun read(): ExplorerSettings = settings.first()

    suspend fun save(settings: ExplorerSettings) {
        dataStore.edit { preferences ->
            preferences[showHiddenKey] = settings.showHidden
            preferences[isDarkThemeKey] = settings.isDarkTheme
            preferences[widthKey] = settings.width
            preferences[heightKey] = settings.height
            preferences[fileListDisplayModeKey] = settings.fileListDisplayMode.name
            preferences[sortModeKey] = settings.sortMode.name
            preferences[lastOpenedDirectoryKey] = settings.lastOpenedDirectory
            preferences[recentDirectoriesKey] = json.encodeToString(settings.recentDirectories)
            preferences[navPanelWidthKey] = settings.navPanelWidth
            preferences[securityScopedBookmarksKey] = json.encodeToString(settings.securityScopedBookmarks)
        }
    }

    fun updateRecentDirectories(
        current: List<String>,
        newPath: String,
    ): List<String> {
        return listOf(newPath) + current.filterNot { it == newPath }
            .take(maxRecentDirectoryCount - 1)
    }

    private companion object {
        val dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val dataStores = mutableMapOf<Path, DataStore<Preferences>>()
        val showHiddenKey = booleanPreferencesKey("show_hidden")
        val isDarkThemeKey = booleanPreferencesKey("is_dark_theme")
        val widthKey = intPreferencesKey("window_width")
        val heightKey = intPreferencesKey("window_height")
        val fileListDisplayModeKey = stringPreferencesKey("file_list_display_mode")
        val sortModeKey = stringPreferencesKey("sort_mode")
        val lastOpenedDirectoryKey = stringPreferencesKey("last_opened_directory")
        val recentDirectoriesKey = stringPreferencesKey("recent_directories")
        val navPanelWidthKey = floatPreferencesKey("nav_panel_width")
        val securityScopedBookmarksKey = stringPreferencesKey("security_scoped_bookmarks")

        const val maxRecentDirectoryCount = 6

        fun dataStoreFor(path: Path): DataStore<Preferences> {
            return synchronized(dataStores) {
                dataStores.getOrPut(path) {
                    PreferenceDataStoreFactory.createWithPath(scope = dataStoreScope) {
                        path.toString().toPath()
                    }
                }
            }
        }

        fun defaultSettingsDirectory(): Path {
            val home = System.getProperty("user.home").orEmpty()
            return Path.of(home, ".lumkit", "file-explorer")
        }
    }
}
