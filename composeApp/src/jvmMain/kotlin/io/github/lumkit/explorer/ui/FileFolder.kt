package io.github.lumkit.explorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import fileexplorer.composeapp.generated.resources.Res
import fileexplorer.composeapp.generated.resources.ic_arrow_right
import fileexplorer.composeapp.generated.resources.ic_arrow_right_folder
import fileexplorer.composeapp.generated.resources.ic_file_audio
import fileexplorer.composeapp.generated.resources.ic_file_doc
import fileexplorer.composeapp.generated.resources.ic_file_folder
import fileexplorer.composeapp.generated.resources.ic_file_img
import fileexplorer.composeapp.generated.resources.ic_file_video
import fileexplorer.composeapp.generated.resources.ic_menu_more
import fileexplorer.composeapp.generated.resources.text_count
import io.github.lumkit.explorer.mvi.ExplorerFileItem
import io.github.lumkit.explorer.ui.theme.ExplorerTheme
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RowFileFolder(
    modifier: Modifier = Modifier,
    fileItem: ExplorerFileItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .height(56.dp)
            .clip(ExplorerTheme.shapes.extraSmall)
            .clickable {
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            modifier = Modifier.size(48.dp)
                .clip(ExplorerTheme.shapes.extraSmall)
                .border(1.dp, color = ExplorerTheme.colorScheme.outline, shape = ExplorerTheme.shapes.extraSmall),
            color = Color.Transparent,
        ) {
            RowFileFolderIcon(fileItem)
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = fileItem.name,
                color = ExplorerTheme.colorScheme.onSurface,
                style = ExplorerTheme.typography.bodySmallEmphasized,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = "${fileItem.modifiedLabel} | ${fileItem.sizeLabel}",
                color = ExplorerTheme.colorScheme.secondary,
                style = ExplorerTheme.typography.labelMedium,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (fileItem.isDirectory) {
            Icon(
                painter = painterResource(Res.drawable.ic_arrow_right),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = ExplorerTheme.colorScheme.secondary.copy(alpha = 0.6f),
            )
        } else {
            Icon(
                painter = painterResource(Res.drawable.ic_menu_more),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = ExplorerTheme.colorScheme.secondary.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun RowFileFolderIcon(fileItem: ExplorerFileItem) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ExplorerTheme.colorScheme.secondaryContainer,
    ) {
        if (fileItem.isDirectory) {
            Icon(
                painter = painterResource(Res.drawable.ic_file_folder),
                contentDescription = null,
                tint = ExplorerTheme.colorScheme.inverseSurface,
                modifier = Modifier.padding(8.dp)
            )
        } else {
            RowFileIcon(fileItem)
        }
    }
}

@Composable
private fun RowFileIcon(fileItem: ExplorerFileItem) {
    val extension = fileItem.path.substringAfterLast('.', "").lowercase(Locale.getDefault())
    val isImage = extension in setOf("png", "jpg", "jpeg", "gif", "bmp", "webp", "svg")
    val resource = when (extension) {
        "png", "jpg", "jpeg", "gif", "bmp", "webp", "svg" -> Res.drawable.ic_file_img
        "mp4", "mov", "avi", "mkv", "webm" -> Res.drawable.ic_file_video
        "mp3", "wav", "aac", "flac", "m4a" -> Res.drawable.ic_file_audio
        else -> Res.drawable.ic_file_doc
    }
    if (isImage) {
        AsyncImage(
            model = File(fileItem.path),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            error = painterResource(resource),
            fallback = painterResource(resource),
            contentScale = ContentScale.Crop,
        )
        return
    }
    Icon(
        painter = painterResource(resource),
        contentDescription = null,
        tint = ExplorerTheme.colorScheme.inverseSurface,
        modifier = Modifier.padding(13.dp),
    )
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun GridFileFolder(
    fileItem: ExplorerFileItem,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .width(220.dp)
            .height(140.dp),
        onClick = {
            onClick()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(48.dp),
                color = Color.Transparent,
            ) {
                RowFileFolderIcon(fileItem)
            }
            Text(
                text = fileItem.name,
                color = ExplorerTheme.colorScheme.onSurface,
                style = ExplorerTheme.typography.bodySmallEmphasized,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = fileItem.sizeLabel,
                color = ExplorerTheme.colorScheme.secondary,
                style = ExplorerTheme.typography.labelMedium,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
