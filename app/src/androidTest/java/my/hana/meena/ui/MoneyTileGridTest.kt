package my.hana.meena.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import my.hana.meena.data.system.LiveFace
import my.hana.meena.ui.components.MoneyTileGrid
import my.hana.meena.ui.hubs.MoneyTile
import my.hana.meena.ui.hubs.MoneyTileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MoneyTileGridTest {
    @get:Rule val rule = createComposeRule()

    private val small = MoneyTile("cash", MoneyTileSize.SMALL, "wallet", "rm 12,345.67", "today")
    private val medium = MoneyTile("limit", MoneyTileSize.MEDIUM, "budget", "rm 120", "left", progress = 0.4f)
    private val wide = MoneyTile("week", MoneyTileSize.WIDE, "spending", "rm 17", "last week",
        bars = listOf(0.0, 2.0, 0.0, 5.0, 4.0, 6.0, 0.0))
    private val tiles = listOf(medium, small, wide)

    @Test fun missingAccountsStayAbsentDuringLedgerFailureAndSavedCardDebtIsLabelled() {
        val card = my.hana.meena.data.finance.MoneyAccount("card", "travel",
            my.hana.meena.data.finance.AccountKind.CREDIT, "MYR", 1200, 1L, false)
        val snapshot = my.hana.meena.ui.hubs.moneyTileSnapshot(listOf(card), emptyList(), emptyList(),
            null, "MYR", java.util.Calendar.getInstance())
        rule.setMeenaContent {
            val tiles = listOfNotNull(
                my.hana.meena.ui.hubs.moneyTile("account:gone", MoneyTileSize.SMALL, snapshot, "MYR",
                    enabled = true, ledgerReady = false, budgetsReady = false, accountsReady = true),
                my.hana.meena.ui.hubs.moneyTile("account:card", MoneyTileSize.WIDE, snapshot, "MYR",
                    enabled = false, ledgerReady = false, budgetsReady = false, accountsReady = true)
            )
            MoneyTileGrid(tiles, animate = false) {}
        }
        rule.onNodeWithTag("money-tile:account:gone").assertDoesNotExist()
        rule.onNodeWithText("last entered", substring = true).assertIsDisplayed()
        rule.onNodeWithText("owed", substring = true).assertIsDisplayed()
    }

    @Test fun tapsOpenTheCorrespondingTileIds() {
        val opened = mutableListOf<String>()
        rule.setMeenaContent {
            Box(Modifier.width(252.dp)) { MoneyTileGrid(tiles, animate = false) { opened.add(it) } }
        }
        tiles.forEach { rule.onNodeWithText(it.label).performClick() }
        rule.runOnIdle { assertEquals(tiles.map { it.id }, opened) }
    }

    @Test fun keyboardMovesThroughLargeTextTilesAndActivatesTheFocusedOne() {
        val opened = mutableListOf<String>()
        lateinit var input: androidx.compose.ui.input.InputModeManager
        rule.setMeenaContent {
            input = androidx.compose.ui.platform.LocalInputModeManager.current
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                MoneyTileGrid(listOf(small, wide), animate = false) { opened.add(it) }
            }
        }
        val first = rule.onNodeWithTag("money-tile:${small.id}")
        rule.runOnIdle { assertTrue(input.requestInputMode(androidx.compose.ui.input.InputMode.Keyboard)) }
        first.performSemanticsAction(SemanticsActions.RequestFocus)
        first.assertIsFocused().performKeyInput { pressKey(Key.Tab) }
        rule.onNodeWithTag("money-tile:${wide.id}").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        rule.runOnIdle { assertEquals(listOf(wide.id), opened) }
    }

    @Test fun narrowGridAt200PercentWrapsWithoutShrinkingEitherFace() {
        val back = LiveFace("-rm 98,765.43", "credit", "estimated amount owed since last entry")
        val tile = small.copy(caption = "amount owed, last entered", alternate = back)
        val opened = mutableListOf<String>()
        rule.setMeenaContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                Box(Modifier.width(252.dp)) { MoneyTileGrid(listOf(tile), animate = true) { opened.add(it) } }
            }
        }

        fun checkFace(label: String, value: String, caption: String) {
            val target = rule.onNodeWithTag("money-tile:${tile.id}").assertIsDisplayed().assertHasClickAction()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).assertWidthIsEqualTo(252.dp)
            val bounds = target.fetchSemanticsNode().boundsInRoot
            var bottom = bounds.top
            for (text in listOf(label, value, caption)) {
                val results = mutableListOf<TextLayoutResult>()
                val node = rule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
                node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
                val layout = results.single()
                assertEquals(2f, layout.layoutInput.density.fontScale, 0f)
                assertTrue(text, layout.layoutInput.style.fontSize.value >= 12f)
                assertFalse("$text: ${layout.size}, constraints=${layout.layoutInput.constraints}, width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight}, end=${layout.getLineRight(0)}", layout.hasVisualOverflow)
                assertEquals(text.length, layout.getLineEnd(layout.lineCount - 1))
                repeat(layout.lineCount) { assertFalse(text, layout.isLineEllipsized(it)) }
                val visible = node.fetchSemanticsNode().boundsInRoot
                assertEquals(text, layout.size.width.toFloat(), visible.width, 1f)
                assertEquals(text, layout.size.height.toFloat(), visible.height, 1f)
                assertTrue(text, visible.left >= bounds.left && visible.right <= bounds.right)
                assertTrue(text, visible.top >= bottom && visible.bottom <= bounds.bottom)
                bottom = visible.bottom
            }
            rule.onNodeWithText(caption).assertHasClickAction().performClick()
        }

        checkFace(tile.label, tile.value, tile.caption)
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(16_500)
        checkFace(back.secondary, back.primary, back.third)
        rule.runOnIdle { assertEquals(listOf(tile.id, tile.id), opened) }
    }

    @Test fun longAccountAt130PercentWrapsAndStaysIdentifiableAfterFlip() {
        val account = my.hana.meena.data.finance.MoneyAccount("a", "household savings for next years holiday",
            my.hana.meena.data.finance.AccountKind.BANK, "MYR", 123456789012L, 1L, true)
        val snapshot = my.hana.meena.ui.hubs.moneyTileSnapshot(listOf(account), emptyList(), emptyList(),
            null, "MYR", java.util.Calendar.getInstance())
        rule.setMeenaContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                val tile = checkNotNull(my.hana.meena.ui.hubs.moneyTile("account:a", MoneyTileSize.SMALL,
                    snapshot, "MYR", false, false, false, true))
                Box(Modifier.width(252.dp)) { MoneyTileGrid(listOf(tile.copy(caption = "saved")), true) {} }
            }
        }
        rule.onNodeWithText(account.name).assertWidthIsEqualTo(252.dp).assertHasClickAction()
        rule.onNodeWithText("rm 1,234,567,890.12").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(16_500)
        rule.onNodeWithText("last entered").assertIsDisplayed()
        rule.onNodeWithText(account.name).assertHasClickAction().assertIsDisplayed()
    }

    @Test fun narrowGridAt130PercentKeepsSpansAndFullAmounts() {
        rule.setMeenaContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.3f)) {
                Box(Modifier.width(252.dp)) { MoneyTileGrid(tiles, animate = false) {} }
            }
        }
        rule.onNodeWithText(small.label).assertWidthIsEqualTo(80.dp).assertHeightIsEqualTo(80.dp)
        rule.onNodeWithText(medium.label).assertWidthIsEqualTo(166.dp).assertHeightIsEqualTo(166.dp)
        rule.onNodeWithText(wide.label).assertWidthIsEqualTo(252.dp).assertHeightIsEqualTo(80.dp)
        tiles.forEach { tile ->
            val results = mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(tile.value, useUnmergedTree = true).assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
            val layout = results.single()
            assertFalse("${tile.id}: ${layout.size}, width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight}, line=${layout.getLineRight(0)}", layout.hasVisualOverflow)
            assertFalse(layout.isLineEllipsized(0))
        }
    }

    @Test fun financialTilePrivacyHidesBothFacesAndReviewIsAbsentWithoutFlags() {
        val visible = mutableStateOf(true)
        val settings = my.hana.meena.data.model.MeenaUserSettings(moneyTiles = mapOf("budget" to "wide", "review" to "small"))
        rule.setMeenaContent { my.hana.meena.ui.hubs.TodayMoneyTiles(settings, visible.value, true) {} }
        rule.waitUntil(5000) { rule.onAllNodesWithTag("money-tile:budget").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("money-tile:review").assertDoesNotExist()
        rule.runOnIdle { visible.value = false }
        rule.onNodeWithTag("money-tile:budget").assertDoesNotExist()
        try {
            rule.runOnIdle { my.hana.meena.data.system.PrivacyVeil.toggle(); visible.value = true }
            rule.onNodeWithTag("money-tile:budget").assertDoesNotExist()
            rule.onNodeWithText(str(my.hana.meena.R.string.money_tile_hidden)).assertIsDisplayed()
        } finally { rule.runOnIdle { my.hana.meena.data.system.PrivacyVeil.show() } }
    }

    @Test fun flipAndPeekPauseAndRespectReducedMotion() {
        val pause = mutableStateOf(true)
        val reduce = mutableStateOf(false)
        val faces = listOf(small, wide).map { it.copy(alternate = LiveFace("next ${it.id}", "other face")) }
        rule.setMeenaContent {
            CompositionLocalProvider(my.hana.meena.ui.components.LocalLiveTilePaused provides pause.value) {
                MoneyTileGrid(faces, animate = !reduce.value) {}
            }
        }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(17_000)
        faces.forEach { rule.onNodeWithText(it.value).assertIsDisplayed() }
        rule.runOnIdle { pause.value = false }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(16_500)
        faces.forEach { rule.onNodeWithText("next ${it.id}").assertIsDisplayed() }
        rule.runOnIdle { reduce.value = true }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(17_000)
        faces.forEach { rule.onNodeWithText(it.value).assertIsDisplayed() }
    }

    @Test fun replacingThenHidingSeriesRemovesPrivateText() {
        val first = small.copy(alternate = LiveFace("old amount", "old account"))
        val current = mutableStateOf(listOf(first))
        rule.setMeenaContent { MoneyTileGrid(current.value, animate = true) {} }
        rule.onNodeWithText(first.value).assertIsDisplayed()
        val next = first.copy(value = "rm 42", alternate = LiveFace("next amount", "next account"))
        rule.runOnIdle { current.value = listOf(next) }
        rule.onNodeWithText(next.value).assertIsDisplayed()
        rule.onNodeWithText(first.value, useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("old amount", useUnmergedTree = true).assertDoesNotExist()
        rule.runOnIdle { current.value = emptyList() }
        listOf(next.label, next.value, next.caption, "next amount", "next account").forEach {
            rule.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist()
        }
    }
}
