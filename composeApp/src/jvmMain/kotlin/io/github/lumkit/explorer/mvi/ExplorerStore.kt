package io.github.lumkit.explorer.mvi

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.lumkit.explorer.data.ExplorerFileRepository
import io.github.lumkit.explorer.data.ExplorerSettingsStore
import java.io.Closeable
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ExplorerStore(
    private val repository: ExplorerFileRepository = ExplorerFileRepository(),
    private val settingsStore: ExplorerSettingsStore = ExplorerSettingsStore(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(ExplorerState())
    private var refreshJob: Job? = null
    private var initialized = false

    val state: StateFlow<ExplorerState> = _state.asStateFlow()

    fun dispatch(intent: ExplorerIntent) {
        when (intent) {
            ExplorerIntent.Initialize -> initialize()
            is ExplorerIntent.OpenDirectory -> openDirectory(intent.path)
            is ExplorerIntent.ToggleDirectory -> toggleDirectory(intent.path)
            is ExplorerIntent.SelectEntry -> selectEntry(intent.path)
            ExplorerIntent.ToggleShowHidden -> updateSettings {
                copy(showHidden = !showHidden)
            }
            is ExplorerIntent.SetSortMode -> updateSettings {
                copy(sortMode = intent.sortMode)
            }
            ExplorerIntent.NavigateUp -> navigateUp()
            ExplorerIntent.Refresh -> refreshCurrentDirectory()
            ExplorerIntent.ClearError -> _state.update { it.copy(errorMessage = null) }
        }
    }

    private fun initialize() {
        if (initialized) return
        initialized = true
        scope.launch {
            val settings = withContext(ioDispatcher) { settingsStore.read() }
            val initialDirectory = repository.resolveDirectory(settings.lastOpenedDirectory)
            val expandedPaths = repository.ancestorPaths(initialDirectory)
            _state.update {
                it.copy(
                    showHidden = settings.showHidden,
                    isDarkTheme = settings.isDarkTheme,
                    windowWidth = settings.width,
                    windowHeight = settings.height,
                    fileListDisplayMode = settings.fileListDisplayMode,
                    sortMode = settings.sortMode,
                    recentDirectories = settings.recentDirectories,
                    navPanelWidth = settings.navPanelWidth,
                    securityScopedBookmarks = settings.securityScopedBookmarks,
                    currentDirectoryPath = initialDirectory.absolutePath,
                    expandedPaths = expandedPaths,
                )
            }
            refreshCurrentDirectory()
        }
    }

    private fun openDirectory(path: String) {
        val directory = repository.resolveDirectory(path)
        val nextExpandedPaths = _state.value.expandedPaths + repository.ancestorPaths(directory)
        _state.update {
            it.copy(
                currentDirectoryPath = directory.absolutePath,
                selectedEntryPath = null,
                selectedEntry = null,
                expandedPaths = nextExpandedPaths,
            )
        }
        persistCurrentSettings(directory.absolutePath)
        refreshCurrentDirectory()
    }

    private fun toggleDirectory(path: String) {
        val nextExpandedPaths = _state.value.expandedPaths.toMutableSet()
        if (!nextExpandedPaths.add(path)) {
            nextExpandedPaths.remove(path)
        }
        _state.update { it.copy(expandedPaths = nextExpandedPaths) }
        refreshCurrentDirectory()
    }

    private fun selectEntry(path: String) {
        val file = File(path)
        if (file.isDirectory) {
            openDirectory(file.absolutePath)
            return
        }
        _state.update {
            it.copy(
                selectedEntryPath = file.absolutePath,
                selectedEntry = repository.loadFileDetails(file.absolutePath),
            )
        }
    }

    private fun navigateUp() {
        val parent = File(_state.value.currentDirectoryPath).parentFile ?: return
        openDirectory(parent.absolutePath)
    }

    private fun updateSettings(transform: ExplorerSettings.() -> ExplorerSettings) {
        val currentState = _state.value
        val updatedSettings = currentState.toSettings().transform()
        _state.update {
            it.copy(
                showHidden = updatedSettings.showHidden,
                isDarkTheme = updatedSettings.isDarkTheme,
                fileListDisplayMode = updatedSettings.fileListDisplayMode,
                sortMode = updatedSettings.sortMode,
                recentDirectories = updatedSettings.recentDirectories,
                navPanelWidth = updatedSettings.navPanelWidth,
                securityScopedBookmarks = updatedSettings.securityScopedBookmarks,
            )
        }
        persistSettings(updatedSettings)
        refreshCurrentDirectory()
    }

    private fun refreshCurrentDirectory() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val snapshot = _state.value
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            val result = withContext(ioDispatcher) {
                runCatching {
                    val currentDirectory = repository.resolveDirectory(snapshot.currentDirectoryPath)
                    val treeNodes = repository.buildTree(
                        currentDirectory = currentDirectory,
                        expandedPaths = snapshot.expandedPaths + repository.ancestorPaths(currentDirectory),
                        showHidden = snapshot.showHidden,
                    )
                    val entries = repository.listEntries(
                        directory = currentDirectory,
                        showHidden = snapshot.showHidden,
                        sortMode = snapshot.sortMode,
                    )
                    val selectedEntry = snapshot.selectedEntryPath
                        ?.takeIf { File(it).exists() }
                        ?.let(repository::loadFileDetails)
                    Triple(currentDirectory, treeNodes, entries) to selectedEntry
                }
            }
            result.onSuccess { (payload, selectedEntry) ->
                val (currentDirectory, treeNodes, entries) = payload
                _state.update {
                    it.copy(
                        isLoading = false,
                        currentDirectoryPath = currentDirectory.absolutePath,
                        treeNodes = treeNodes,
                        entries = entries,
                        selectedEntry = selectedEntry,
                        expandedPaths = snapshot.expandedPaths + repository.ancestorPaths(currentDirectory),
                    )
                }
            }.onFailure { throwable ->
                _state.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = throwable.message ?: "目录加载失败",
                    )
                }
            }
        }
    }

    private fun persistCurrentSettings(directoryPath: String) {
        val current = _state.value.toSettings()
        val updated = current.copy(
            lastOpenedDirectory = directoryPath,
            recentDirectories = settingsStore.updateRecentDirectories(
                current = current.recentDirectories,
                newPath = directoryPath,
            ),
        )
        _state.update { it.copy(recentDirectories = updated.recentDirectories) }
        persistSettings(updated)
    }

    private fun persistSettings(settings: ExplorerSettings) {
        scope.launch(ioDispatcher) {
            settingsStore.save(settings)
        }
    }

    private fun ExplorerState.toSettings(): ExplorerSettings {
        return ExplorerSettings(
            showHidden = showHidden,
            isDarkTheme = isDarkTheme,
            width = windowWidth,
            height = windowHeight,
            fileListDisplayMode = fileListDisplayMode,
            sortMode = sortMode,
            lastOpenedDirectory = currentDirectoryPath,
            recentDirectories = recentDirectories,
            navPanelWidth = navPanelWidth,
            securityScopedBookmarks = securityScopedBookmarks,
        )
    }

    override fun close() {
        refreshJob?.cancel()
        scope.cancel()
    }
}

val LocalExplorerSettingsStore = staticCompositionLocalOf<ExplorerSettingsStore> {
    error("ExplorerSettingsStore has not been provided")
}
val LocalExplorerSettings = staticCompositionLocalOf<ExplorerSettings> {
    error("ExplorerSettings has not been provided")
}
