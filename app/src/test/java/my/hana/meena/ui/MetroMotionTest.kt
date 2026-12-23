package my.hana.meena.ui

import my.hana.meena.ui.components.featherDelay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetroMotionTest {
    @Test fun onlyInitialRowsStaggerWithinTheEntranceWindow() {
        assertEquals(0, featherDelay(0, 0))
        assertEquals(120, featherDelay(5, 0))
        assertNull(featherDelay(6, 0))
        assertNull(featherDelay(1, 241))
        assertNull(featherDelay(0, 5000))
    }
}
