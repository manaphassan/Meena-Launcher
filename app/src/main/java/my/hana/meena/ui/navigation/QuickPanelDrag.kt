package my.hana.meena.ui.navigation

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Signed displacement, not per-event speed: slow drags and flicks use the same threshold. */
internal class QuickPanelDrag(private val thresholdPx: Float) {
    private var distance = 0f
    private var triggered = false

    fun reset() {
        distance = 0f
        triggered = false
    }

    fun move(delta: Float): Boolean {
        if (triggered) return false
        distance += delta
        triggered = if (thresholdPx > 0f) distance >= thresholdPx else distance <= thresholdPx
        return triggered
    }
}

@Composable
internal fun Modifier.quickPanelDrag(opening: Boolean, onTrigger: () -> Unit): Modifier {
    val currentTrigger = rememberUpdatedState(onTrigger)
    return pointerInput(opening) {
        val drag = QuickPanelDrag(if (opening) 24.dp.toPx() else -24.dp.toPx())
        detectVerticalDragGestures(onDragStart = { drag.reset() }) { _, delta ->
            if (drag.move(delta)) currentTrigger.value()
        }
    }
}
