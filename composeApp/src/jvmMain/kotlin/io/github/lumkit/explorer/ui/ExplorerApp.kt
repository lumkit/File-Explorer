package io.github.lumkit.explorer.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import fileexplorer.composeapp.generated.resources.*
import io.github.lumkit.explorer.LocalCaptionBarInsets
import io.github.lumkit.explorer.common.component.RadioRow
import io.github.lumkit.explorer.common.component.SearchRow
import io.github.lumkit.explorer.common.component.Tab
import io.github.lumkit.explorer.common.util.MacOsSecurityScopedBookmarks
import io.github.lumkit.explorer.common.util.logD
import io.github.lumkit.explorer.mvi.*
import io.github.lumkit.explorer.ui.theme.ExplorerDesign
import io.github.lumkit.explorer.ui.theme.ExplorerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.Cursor
import java.io.File

@Composable
fun ExplorerApp() {
    ExplorerTheme {
        val settingsStore = LocalExplorerSettingsStore.current
        val settings = LocalExplorerSettings.current
        val navController = rememberNavController()
        val scope = rememberCoroutineScope()
        val currentBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = currentBackStackEntry?.destination?.route?.toNavRoute() ?: NavPanelRoute.Root
        val requestDirectoryAccessText = stringResource(Res.string.request_directory_access)
        val permissionDeniedText = stringResource(Res.string.error_directory_permission_denied)
        val navPanelStore = remember { NavPanelStore() }
        val navPanelState by navPanelStore.state.collectAsState()
        val fileListStore = remember(settingsStore) { FileListStore(settingsStore = settingsStore) }
        val fileListState by fileListStore.state.collectAsState()
        suspend fun ensurePathAccess(path: String): MacOsSecurityScopedBookmarks.AccessResult {
            val file = File(path)
            if (file.canRead() || file.canWrite()) {
                return MacOsSecurityScopedBookmarks.AccessResult(
                    granted = true,
                    resolvedPath = path,
                )
            }
            val latestSettings = withContext(Dispatchers.IO) { settingsStore.read() }
            val accessResult = MacOsSecurityScopedBookmarks.ensureDirectoryAccess(
                targetPath = path,
                dialogTitle = requestDirectoryAccessText,
                existingBookmarkBase64 = latestSettings.securityScopedBookmarks[path],
            )
            accessResult.bookmarkBase64?.let { bookmark ->
                withContext(Dispatchers.IO) {
                    val refreshed = settingsStore.read()
                    settingsStore.save(
                        refreshed.copy(
                            securityScopedBookmarks = refreshed.securityScopedBookmarks + ((accessResult.resolvedPath ?: path) to bookmark),
                        ),
                    )
                }
            }
            return accessResult
        }

        LaunchedEffect(Unit) {
            navPanelStore.dispatch(NavPanelIntent.Initialize)
        }
        LaunchedEffect(currentRoute) {
            navPanelStore.dispatch(NavPanelIntent.RouteChanged(currentRoute.route))
        }
        LaunchedEffect(navPanelState.items, currentRoute) {
            fileListStore.dispatch(
                FileListIntent.Initialize(
                    items = navPanelState.items,
                    initialRoute = currentRoute,
                ),
            )
            if (navPanelState.items.isNotEmpty()) {
                fileListStore.dispatch(FileListIntent.ActivateRoute(currentRoute))
            }
        }
        DisposableEffect(navPanelStore, fileListStore) {
            onDispose {
                navPanelStore.close()
                fileListStore.close()
            }
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ExplorerTheme.colorScheme.background,
        ) {
            ExplorerScaffold(
                naviPanel = {
                    NavPanel(
                        state = navPanelState,
                        onNavigate = { item ->
                            scope.launch {
                                val accessResult = ensurePathAccess(item.targetPath)

                                if (accessResult.granted) {
                                    navController.navigate(item.route.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                } else {
                                    fileListStore.dispatch(
                                        FileListIntent.AccessDenied(
                                            route = item.route,
                                            message = accessResult.errorMessage ?: permissionDeniedText,
                                        ),
                                    )
                                    navController.navigate(item.route.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            }
                        },
                    )
                },
                topPanel = {
                    TopPanel(
                        currentRoute = currentRoute,
                        navPanelState = navPanelState,
                        pageState = fileListState.pages[currentRoute] ?: FileListPageState(route = currentRoute),
                        onNavigateToPath = { path ->
                            scope.launch {
                                val accessResult = ensurePathAccess(path)
                                if (accessResult.granted) {
                                    fileListStore.dispatch(FileListIntent.NavigateToPath(currentRoute, path))
                                } else {
                                    fileListStore.dispatch(
                                        FileListIntent.AccessDenied(
                                            route = currentRoute,
                                            message = accessResult.errorMessage ?: permissionDeniedText,
                                        ),
                                    )
                                }
                            }
                        },
                    )
                },
                content = {
                    NavHost(
                        navController = navController,
                        startDestination = NavPanelRoute.Root.route,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        composable(route = NavPanelRoute.Root.route) {
                            FileListPage(
                                pageState = fileListState.pages[NavPanelRoute.Root] ?: FileListPageState(route = NavPanelRoute.Root),
                                displayMode = fileListState.displayMode,
                                onDisplayModeChange = { fileListStore.dispatch(FileListIntent.SetDisplayMode(it)) },
                                onEntryClick = { entry ->
                                    fileListStore.dispatch(FileListIntent.OpenEntry(NavPanelRoute.Root, entry))
                                },
                            )
                        }
                        composable(route = NavPanelRoute.CurrentUser.route) {
                            FileListPage(
                                pageState = fileListState.pages[NavPanelRoute.CurrentUser] ?: FileListPageState(route = NavPanelRoute.CurrentUser),
                                displayMode = fileListState.displayMode,
                                onDisplayModeChange = { fileListStore.dispatch(FileListIntent.SetDisplayMode(it)) },
                                onEntryClick = { entry ->
                                    scope.launch {
                                        val accessResult = ensurePathAccess(entry.path)
                                        if (accessResult.granted) {
                                            fileListStore.dispatch(FileListIntent.OpenEntry(NavPanelRoute.CurrentUser, entry))
                                        } else {
                                            fileListStore.dispatch(
                                                FileListIntent.AccessDenied(
                                                    route = NavPanelRoute.CurrentUser,
                                                    message = accessResult.errorMessage ?: permissionDeniedText,
                                                ),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                        composable(route = NavPanelRoute.Desktop.route) {
                            FileListPage(
                                pageState = fileListState.pages[NavPanelRoute.Desktop] ?: FileListPageState(route = NavPanelRoute.Desktop),
                                displayMode = fileListState.displayMode,
                                onDisplayModeChange = { fileListStore.dispatch(FileListIntent.SetDisplayMode(it)) },
                                onEntryClick = { entry ->
                                    scope.launch {
                                        val accessResult = ensurePathAccess(entry.path)
                                        if (accessResult.granted) {
                                            fileListStore.dispatch(FileListIntent.OpenEntry(NavPanelRoute.Desktop, entry))
                                        } else {
                                            fileListStore.dispatch(
                                                FileListIntent.AccessDenied(
                                                    route = NavPanelRoute.Desktop,
                                                    message = accessResult.errorMessage ?: permissionDeniedText,
                                                ),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                        composable(route = NavPanelRoute.Downloads.route) {
                            FileListPage(
                                pageState = fileListState.pages[NavPanelRoute.Downloads] ?: FileListPageState(route = NavPanelRoute.Downloads),
                                displayMode = fileListState.displayMode,
                                onDisplayModeChange = { fileListStore.dispatch(FileListIntent.SetDisplayMode(it)) },
                                onEntryClick = { entry ->
                                    scope.launch {
                                        val accessResult = ensurePathAccess(entry.path)
                                        if (accessResult.granted) {
                                            fileListStore.dispatch(FileListIntent.OpenEntry(NavPanelRoute.Downloads, entry))
                                        } else {
                                            fileListStore.dispatch(
                                                FileListIntent.AccessDenied(
                                                    route = NavPanelRoute.Downloads,
                                                    message = accessResult.errorMessage ?: permissionDeniedText,
                                                ),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExplorerScaffold(
    naviPanel: @Composable () -> Unit,
    topPanel: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val settingsStore = LocalExplorerSettingsStore.current
    val settings = LocalExplorerSettings.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    var navPanelWidth by remember {
        mutableStateOf(
            settings.navPanelWidth.coerceIn(
                ExplorerDesign.NAV_PANEL_MIN_WIDTH,
                ExplorerDesign.NAV_PANEL_MAX_WIDTH
            ).dp
        )
    }

    Row(
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(navPanelWidth)
                .background(ExplorerTheme.colorScheme.surface),
        ) {
            naviPanel()
        }
        Box(
            modifier = Modifier.width(8.dp)
                .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = {
                            scope.launch {
                                logD("navPanelWidth: $navPanelWidth.value")
                                val currentSettings = settingsStore.read()
                                settingsStore.save(
                                    currentSettings.copy(
                                        navPanelWidth = navPanelWidth.value,
                                    ),
                                )
                            }
                        },
                    ) { change, dragAmount ->
                        change.consume()
                        val deltaDp = with(density) { dragAmount.x.toDp().value }
                        val nextWidth = (navPanelWidth.value + deltaDp).coerceIn(
                            ExplorerDesign.NAV_PANEL_MIN_WIDTH,
                            ExplorerDesign.NAV_PANEL_MAX_WIDTH,
                        )
                        navPanelWidth = nextWidth.dp
                    }
                },
            contentAlignment = Alignment.TopEnd
        ) {
            VerticalDivider(
                modifier = Modifier.fillMaxHeight(),
                thickness = 1.dp,
                color = ExplorerTheme.colorScheme.outline,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ExplorerTheme.colorScheme.surfaceVariant),
            ) {
                topPanel()
            }
            HorizontalDivider(
                modifier = Modifier.fillMaxWidth(),
                thickness = 1.dp,
                color = ExplorerTheme.colorScheme.outline,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize(),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun NavPanel(
    state: NavPanelState,
    onNavigate: (NavPanelItem) -> Unit,
) {
    val insets = LocalCaptionBarInsets.current

    Column(
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(insets)
                .height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Image(
                painter = painterResource(Res.drawable.file_explore),
                contentDescription = null,
                modifier = Modifier.padding(start = 16.dp)
                    .size(28.dp)
            )

            Text(
                text = stringResource(Res.string.app_name),
                style = ExplorerTheme.typography.bodyLarge,
                color = ExplorerTheme.colorScheme.onSurface,
                softWrap = false,
                modifier = Modifier.basicMarquee()
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        var searchText by remember { mutableStateOf("") }

        Column {
            SearchRow(
                modifier = Modifier.fillMaxWidth()
                    .height(42.dp)
                    .padding(horizontal = 16.dp),
                value = searchText,
                onValueChange = {
                    searchText = it
                },
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        Column(
            modifier = Modifier.fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            state.items.forEach { item ->
                NavSideBar(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp),
                    selected = state.currentRoute == item.route.route,
                    onClick = { onNavigate(item) },
                    icon = { SidebarIcon(item.route) },
                    label = {
                        Text(
                            text = sideLabel(item.route, state.currentUserLabel)
                        )
                    },
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

//        HorizontalDivider(
//            modifier = Modifier.fillMaxWidth()
//                .padding(start = 16.dp, end = 8.dp),
//            thickness = 1.dp,
//            color = ExplorerTheme.colorScheme.outline,
//        )
//
//        Row(
//            modifier = Modifier.fillMaxWidth()
//                .padding(16.dp)
//                .height(56.dp)
//                .clip(ExplorerTheme.shapes.small)
//                .background(ExplorerTheme.colorScheme.surfaceVariant)
//                .clickable {
//
//                },
//        ) {
//
//        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NavSideBar(
    modifier: Modifier = Modifier,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    label: @Composable RowScope.() -> Unit,
    badge: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.height(40.dp)
            .clip(ExplorerTheme.shapes.extraSmall)
            .background(
                if (selected) {
                    ExplorerTheme.colorScheme.primaryContainer
                } else {
                    Color.Transparent
                }
            )
            .clickable {
                onClick()
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(Modifier.width(12.dp))

        Surface(
            modifier = Modifier.size(24.dp),
            color = Color.Transparent,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (selected) {
                    ExplorerTheme.colorScheme.primary
                } else {
                    ExplorerTheme.colorScheme.onSurfaceVariant
                }
            ) {
                icon()
            }
        }

        Spacer(Modifier.width(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth()
                .weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProvideTextStyle(
                ExplorerTheme.typography.bodyMediumEmphasized
            ) {
                label()
            }
        }

        AnimatedVisibility(
            visible = badge != null,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(8.dp))
                badge?.invoke()
            }
        }

        Spacer(Modifier.width(12.dp))
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TopPanel(
    currentRoute: NavPanelRoute,
    navPanelState: NavPanelState,
    pageState: FileListPageState,
    onNavigateToPath: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .padding(16.dp),
    ) {

        Row {
            TopPanelRoutePath(
                modifier = Modifier.weight(1f),
                currentRoute = currentRoute,
                targetPath = pageState.rootPath,
                visitedPaths = pageState.visitedPaths,
                onNavigateToPath = onNavigateToPath,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = sideLabel(currentRoute, navPanelState.currentUserLabel),
            style = ExplorerTheme.typography.titleLargeEmphasized,
            color = ExplorerTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TopPanelRoutePath(
    modifier: Modifier = Modifier,
    currentRoute: NavPanelRoute,
    targetPath: String,
    visitedPaths: List<FileListVisitedPath>,
    onNavigateToPath: (String) -> Unit,
) {
    LazyRow(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            TooltipBox(
                positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                state = rememberTooltipState(),
                tooltip = {
                    PlainTooltip {
                        Text(
                            text = if (targetPath == "/") {
                                stringResource(Res.string.nav_root)
                            } else targetPath
                        )
                    }
                }
            ) {
                Surface(
                    modifier = Modifier.size(32.dp)
                        .clip(CircleShape)
                        .background(ExplorerTheme.colorScheme.primaryContainer)
                        .clickable {
                            onNavigateToPath("")
                        }
                        .padding(6.dp),
                    color = Color.Transparent
                ) {
                    SidebarIcon(currentRoute)
                }
            }
        }

        itemsIndexed(visitedPaths) { index, item ->
            val isLast = index == visitedPaths.lastIndex

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_right),
                    contentDescription = null,
                    tint = ExplorerTheme.colorScheme.outline,
                    modifier = Modifier.size(20.dp)
                )

                Text(
                    text = item.label,
                    color = if (isLast) {
                        ExplorerTheme.colorScheme.primary
                    } else {
                        ExplorerTheme.colorScheme.secondary
                    },
                    style = if (isLast) {
                        ExplorerTheme.typography.bodyMediumEmphasized
                    } else {
                        ExplorerTheme.typography.bodyMedium
                    },
                    modifier = Modifier.clip(ExplorerTheme.shapes.extraSmall)
                        .clickable {
                            onNavigateToPath(item.path)
                        }
                        .padding(4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FileListPage(
    pageState: FileListPageState,
    displayMode: FileListDisplayMode,
    onDisplayModeChange: (FileListDisplayMode) -> Unit,
    onEntryClick: (ExplorerFileItem) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp, end = 16.dp)
        ) {
            Spacer(modifier = Modifier.weight(1f))

            RadioRow(
                selectedIndex = if (displayMode == FileListDisplayMode.List) 0 else 1,
            ) {
                FileListDisplayMode.entries.onEachIndexed { i, mode ->
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        state = rememberTooltipState(),
                        tooltip = {
                            PlainTooltip {
                                Text(
                                    text = if (i == 0) {
                                        stringResource(Res.string.file_mode_list)
                                    } else {
                                        stringResource(Res.string.file_mode_grid)
                                    }
                                )
                            }
                        }
                    ) {
                        Tab(
                            onClick = {
                                onDisplayModeChange(
                                    if (i == 0) FileListDisplayMode.List else FileListDisplayMode.Grid
                                )
                            }
                        ) {
                            Icon(
                                painter = if (i == 0) {
                                    painterResource(Res.drawable.ic_radio_list)
                                } else {
                                    painterResource(Res.drawable.ic_radio_grid)
                                },
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }

        if (pageState.isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        } else if (pageState.errorMessage != null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = pageState.errorMessage,
                    color = ExplorerTheme.colorScheme.error,
                )
            }
        } else {
            LazyVerticalGrid(
                modifier = Modifier.fillMaxSize(),
                columns = if (displayMode == FileListDisplayMode.List) {
                    GridCells.Fixed(1)
                } else {
                    GridCells.Adaptive(220.dp)
                },
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                items(
                    items = pageState.entries,
                    key = { it.path },
                ) { entry ->
                    if (displayMode == FileListDisplayMode.List) {
                        RowFileFolder(
                            fileItem = entry,
                            onClick = { onEntryClick(entry) },
                        )
                    } else {
                        GridFileFolder(
                            fileItem = entry,
                            onClick = { onEntryClick(entry) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun sideLabel(
    route: NavPanelRoute,
    currentUserLabel: String,
): String {
    return when (route) {
        NavPanelRoute.Root -> stringResource(Res.string.nav_root)
        NavPanelRoute.CurrentUser -> currentUserLabel.ifBlank { stringResource(Res.string.nav_def_user) }
        NavPanelRoute.Desktop -> stringResource(Res.string.nav_desktop)
        NavPanelRoute.Downloads -> stringResource(Res.string.nav_downloads)
    }
}

@Composable
private fun SidebarIcon(
    route: NavPanelRoute,
) {
    when (route) {
        NavPanelRoute.Root -> {
            Icon(
                painter = painterResource(Res.drawable.ic_path_root),
                contentDescription = null,
            )
        }

        NavPanelRoute.CurrentUser -> {
            Icon(
                painter = painterResource(Res.drawable.ic_user),
                contentDescription = null,
            )
        }

        NavPanelRoute.Desktop -> {
            Icon(
                painter = painterResource(Res.drawable.ic_desktop),
                contentDescription = null,
            )
        }

        NavPanelRoute.Downloads -> {
            Icon(
                painter = painterResource(Res.drawable.ic_download),
                contentDescription = null,
            )
        }
    }
}
