package io.github.lumkit.explorer.common.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.github.lumkit.explorer.common.util.findSkiaLayer
import org.jetbrains.skiko.disableTitleBar

val LocalMacOsCaptionBarHeight = staticCompositionLocalOf { 48.dp }

private val SYSTEM_CAPTION_BAR_WIDTH = 68.dp

@Composable
fun FrameWindowScope.MacOSWindowFrame(
    state: WindowState,
    captionBarHeight: Dp,
    content: @Composable (windowInset: WindowInsets, captionBarInset: WindowInsets) -> Unit
) {
    val windowInset by remember(state) {
        derivedStateOf {
            if (state.placement != WindowPlacement.Fullscreen) {
                WindowInsets(top = captionBarHeight)
            } else {
                WindowInsets()
            }
        }
    }

    val contentInset = WindowInsets(left = SYSTEM_CAPTION_BAR_WIDTH)

    val captionBarInset by remember {
        derivedStateOf {
            if (state.placement != WindowPlacement.Fullscreen) {
                contentInset
            } else {
                WindowInsets()
            }
        }
    }

    LaunchedEffect(window, captionBarHeight) {
        window.findSkiaLayer()?.disableTitleBar(captionBarHeight.value)
    }
    //TODO Get real macOS caption bar width.
    Box {
        content(windowInset, captionBarInset)
    }

    window.rootPane.apply {
        rootPane.putClientProperty("apple.awt.fullWindowContent", true)
        rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
        rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
    }
}