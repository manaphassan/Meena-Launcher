package my.hana.meena.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import my.hana.meena.R
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.MoneyAccountStore
import my.hana.meena.data.system.BatchStore
import my.hana.meena.data.system.FieldCipher
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.data.system.monthlyLimitKey
import my.hana.meena.ui.hubs.BudgetPage
import my.hana.meena.ui.hubs.MoneyAccounts
import my.hana.meena.ui.hubs.SpendingRow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class MoneyAccessibilityTest(private val percent: Int) {
    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}%")
        fun scales() = listOf(100, 130, 200)
    }

    @get:Rule val rule = createComposeRule()

    private fun narrow(content: @Composable () -> Unit) = rule.setMeenaContent {
        BoxWithConstraints {
            // The editor opens in a separate full-width dialog, outside the sized box.
            val density = Density(LocalDensity.current.density * maxOf(1f, maxWidth / 320.dp), percent / 100f)
            CompositionLocalProvider(LocalDensity provides density) {
                Box(Modifier.size(320.dp, 480.dp)) { content() }
            }
        }
    }

    private fun target(label: Int) = rule.onNodeWithText(str(label)).performScrollTo()
        .assertIsDisplayed().assertIsEnabled().assertHasClickAction()
        .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)

    private fun amount(text: String) {
        val node = rule.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
        val results = mutableListOf<TextLayoutResult>()
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertEquals(percent / 100f, layout.layoutInput.density.fontScale, 0f)
        assertFalse("$text: ${layout.size}, ${layout.layoutInput.constraints}, end=${layout.getLineRight(0)}", layout.hasVisualOverflow)
        assertEquals(text, text.length, layout.getLineEnd(layout.lineCount - 1))
        repeat(layout.lineCount) { assertFalse(text, layout.isLineEllipsized(it)) }
        val visible = node.fetchSemanticsNode().boundsInRoot
        assertTrue("$text clipped: ${layout.size} in $visible", layout.size.width <= visible.width + 1f &&
            layout.size.height <= visible.height + 1f)
    }

    @Test fun accountEditorLabelsOpeningBalanceAndActions() {
        val bank = MoneyAccount("a", "daily", AccountKind.BANK, "MYR", 123456L, 1L, true)
        val fixture = object : BatchStore, FieldCipher {
            override fun get(key: String) = Json.encodeToString(listOf(bank))
            override fun decryptOrNull(encoded: String) = encoded
            override fun encrypt(plain: String) = error("read only")
            override fun put(key: String, value: String) = false
            override fun remove(key: String) = false
            override fun commit(values: Map<String, String?>) = false
        }
        val store = MoneyAccountStore(fixture, fixture)
        narrow { MoneyAccounts(true, "MYR", store, openAccountId = bank.id) }
        rule.waitUntil(5000) { rule.onAllNodesWithText(str(R.string.accounts_edit)).fetchSemanticsNodes().isNotEmpty() }
        for (label in listOf(R.string.accounts_name, R.string.accounts_opening)) {
            rule.onNodeWithText(str(label)).performScrollTo().assertIsDisplayed()
            val bounds = rule.onNode(hasContentDescription(str(label)) and hasSetTextAction()).performScrollTo()
                .assertIsDisplayed().assertIsEnabled().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
                .getUnclippedBoundsInRoot()
            assertTrue("${str(label)} not narrow: $bounds", bounds.right - bounds.left <= 273.dp)
        }
        amount("1234.56")
        target(R.string.accounts_type)
        target(R.string.accounts_include).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        target(R.string.accounts_link_app)
        target(R.string.action_save)
        target(R.string.action_cancel)
    }

    @Test fun budgetShowsFullRemainingAndSpentAmountsBeforeCategoryActions() {
        narrow { BudgetPage(emptyList(), mapOf(monthlyLimitKey("MYR") to 6000.0), "MYR", "rm", {}) { _, _ -> false } }
        val list = rule.onNode(hasScrollToIndexAction())
        val remaining = str(R.string.spending_budget_remaining).format("rm", "6,000.00", "rm", "6,000.00")
        list.performScrollToNode(hasText(remaining))
        amount(remaining)
        amount(str(R.string.budget_used).format("rm 0.00", "6,000.00"))
        list.performScrollToNode(hasText(str(R.string.budget_change)))
        target(R.string.budget_change)
        list.performScrollToNode(hasText("food"))
        rule.onNodeWithText("food").performScrollTo().assertIsDisplayed().assertHasClickAction()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test fun reviewRowKeepsAmountAndBothDecisionsReachable() {
        val row = SpendingTransaction("a", "bank", "t", "market", "food", 6000.0, 1L, "02:30 PM")
        narrow {
            Column(Modifier.size(252.dp, 320.dp).verticalScroll(rememberScrollState())) {
                SpendingRow(row, "rm", duplicate = row.copy(id = "b", bank = "wallet"), onReview = {})
            }
        }
        target(R.string.spending_possible_duplicate).assert(hasText("market") and hasText("rm 6,000.00"))
            .performClick()
        target(R.string.spending_confirm_duplicate)
        target(R.string.spending_keep_both)
        amount("rm 6,000.00")
    }
}
