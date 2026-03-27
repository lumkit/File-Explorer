package io.github.lumkit.explorer

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import fileexplorer.composeapp.generated.resources.Res
import fileexplorer.composeapp.generated.resources.app_name
import fileexplorer.composeapp.generated.resources.ic_app_logo
import io.github.lumkit.explorer.common.component.LocalMacOsCaptionBarHeight
import io.github.lumkit.explorer.common.component.MacOSWindowFrame
import io.github.lumkit.explorer.data.ExplorerSettingsStore
import io.github.lumkit.explorer.mvi.LocalExplorerSettings
import io.github.lumkit.explorer.mvi.LocalExplorerSettingsStore
import io.github.lumkit.explorer.ui.ExplorerApp
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import java.awt.Dimension

private const val DEFAULT_WIDTH = 800
private const val DEFAULT_HEIGHT = 400

val LocalWindowInsets = compositionLocalOf<WindowInsets> { error("not provided") }
val LocalCaptionBarInsets = compositionLocalOf<WindowInsets> { error("not provided") }

fun main() = application {
    val settingsStore = remember { ExplorerSettingsStore() }
    val initialSettings = remember { runBlocking { settingsStore.read() } }
    val settings by settingsStore.settings.collectAsState(initial = initialSettings)
    val windowState = rememberWindowState(
        width = initialSettings.width.dp,
        height = initialSettings.height.dp,
        position = WindowPosition(Alignment.Center),
    )

    Window(
        state = windowState,
        onCloseRequest = {
            runBlocking {
                val width = windowState.size.width
                val height = windowState.size.height
                
                settingsStore.save(
                    settings.copy(
                        width = width.value.toInt().coerceAtLeast(DEFAULT_WIDTH),
                        height = height.value.toInt().coerceAtLeast(DEFAULT_HEIGHT),
                    ),
                )
            }
            exitApplication()
        },
        title = stringResource(Res.string.app_name),
        icon = painterResource(Res.drawable.ic_app_logo),
    ) {
        window.minimumSize = Dimension(DEFAULT_WIDTH, DEFAULT_HEIGHT)
        MacOSWindowFrame(
            state = windowState,
            captionBarHeight = LocalMacOsCaptionBarHeight.current,
        ) { windowInset, captionBarInset ->
            CompositionLocalProvider(
                LocalExplorerSettingsStore provides settingsStore,
                LocalExplorerSettings provides settings,
                LocalWindowInsets provides windowInset,
                LocalCaptionBarInsets provides captionBarInset,
            ) {
                ExplorerApp()
            }
        }
    }
}
