package io.github.lumkit.explorer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.lumkit.explorer.mvi.LocalExplorerSettings

@Composable
fun ExplorerTheme(
    content: @Composable () -> Unit,
) {
    val settings = LocalExplorerSettings.current
    val isDark = settings.isDarkTheme
    val colorScheme = when {
        isDark -> darkColorScheme()
        else -> lightColorScheme()
    }

    CompositionLocalProvider(
        LocalColorScheme provides colorScheme,
        LocalShapes provides defaultShapes,
        LocalTypography provides typography,
    ) {
        content()
    }
}

val LocalColorScheme = staticCompositionLocalOf { lightColorScheme() }
val LocalShapes = staticCompositionLocalOf { defaultShapes }
val LocalTypography = staticCompositionLocalOf { typography }

object ExplorerTheme {

    val colorScheme: ColorScheme
        @Composable @ReadOnlyComposable get() = LocalColorScheme.current

    val typography: Typography
        @Composable @ReadOnlyComposable get() = LocalTypography.current

    val shapes: Shapes
        @Composable @ReadOnlyComposable get() = LocalShapes.current

}
