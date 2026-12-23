package my.hana.meena.ui.navigation

import androidx.compose.runtime.Composable

import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import my.hana.meena.theme.MeenaSpacing

internal fun quickPanelColumns(width: Int, widestTile: Int, gap: Int): Int =
    if (width >= 4 * widestTile + 3 * gap) 4 else 2

/** Measure the four actions including padding, using the current typeface and font scale. */
@Composable
internal fun QuickPanelGrid(content: @Composable () -> Unit) {
    Layout(content = content) { actions, constraints ->
        val gap = MeenaSpacing.s.roundToPx()
        val widest = actions.maxOf { it.maxIntrinsicWidth(Constraints.Infinity) }
        val columns = quickPanelColumns(constraints.maxWidth, widest, gap)
        val width = (constraints.maxWidth - (columns - 1) * gap) / columns
        val height = actions.maxOf { it.maxIntrinsicHeight(width) }
        val tiles = actions.map { it.measure(Constraints.fixed(width, height)) }
        val rows = tiles.size / columns
        layout(constraints.maxWidth, rows * height + (rows - 1) * gap) {
            tiles.forEachIndexed { index, tile ->
                tile.placeRelative(index % columns * (width + gap), index / columns * (height + gap))
            }
        }
    }
}
