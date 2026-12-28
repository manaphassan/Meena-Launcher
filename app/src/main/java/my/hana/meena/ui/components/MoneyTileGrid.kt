package my.hana.meena.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.hana.meena.data.system.FavouriteRules
import my.hana.meena.theme.MeenaAccentFill
import my.hana.meena.theme.MeenaOnAccent
import my.hana.meena.ui.hubs.MoneyTile
import my.hana.meena.ui.hubs.MoneyTileSize

@Composable
internal fun MoneyTileGrid(tiles: List<MoneyTile>, animate: Boolean, onOpen: (String) -> Unit) {
    if (tiles.isEmpty()) return
    val placements = FavouriteRules.packGrid(
        colSpans = tiles.map {
            when (it.size) {
                MoneyTileSize.SMALL -> 1
                MoneyTileSize.MEDIUM -> 2
                MoneyTileSize.WIDE -> 3
            }
        },
        rowSpans = tiles.map { if (it.size == MoneyTileSize.MEDIUM) 2 else 1 },
        perRow = 3
    )
    val rows = placements.maxOf { it.row + it.rowSpan }
    val gap = 6.dp
    val motion = animate && !LocalReducedPressMotion.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pitch = (maxWidth + gap) / 3
        val density = LocalDensity.current
        val measurer = rememberTextMeasurer()
        val body = MaterialTheme.typography.bodySmall
        val caption = body.copy(fontSize = body.fontSize.value.coerceAtLeast(12f).sp, color = MeenaOnAccent)
        val stacked = density.fontScale > 1.3f || pitch - gap < 48.dp || placements.any { slot ->
            val tile = tiles[slot.index]
            val padding = if (tile.size == MoneyTileSize.MEDIUM) 24.dp else 12.dp
            val width = pitch * slot.colSpan - gap - padding
            val frontWidth = if (tile.size == MoneyTileSize.WIDE && tile.bars.isNotEmpty()) width / 1.5f else width
            with(density) {
                fun tooWide(text: String, pixels: Int) = text.isNotBlank() &&
                    measurer.measure(text, caption).size.width > pixels
                val front = frontWidth.roundToPx()
                val back = width.roundToPx()
                tooWide(tile.label, front) || tooWide(tile.caption, front) ||
                    tooWide(tile.alternate?.secondary.orEmpty(), back) ||
                    tooWide(tile.alternate?.third.orEmpty(), back) ||
                    (tile.id.startsWith("account:") && (tooWide(tile.value, front) ||
                        tooWide(tile.alternate?.primary.orEmpty(), back)))
            }
        }
        if (stacked) {
            // LiveTileFlip fills bounded heights; let the visible face determine its height instead.
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                tiles.forEachIndexed { index, tile ->
                    MoneyCell(tile, index, motion, caption, true,
                        Modifier.fillMaxWidth().wrapContentHeight(unbounded = true).heightIn(min = 48.dp), onOpen)
                }
            }
        } else {
            Box(Modifier.fillMaxWidth().height(pitch * rows - gap)) {
                for (slot in placements) {
                    MoneyCell(tiles[slot.index], slot.index, motion, caption, false,
                        Modifier.offset(pitch * slot.col, pitch * slot.row)
                            .size(pitch * slot.colSpan - gap, pitch * slot.rowSpan - gap), onOpen)
                }
            }
        }
    }
}

@Composable
private fun MoneyCell(tile: MoneyTile, index: Int, motion: Boolean, caption: TextStyle,
    stacked: Boolean, modifier: Modifier, onOpen: (String) -> Unit) {
    key(tile.id) {
        val press = remember { MutableInteractionSource() }
        var visible by remember { mutableStateOf(false) }
        // Reset both sides of an interrupted flip, even when a new series reuses the id.
        key(tile) {
            LiveTileFlip(
                faces = listOfNotNull(tile.alternate),
                animate = motion && visible,
                index = index,
                color = MeenaAccentFill,
                interactionSource = press,
                wide = tile.size == MoneyTileSize.WIDE,
                back = { face ->
                    MoneyFront(MoneyTile(tile.id, tile.size, face.secondary, face.primary, face.third), caption, stacked)
                },
                holdMillis = 15_000L,
                modifier = modifier.testTag("money-tile:${tile.id}")
                    .onVisibilityChanged(minFractionVisible = 0.5f) { visible = it }
                    .metroClickable(interactionSource = press) { onOpen(tile.id) }
            ) { MoneyFront(tile, caption, stacked) }
        }
    }
}

@Composable
private fun MoneyFront(tile: MoneyTile, caption: TextStyle, stacked: Boolean) {
    val medium = tile.size == MoneyTileSize.MEDIUM
    val type = MaterialTheme.typography
    val ink = MeenaOnAccent
    Row(Modifier.fillMaxSize().padding(if (medium) 12.dp else 6.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            val label = if (medium) type.titleMedium else caption
            if (stacked) {
                BasicText(tile.label, Modifier.fillMaxWidth(), style = label.copy(color = ink))
                BasicText(tile.value, Modifier.fillMaxWidth(), style = type.titleMedium.copy(color = ink))
            } else {
                MoneyLine(tile.label, label, Modifier.weight(1f))
                MoneyLine(tile.value, if (medium) type.headlineLarge else type.headlineSmall, Modifier.weight(1.6f))
            }
            if (tile.caption.isNotBlank()) BasicText(tile.caption, Modifier.fillMaxWidth(), style = caption)
            tile.progress?.takeIf { it.isFinite() }?.let { progress ->
                Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                    drawRect(ink.copy(alpha = 0.25f))
                    drawRect(ink, size = Size(size.width * progress.coerceIn(0f, 1f), size.height))
                }
            }
        }
        if (tile.size == MoneyTileSize.WIDE && tile.bars.isNotEmpty()) {
            val days = tile.bars.takeLast(7)
            val peak = days.filter { it.isFinite() }.maxOrNull() ?: 0.0
            val chart = Modifier.weight(0.5f).padding(start = 6.dp)
            Canvas(if (stacked) chart.height(48.dp) else chart.fillMaxHeight()) {
                if (peak <= 0.0) return@Canvas
                val step = size.width / 7
                days.forEachIndexed { index, amount ->
                    if (amount.isFinite() && amount > 0.0) {
                        val height = size.height * (amount / peak).toFloat()
                        drawRect(ink, Offset((7 - days.size + index) * step, size.height - height),
                            Size(step * 0.75f, height))
                    }
                }
            }
        }
    }
}

/** Fit the complete line, including sign and cents, rather than clipping at a minimum font size. */
@Composable
private fun MoneyLine(text: String, style: TextStyle, modifier: Modifier) {
    BasicText(
        text = text,
        style = style.copy(color = MeenaOnAccent),
        maxLines = 1,
        modifier = modifier.fillMaxWidth().layout { measurable, bounds ->
            // Leave room for fractional glyph advances at non-default font scales.
            val width = measurable.maxIntrinsicWidth(Constraints.Infinity) + 2.dp.roundToPx()
            val line = measurable.measure(Constraints.fixedWidth(width))
            val scale = minOf(1f, bounds.maxWidth.toFloat() / line.width.coerceAtLeast(1),
                bounds.maxHeight.toFloat() / line.height.coerceAtLeast(1))
            layout(bounds.maxWidth, bounds.maxHeight) {
                line.placeWithLayer(0, ((bounds.maxHeight - line.height * scale) / 2).toInt()) {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                }
            }
        }
    )
}
