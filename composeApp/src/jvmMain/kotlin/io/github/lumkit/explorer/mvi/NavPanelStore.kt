package io.github.lumkit.explorer.mvi

import java.io.Closeable
import java.nio.file.Files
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
import kotlin.io.path.absolutePathString

enum class NavPanelRoute(val route: String) {
    Root("root"),
    CurrentUser("current_user"),
    Desktop("desktop"),
    Downloads("downloads"),
}

fun String.toNavRoute(): NavPanelRoute? {
    return when (this) {
        NavPanelRoute.Root.route -> NavPanelRoute.Root
        NavPanelRoute.CurrentUser.route -> NavPanelRoute.CurrentUser
        NavPanelRoute.Desktop.route -> NavPanelRoute.Desktop
        NavPanelRoute.Downloads.route -> NavPanelRoute.Downloads
        else -> null
    }
}

data class NavPanelItem(
    val route: NavPanelRoute,
    val targetPath: String,
)

data class NavPanelState(
    val currentRoute: String = NavPanelRoute.Root.route,
    val currentUserLabel: String = "",
    val items: List<NavPanelItem> = emptyList(),
)

sealed interface NavPanelIntent {
    data object Initialize : NavPanelIntent
    data class RouteChanged(val route: String) : NavPanelIntent
}

class NavPanelStore(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(NavPanelState())
    private var initialized = false

    val state: StateFlow<NavPanelState> = _state.asStateFlow()

    fun dispatch(intent: NavPanelIntent) {
        when (intent) {
            NavPanelIntent.Initialize -> initialize()
            is NavPanelIntent.RouteChanged -> _state.update { it.copy(currentRoute = intent.route) }
        }
    }

    private fun initialize() {
        if (initialized) return
        initialized = true
        scope.launch {
            val userName = withContext(defaultDispatcher) {
                System.getProperty("user.name").orEmpty().ifBlank { "User" }
            }
            val userHome = withContext(ioDispatcher) {
                Path.of(System.getProperty("user.home").orEmpty())
            }
            val desktopPath = withContext(ioDispatcher) { userHome.resolve("Desktop") }
            val downloadsPath = withContext(ioDispatcher) { userHome.resolve("Downloads") }
            val items = withContext(ioDispatcher) {
                buildList {
                    add(NavPanelItem(NavPanelRoute.Root, Path.of("/").absolutePathString()))
                    add(NavPanelItem(NavPanelRoute.CurrentUser, userHome.toString()))
                    add(
                        NavPanelItem(
                            NavPanelRoute.Desktop,
                            if (Files.exists(desktopPath)) desktopPath.toString() else userHome.toString(),
                        ),
                    )
                    add(
                        NavPanelItem(
                            NavPanelRoute.Downloads,
                            if (Files.exists(downloadsPath)) downloadsPath.toString() else userHome.toString(),
                        ),
                    )
                }
            }
            _state.update {
                it.copy(
                    currentUserLabel = userName,
                    items = items,
                )
            }
        }
    }

    override fun close() {
        scope.cancel()
    }
}
