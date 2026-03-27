package io.github.lumkit.explorer.common.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import io.github.lumkit.explorer.ui.theme.ExplorerTheme

abstract class RadioRowScope {

}

@Composable
fun RadioRow(
    modifier: Modifier = Modifier,
    selectedIndex: Int,
    spacing: Dp = 2.dp,
    tabs: @Composable RadioRowScope.() -> Unit,
) {
    val scope = remember { object : RadioRowScope() {} }
    val density = LocalDensity.current
    val shape = ExplorerTheme.shapes.small

    var itemBounds by remember { mutableStateOf(emptyList<Rect>()) }

    val animatedLeft by animateDpAsState(
        targetValue = itemBounds.getOrNull(selectedIndex)?.left?.let { with(density) { it.toDp() } } ?: 0.dp,
        label = "radio_left"
    )
    val animatedTop by animateDpAsState(
        targetValue = itemBounds.getOrNull(selectedIndex)?.top?.let { with(density) { it.toDp() } } ?: 0.dp,
        label = "radio_top"
    )
    val animatedWidth by animateDpAsState(
        targetValue = itemBounds.getOrNull(selectedIndex)?.width?.let { with(density) { it.toDp() } } ?: 0.dp,
        label = "radio_width"
    )
    val animatedHeight by animateDpAsState(
        targetValue = itemBounds.getOrNull(selectedIndex)?.height?.let { with(density) { it.toDp() } } ?: 0.dp,
        label = "radio_height"
    )

    Box(
        modifier = modifier
            .height(32.dp)
            .clip(ExplorerTheme.shapes.small)
            .background(Color.Black.copy(alpha = .1f))
            .padding(spacing)
    ) {
        if (itemBounds.isNotEmpty() && selectedIndex in itemBounds.indices) {
            Box(
                modifier = Modifier
                    .offset(x = animatedLeft, y = animatedTop)
                    .size(animatedWidth, animatedHeight)
                    .clip(shape)
                    .border(1.dp, shape = shape, color = ExplorerTheme.colorScheme.outline)
                    .background(ExplorerTheme.colorScheme.surface)
            )
        }

        Layout(
            content = { tabs(scope) }
        ) { measurables, constraints ->
            val spacingPx = with(density) { spacing.roundToPx() }

            val placeableList = measurables.map {
                it.measure(
                    constraints.copy(
                        minWidth = 0,
                        minHeight = 0
                    )
                )
            }

            val totalSpacing = if (placeableList.size > 1) {
                spacingPx * (placeableList.size - 1)
            } else {
                0
            }

            val contentWidth = placeableList.sumOf { it.width } + totalSpacing
            val contentHeight = placeableList.maxOfOrNull { it.height } ?: 0

            val layoutWidth = constraints.constrainWidth(contentWidth)
            val layoutHeight = constraints.constrainHeight(contentHeight)

            layout(layoutWidth, layoutHeight) {
                var x = 0
                val bounds = ArrayList<Rect>(placeableList.size)

                placeableList.forEachIndexed { index, placeable ->
                    val y = ((layoutHeight - placeable.height) / 2).coerceAtLeast(0)

                    bounds += Rect(
                        left = x.toFloat(),
                        top = y.toFloat(),
                        right = (x + placeable.width).toFloat(),
                        bottom = (y + placeable.height).toFloat()
                    )

                    placeable.placeRelative(x, y)

                    x += placeable.width
                    if (index < placeableList.lastIndex) {
                        x += spacingPx
                    }
                }

                if (itemBounds != bounds) {
                    itemBounds = bounds
                }
            }
        }
    }
}

@Composable
fun RadioRowScope.Tab(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.size(32.dp, 28.dp)
            .clip(ExplorerTheme.shapes.small)
            .clickable {
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
