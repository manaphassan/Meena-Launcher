package my.hana.meena

import my.hana.meena.data.system.FavouriteRules
import org.junit.Assert.assertEquals
import org.junit.Test

class WideTileRowsTest {

    @Test
    fun normalTiles_fillRowsOfThree() {
        assertEquals(listOf(listOf(0, 1, 2), listOf(3, 4)), FavouriteRules.packRows(listOf(1, 1, 1, 1, 1), 3))
    }

    @Test
    fun wideTile_takesTwoCells() {
        // wide + normal fills a row; then three normals
        assertEquals(listOf(listOf(0, 1), listOf(2, 3, 4)), FavouriteRules.packRows(listOf(2, 1, 1, 1, 1), 3))
    }

    @Test
    fun wideTileThatDoesNotFit_startsTheNextRow() {
        // two normals then a wide: the wide can't fit in the one cell left
        assertEquals(listOf(listOf(0, 1), listOf(2, 3)), FavouriteRules.packRows(listOf(1, 1, 2, 1), 3))
    }

    @Test
    fun wideTile_onSmallTilesRow() {
        assertEquals(listOf(listOf(0, 1, 2), listOf(3)), FavouriteRules.packRows(listOf(2, 1, 1, 2), 4))
    }

    @Test
    fun widthIsClampedToTheRow() {
        assertEquals(listOf(listOf(0), listOf(1)), FavouriteRules.packRows(listOf(5, 1), 1))
        assertEquals(emptyList<List<Int>>(), FavouriteRules.packRows(emptyList(), 3))
    }

    // ---- packGrid tests ----

    private fun gp(i: Int, r: Int, c: Int, cs: Int, rs: Int) =
        FavouriteRules.GridPlacement(i, r, c, cs, rs)

    @Test
    fun gridNormalTiles_fillRowsOfThree() {
        val result = FavouriteRules.packGrid(
            listOf(1, 1, 1, 1, 1), listOf(1, 1, 1, 1, 1), 3
        )
        assertEquals(listOf(gp(0,0,0,1,1), gp(1,0,1,1,1), gp(2,0,2,1,1), gp(3,1,0,1,1), gp(4,1,1,1,1)), result)
    }

    @Test
    fun gridLargeTile_takes2x2() {
        // Large (2x2) at index 0, then three normals fill around it
        val result = FavouriteRules.packGrid(
            listOf(2, 1, 1, 1), listOf(2, 1, 1, 1), 3
        )
        // Large at (0,0) spanning 2x2; normal at (0,2), (1,2), (2,0)
        assertEquals(gp(0, 0, 0, 2, 2), result[0])
        assertEquals(gp(1, 0, 2, 1, 1), result[1])
        assertEquals(gp(2, 1, 2, 1, 1), result[2])
        assertEquals(gp(3, 2, 0, 1, 1), result[3])
    }

    @Test
    fun gridLargeTile_withMaxRows() {
        // With maxRows=3, a 2x2 large + normals should fit
        val result = FavouriteRules.packGrid(
            listOf(2, 1, 1, 1, 1, 1), listOf(2, 1, 1, 1, 1, 1), 3, maxRows = 3
        )
        // Large at (0,0), normals fill (0,2), (1,2), then row 2: (2,0), (2,1), (2,2)
        assertEquals(6, result.size)
        assertEquals(gp(0, 0, 0, 2, 2), result[0])
    }

    @Test
    fun gridLargeTile_dropsWhenExceedsMaxRows() {
        // maxRows=1 means a 2-row-span tile gets clamped to 1 row (becomes wide)
        val result = FavouriteRules.packGrid(
            listOf(2, 1), listOf(2, 1), 3, maxRows = 1
        )
        // Large gets clamped to rowSpan=1 (becomes 2x1 wide), normal fills beside it
        assertEquals(listOf(gp(0, 0, 0, 2, 1), gp(1, 0, 2, 1, 1)), result)
    }

    @Test
    fun gridWideTile_degradesToNormal_whenGridIsFull() {
        // 9 normal tiles fill a 3x3 grid; the 10th (wide) can't fit as 2x1
        // but degrades to 1x1 to avoid disappearing
        val colSpans = List(8) { 1 } + listOf(2)
        val rowSpans = List(9) { 1 }
        val result = FavouriteRules.packGrid(colSpans, rowSpans, 3, maxRows = 3)
        // All 9 tiles should be placed (the wide one degrades to 1x1)
        assertEquals(9, result.size)
        val widePlacement = result.last()
        assertEquals(8, widePlacement.index)
        // It degraded to 1x1 since there's no 2-wide space left
        assertEquals(1, widePlacement.colSpan)
        assertEquals(1, widePlacement.rowSpan)
    }

    @Test
    fun gridMixed_widePlusLarge() {
        // wide (2x1) then large (2x2) then normal (1x1), perRow=3
        val result = FavouriteRules.packGrid(
            listOf(2, 2, 1), listOf(1, 2, 1), 3
        )
        // Wide at (0,0), large at (1,0), normal fills (0,2)
        assertEquals(gp(0, 0, 0, 2, 1), result[0])
        assertEquals(gp(1, 1, 0, 2, 2), result[1])
        assertEquals(gp(2, 0, 2, 1, 1), result[2])
    }

    @Test
    fun gridEmpty() {
        assertEquals(emptyList<FavouriteRules.GridPlacement>(), FavouriteRules.packGrid(emptyList(), emptyList(), 3))
    }
}
