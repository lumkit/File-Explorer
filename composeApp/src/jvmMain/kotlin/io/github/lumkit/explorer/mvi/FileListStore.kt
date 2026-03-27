package io.github.lumkit.explorer.mvi

import io.github.lumkit.explorer.data.ExplorerFileRepository
import io.github.lumkit.explorer.data.ExplorerSettingsStore
import java.io.Closeable
import java.io.File
import java.nio.file.Path
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FileListVisitedPath(
    val label: String,
    val path: String,
)

data class FileListPageState(
    val route: NavPanelRoute,
    val rootPath: String = "",
    val currentPath: String = "",
    val entries: List<ExplorerFileItem> = emptyList(),
    val visitedPaths: List<FileListVisitedPath> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
)

data class FileListState(
    val currentRoute: NavPanelRoute = NavPanelRoute.Root,
    val displayMode: FileListDisplayMode = FileListDisplayMode.List,
    val pages: Map<NavPanelRoute, FileListPageState> = emptyMap(),
)

sealed interface FileListIntent {
    data class Initialize(
        val items: List<NavPanelItem>,
        val initialRoute: NavPanelRoute,
    ) : FileListIntent

    data class ActivateRoute(val route: NavPanelRoute) : FileListIntent
    data class OpenEntry(val route: NavPanelRoute, val entry: ExplorerFileItem) : FileListIntent
    data class NavigateToPath(val route: NavPanelRoute, val path: String) : FileListIntent
    data class SetDisplayMode(val mode: FileListDisplayMode) : FileListIntent
    data class AccessDenied(val route: NavPanelRoute, val message: String) : FileListIntent
}

class FileListStore(
    private val repository: ExplorerFileRepository = ExplorerFileRepository(),
    private val settingsStore: ExplorerSettingsStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(FileListState())
    private var initialized = false
    private var navItems: Map<NavPanelRoute, NavPanelItem> = emptyMap()

    val state: StateFlow<FileListState> = _state.asStateFlow()

    fun dispatch(intent: FileListIntent) {
        when (intent) {
            is FileListIntent.Initialize -> initialize(intent.items, intent.initialRoute)
            is FileListIntent.ActivateRoute -> activateRoute(intent.route)
            is FileListIntent.OpenEntry -> openEntry(intent.route, intent.entry)
            is FileListIntent.NavigateToPath -> loadPath(intent.route, intent.path)
            is FileListIntent.SetDisplayMode -> updateDisplayMode(intent.mode)
            is FileListIntent.AccessDenied -> setAccessDenied(intent.route, intent.message)
        }
    }

    private fun initialize(items: List<NavPanelItem>, initialRoute: NavPanelRoute) {
        if (items.isEmpty()) return
        navItems = items.associateBy { it.route }
        if (initialized) {
            activateRoute(initialRoute)
            return
        }
        initialized = true
        scope.launch {
            val settings = withContext(ioDispatcher) { settingsStore.read() }
            _state.update { it.copy(displayMode = settings.fileListDisplayMode) }
            activateRoute(initialRoute)
        }
    }

    private fun activateRoute(route: NavPanelRoute) {
        _state.update { it.copy(currentRoute = route) }
        val existing = _state.value.pages[route]
        val targetPath = navItems[route]?.targetPath
        if (existing == null && targetPath.isNullOrBlank()) {
            return
        }
        if (existing == null || existing.currentPath.isBlank()) {
            loadPath(route, targetPath.orEmpty())
        }
    }

    private fun openEntry(route: NavPanelRoute, entry: ExplorerFileItem) {
        if (!entry.isDirectory) return
        loadPath(route, entry.path)
    }

    private fun loadPath(route: NavPanelRoute, path: String) {
        val rootPath = navItems[route]?.targetPath.orEmpty()
        _state.update { state ->
            state.copy(
                pages = state.pages + (route to state.page(route).copy(
                    route = route,
                    rootPath = rootPath,
                    currentPath = if (path.isBlank()) rootPath else path,
                    isLoading = true,
                    errorMessage = null,
                )),
            )
        }
        scope.launch {
            val result = withContext(ioDispatcher) {
                runCatching {
                    val directory = repository.resolveDirectory(path.ifBlank { rootPath })
                    repository.ensureDirectoryReadable(directory)
                    val entries = repository.listEntries(
                        directory = directory,
                        showHidden = false,
                        sortMode = SortMode.NameAsc,
                    )
                    Pair(directory, entries)
                }
            }
            result.onSuccess { (directory, entries) ->
                val visitedPaths = withContext(defaultDispatcher) {
                    buildVisitedPaths(
                        rootPath = rootPath,
                        currentPath = directory.absolutePath,
                    )
                }
                _state.update { state ->
                    state.copy(
                        pages = state.pages + (route to FileListPageState(
                            route = route,
                            rootPath = rootPath,
                            currentPath = directory.absolutePath,
                            entries = entries,
                            visitedPaths = visitedPaths,
                            isLoading = false,
                        )),
                    )
                }
            }.onFailure { throwable ->
                _state.update { state ->
                    state.copy(
                        pages = state.pages + (route to state.page(route).copy(
                            route = route,
                            rootPath = rootPath,
                            isLoading = false,
                            errorMessage = throwable.message ?: "文件列表加载失败",
                        )),
                    )
                }
            }
        }
    }

    private fun updateDisplayMode(mode: FileListDisplayMode) {
        if (_state.value.displayMode == mode) return
        _state.update { it.copy(displayMode = mode) }
        scope.launch(ioDispatcher) {
            val settings = settingsStore.read()
            settingsStore.save(settings.copy(fileListDisplayMode = mode))
        }
    }

    private fun setAccessDenied(route: NavPanelRoute, message: String) {
        val rootPath = navItems[route]?.targetPath.orEmpty()
        _state.update { state ->
            state.copy(
                currentRoute = route,
                pages = state.pages + (route to state.page(route).copy(
                    route = route,
                    rootPath = rootPath,
                    currentPath = rootPath,
                    isLoading = false,
                    errorMessage = message,
                )),
            )
        }
    }

    override fun close() {
        scope.cancel()
    }

    private fun FileListState.page(route: NavPanelRoute): FileListPageState {
        return pages[route] ?: FileListPageState(route = route)
    }

    private fun buildVisitedPaths(
        rootPath: String,
        currentPath: String,
    ): List<FileListVisitedPath> {
        val normalizedRoot = Path.of(rootPath).normalize()
        val normalizedCurrent = Path.of(currentPath).normalize()
        if (normalizedRoot == normalizedCurrent) return emptyList()
        val relative = runCatching { normalizedRoot.relativize(normalizedCurrent) }.getOrNull()
            ?: return emptyList()
        var accumulated = normalizedRoot
        return relative.map { segment ->
            accumulated = accumulated.resolve(segment.toString())
            FileListVisitedPath(
                label = segment.toString(),
                path = accumulated.toString(),
            )
        }
    }
}
