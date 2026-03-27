package io.github.lumkit.explorer.mvi

import androidx.compose.ui.unit.dp
import kotlinx.serialization.Serializable

@Serializable
enum class SortMode {
    NameAsc,
    NameDesc,
    LastModifiedDesc,
}

@Serializable
data class ExplorerSettings(
    val showHidden: Boolean = false,
    val isDarkTheme: Boolean = false,
    val width: Int = 1440,
    val height: Int = 900,
    val fileListDisplayMode: FileListDisplayMode = FileListDisplayMode.List,
    val sortMode: SortMode = SortMode.NameAsc,
    val lastOpenedDirectory: String = "",
    val recentDirectories: List<String> = emptyList(),
    val navPanelWidth: Float = 312f,
    val securityScopedBookmarks: Map<String, String> = emptyMap(),
)

data class ExplorerTreeNode(
    val path: String,
    val name: String,
    val depth: Int,
    val expanded: Boolean,
    val hasChildren: Boolean,
    val selected: Boolean,
)

enum class PreviewKind {
    RasterImage,
    Svg,
}

@Serializable
enum class FileListDisplayMode {
    List,
    Grid,
}

data class ExplorerFileItem(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeLabel: String,
    val modifiedLabel: String,
    val canPreviewImage: Boolean,
    val previewKind: PreviewKind? = null,
)

data class ExplorerFileDetails(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeLabel: String,
    val modifiedLabel: String,
    val canPreviewImage: Boolean,
    val previewKind: PreviewKind? = null,
)

data class ExplorerState(
    val isLoading: Boolean = false,
    val currentDirectoryPath: String = "",
    val treeNodes: List<ExplorerTreeNode> = emptyList(),
    val entries: List<ExplorerFileItem> = emptyList(),
    val expandedPaths: Set<String> = emptySet(),
    val selectedEntryPath: String? = null,
    val selectedEntry: ExplorerFileDetails? = null,
    val showHidden: Boolean = false,
    val isDarkTheme: Boolean = false,
    val windowWidth: Int = 800,
    val windowHeight: Int = 600,
    val fileListDisplayMode: FileListDisplayMode = FileListDisplayMode.List,
    val sortMode: SortMode = SortMode.NameAsc,
    val recentDirectories: List<String> = emptyList(),
    val navPanelWidth: Float = 312f,
    val securityScopedBookmarks: Map<String, String> = emptyMap(),
    val errorMessage: String? = null,
)

sealed interface ExplorerIntent {
    data object Initialize : ExplorerIntent
    data class OpenDirectory(val path: String) : ExplorerIntent
    data class ToggleDirectory(val path: String) : ExplorerIntent
    data class SelectEntry(val path: String) : ExplorerIntent
    data object ToggleShowHidden : ExplorerIntent
    data class SetSortMode(val sortMode: SortMode) : ExplorerIntent
    data object NavigateUp : ExplorerIntent
    data object Refresh : ExplorerIntent
    data object ClearError : ExplorerIntent
}
