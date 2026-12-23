package my.hana.meena

import my.hana.meena.ui.navigation.QuickPanelDrag
import my.hana.meena.ui.navigation.quickPanelColumns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickPanelDragTest {
    @Test
    fun fourColumnsOnlyWhenEveryLabelFitsIncludingGutters() {
        assertEquals(2, quickPanelColumns(312, 96, 6))
        assertEquals(2, quickPanelColumns(272, 116, 6))
        assertEquals(2, quickPanelColumns(401, 96, 6))
        assertEquals(4, quickPanelColumns(402, 96, 6))
        assertEquals(2, quickPanelColumns(402, 110, 6))
    }
    @Test
    fun slowPullTriggersOnceAndResetsForTheNextGesture() {
        val drag = QuickPanelDrag(thresholdPx = 48f)
        repeat(11) { assertFalse(drag.move(4f)) }
        assertTrue(drag.move(4f))
        assertFalse(drag.move(60f))
        drag.reset()
        assertTrue(drag.move(60f))
    }

    @Test
    fun reversalAndCancellationDoNotAccumulateTravel() {
        val drag = QuickPanelDrag(thresholdPx = 24f)
        assertFalse(drag.move(18f))
        assertFalse(drag.move(-12f))
        assertFalse(drag.move(12f))
        drag.reset()
        assertFalse(drag.move(6f))
    }

    @Test
    fun dismissRequiresNetUpwardTravel() {
        val drag = QuickPanelDrag(thresholdPx = -24f)
        assertFalse(drag.move(30f))
        assertFalse(drag.move(-42f))
        assertTrue(drag.move(-12f))
    }
}
