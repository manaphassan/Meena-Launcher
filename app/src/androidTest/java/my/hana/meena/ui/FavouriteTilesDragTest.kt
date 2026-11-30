package my.hana.meena.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.DpRect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import my.hana.meena.R
import my.hana.meena.data.system.DeviceAppInfo
import my.hana.meena.data.system.InstalledAppsRepository
import my.hana.meena.ui.components.FavouriteTiles
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Hold and drag to move a favourite tile (0.2.4). Uses the phone's own launcher apps, since tiles
 * only show apps that are installed.
 */
@RunWith(AndroidJUnit4::class)
class FavouriteTilesDragTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var apps: List<DeviceAppInfo>
    private val moves = mutableListOf<Pair<Int, Int>>()
    private val launched = mutableListOf<String>()

    @Before
    fun loadApps() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        apps = runBlocking { InstalledAppsRepository.loadInstalledApps(context) }
            .filter { it.isRealApp && it.shortcutId == null }
            .distinctBy { it.label.lowercase() }
            .take(3)
        assumeTrue("needs 3 launcher apps on the phone", apps.size == 3)
    }

    private fun show() = rule.setMeenaContent {
        FavouriteTiles(
            pinnedAppIds = apps.map { it.packageName },
            notificationCounts = emptyMap(),
            isMonochrome = true,
            onLaunchApp = { launched += it },
            onOpenApps = {},
            onTogglePin = {},
            onMoveApp = { from, to -> moves += from to to }
        )
    }

    private fun tile(index: Int): SemanticsNodeInteraction =
        rule.onNode(hasContentDescription(apps[index].label.lowercase()) and hasClickAction())

    private fun centre(rect: DpRect): Offset =
        with(rule.density) { Offset(((rect.left + rect.right) / 2).toPx(), ((rect.top + rect.bottom) / 2).toPx()) }

    /** Holds [from] past the long press time, then slides the finger by [delta] and lets go. */
    private fun holdAndDrag(from: SemanticsNodeInteraction, delta: Offset) {
        from.performTouchInput {
            down(center)
            move(delayMillis = viewConfiguration.longPressTimeoutMillis + 100)
            val steps = 20
            repeat(steps) { moveBy(delta / steps.toFloat()) }
            up()
        }
    }

    @Test
    fun tapOpensTheApp() {
        show()
        tile(1).performClick()
        rule.runOnIdle {
            assertEquals(listOf(apps[1].packageName), launched)
            assertEquals(emptyList<Pair<Int, Int>>(), moves)
        }
    }

    @Test
    fun dragOntoAnotherTileMovesIt() {
        show()
        val delta = centre(tile(1).getBoundsInRoot()) - centre(tile(0).getBoundsInRoot())
        holdAndDrag(tile(0), delta)
        rule.runOnIdle {
            assertEquals(listOf(0 to 1), moves)
            assertEquals(emptyList<String>(), launched)
        }
        // Dropped without a move it would open the menu; a real move doesn't.
        rule.onNodeWithText(str(R.string.favourites_move_right)).assertDoesNotExist()
    }

    @Test
    fun dragBackwardsMovesToTheEarlierSlot() {
        show()
        val delta = centre(tile(0).getBoundsInRoot()) - centre(tile(2).getBoundsInRoot())
        holdAndDrag(tile(2), delta)
        rule.runOnIdle { assertEquals(listOf(2 to 0), moves) }
    }

    @Test
    fun dropOnEmptySpaceMovesNothing() {
        show()
        // Straight down one row lands on the add tile, which isn't a slot.
        val bounds = tile(0).getBoundsInRoot()
        val rowHeight = with(rule.density) { (bounds.bottom - bounds.top).toPx() }
        holdAndDrag(tile(0), Offset(0f, rowHeight * 1.1f))
        rule.runOnIdle {
            assertEquals(emptyList<Pair<Int, Int>>(), moves)
            assertEquals(emptyList<String>(), launched)
        }
        rule.onNodeWithText(str(R.string.favourites_move_right)).assertDoesNotExist()
    }

    @Test
    fun holdWithoutMovingOpensTheMenu() {
        show()
        tile(0).performTouchInput { longClick() }
        rule.onNodeWithText(str(R.string.favourites_move_right)).assertIsDisplayed()
        // The first tile has nothing to its left.
        rule.onNodeWithText(str(R.string.favourites_move_left)).assertDoesNotExist()
        rule.runOnIdle { assertEquals(emptyList<String>(), launched) }
    }

    @Test
    fun menuMoveRightMovesOneSlot() {
        show()
        tile(0).performTouchInput { longClick() }
        rule.onNodeWithText(str(R.string.favourites_move_right)).performClick()
        rule.runOnIdle { assertEquals(listOf(0 to 1), moves) }
        rule.onNodeWithText(str(R.string.favourites_move_right)).assertDoesNotExist()
    }
}
