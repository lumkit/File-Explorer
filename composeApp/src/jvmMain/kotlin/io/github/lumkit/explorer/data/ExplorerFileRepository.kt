package io.github.lumkit.explorer.data

import fileexplorer.composeapp.generated.resources.Res
import fileexplorer.composeapp.generated.resources.text_count
import io.github.lumkit.explorer.common.util.formatSize
import io.github.lumkit.explorer.mvi.ExplorerFileDetails
import io.github.lumkit.explorer.mvi.ExplorerFileItem
import io.github.lumkit.explorer.mvi.ExplorerTreeNode
import io.github.lumkit.explorer.mvi.PreviewKind
import io.github.lumkit.explorer.mvi.SortMode
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import java.io.File
import java.nio.file.Files
import java.text.DecimalFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ExplorerFileRepository {
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withLocale(Locale.getDefault())
        .withZone(ZoneId.systemDefault())

    fun resolveDirectory(path: String): File {
        val requested = path.takeIf { it.isNotBlank() }?.let(::File)
        return when {
            requested != null && requested.absolutePath == File.separator ->
                File.listRoots().firstOrNull() ?: requested
            requested != null && requested.isDirectory -> requested
            requested != null && requested.parentFile?.isDirectory == true -> requested.parentFile
            else -> userHomeDirectory()
        } ?: File.listRoots().firstOrNull() ?: File(".")
    }

    fun buildTree(
        currentDirectory: File,
        expandedPaths: Set<String>,
        showHidden: Boolean,
    ): List<ExplorerTreeNode> {
        val nodes = mutableListOf<ExplorerTreeNode>()
        File.listRoots()
            .sortedBy { it.displayName() }
            .forEach { root ->
                appendNode(
                    directory = root,
                    currentDirectory = currentDirectory,
                    expandedPaths = expandedPaths,
                    showHidden = showHidden,
                    depth = 0,
                    nodes = nodes,
                )
            }
        return nodes
    }

    fun listEntries(
        directory: File,
        showHidden: Boolean,
        sortMode: SortMode,
    ): List<ExplorerFileItem> {
        return safeListFiles(directory)
            .asSequence()
            .filter { showHidden || !it.isHidden }
            .sortedWith(entryComparator(sortMode))
            .map { file ->
                val previewKind = if (file.isFile) previewKind(file) else null
                ExplorerFileItem(
                    path = file.absolutePath,
                    name = file.displayName(),
                    isDirectory = file.isDirectory,
                    sizeLabel = if (file.isDirectory) {
                        runBlocking {
                            formatDirectoryItemCount(file, showHidden)
                        }
                    } else {
                        file.length().formatSize()
                    },
                    modifiedLabel = formatTimestamp(file.lastModified()),
                    canPreviewImage = previewKind != null,
                    previewKind = previewKind,
                )
            }
            .toList()
    }

    fun loadFileDetails(path: String): ExplorerFileDetails? {
        val file = File(path)
        if (!file.exists()) return null
        val previewKind = if (file.isFile) previewKind(file) else null
        return ExplorerFileDetails(
            path = file.absolutePath,
            name = file.displayName(),
            isDirectory = file.isDirectory,
            sizeLabel = if (file.isDirectory) {
                runBlocking {
                    formatDirectoryItemCount(file, showHidden = true)
                }
            } else {
                file.length().formatSize()
            },
            modifiedLabel = formatTimestamp(file.lastModified()),
            canPreviewImage = previewKind != null,
            previewKind = previewKind,
        )
    }

    fun ensureDirectoryReadable(directory: File) {
        if (!directory.exists()) {
            error("目录不存在")
        }
        if (!directory.isDirectory) {
            error("目标不是目录")
        }
        Files.newDirectoryStream(directory.toPath()).use { }
    }

    fun ancestorPaths(directory: File): Set<String> {
        val paths = linkedSetOf<String>()
        var current: File? = directory
        while (current != null) {
            paths += current.absolutePath
            current = current.parentFile
        }
        return paths
    }

    private fun appendNode(
        directory: File,
        currentDirectory: File,
        expandedPaths: Set<String>,
        showHidden: Boolean,
        depth: Int,
        nodes: MutableList<ExplorerTreeNode>,
    ) {
        val path = directory.absolutePath
        val childDirectories = childDirectories(directory, showHidden)
        val expanded = path in expandedPaths
        nodes += ExplorerTreeNode(
            path = path,
            name = directory.displayName(),
            depth = depth,
            expanded = expanded,
            hasChildren = childDirectories.isNotEmpty(),
            selected = currentDirectory.absolutePath == path,
        )
        if (expanded) {
            childDirectories.forEach { child ->
                appendNode(
                    directory = child,
                    currentDirectory = currentDirectory,
                    expandedPaths = expandedPaths,
                    showHidden = showHidden,
                    depth = depth + 1,
                    nodes = nodes,
                )
            }
        }
    }

    private fun childDirectories(directory: File, showHidden: Boolean): List<File> {
        return safeListFiles(directory)
            .asSequence()
            .filter { it.isDirectory }
            .filter { showHidden || !it.isHidden }
            .sortedBy { it.displayName().lowercase(Locale.getDefault()) }
            .toList()
    }

    private fun safeListFiles(directory: File): List<File> {
        return runCatching { directory.listFiles()?.toList().orEmpty() }
            .getOrDefault(emptyList())
    }

    private fun userHomeDirectory(): File? {
        return System.getProperty("user.home")
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.isDirectory }
    }

    private fun entryComparator(sortMode: SortMode): Comparator<File> {
        val nameComparator = compareBy<File> { it.displayName().lowercase(Locale.getDefault()) }
        val modifiedComparator = compareByDescending<File> { it.lastModified() }
            .then(nameComparator)
        val baseComparator = when (sortMode) {
            SortMode.NameAsc -> nameComparator
            SortMode.NameDesc -> nameComparator.reversed()
            SortMode.LastModifiedDesc -> modifiedComparator
        }
        return compareBy<File> { !it.isDirectory }.then(baseComparator)
    }

    private fun formatTimestamp(timestamp: Long): String {
        if (timestamp <= 0) return "-"
        return dateFormatter.format(Instant.ofEpochMilli(timestamp))
    }

    private suspend fun formatDirectoryItemCount(
        directory: File,
        showHidden: Boolean,
    ): String {
        val count = safeListFiles(directory)
            .count { showHidden || !it.isHidden }
        return "$count${getString(Res.string.text_count)}"
    }

    private fun previewKind(file: File): PreviewKind? {
        val extension = file.extension.lowercase(Locale.getDefault())
        return when (extension) {
            "svg" -> PreviewKind.Svg
            in rasterImageExtensions -> PreviewKind.RasterImage
            else -> null
        }
    }

    private fun File.displayName(): String {
        return name.takeIf { it.isNotBlank() } ?: absolutePath
    }

    private companion object {
        val rasterImageExtensions = setOf("png", "jpg", "jpeg", "gif", "bmp", "webp")
    }
}
