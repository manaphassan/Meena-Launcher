package my.hana.meena.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import my.hana.meena.R
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.ui.hubs.TransactionSearch
import my.hana.meena.ui.hubs.BudgetPage
import my.hana.meena.data.system.monthlyLimitKey
import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TransactionSearchUiTest {
    @get:Rule val rule = createComposeRule()
    private val row = SpendingTransaction("a", "bank", "b", "market", "bank", 1234.5, 100, "10:30 am")

    private fun awaitResult(text: String) {
        rule.waitUntil(5_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
    }

    @Test fun combinesQueryAndStatusThenClearsAndReturns() {
        var back = false
        rule.setMeenaContent {
            TransactionSearch(listOf(row, row.copy(id = "b", merchant = "bakery", entryDecision = EntryDecision.EXCLUDE)),
                emptyList(), emptySet(), "rm") { back = true }
        }
        rule.onNodeWithText(str(R.string.tx_filters)).performClick()
        rule.onNodeWithText(str(R.string.tx_status)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.spending_excluded_status)).performClick()
        rule.onNodeWithText(str(R.string.tx_apply)).performScrollTo().performClick()
        awaitResult("bakery")
        rule.onNodeWithText("bakery").assertHasNoClickAction()
        rule.onNodeWithText("market").assertDoesNotExist()
        rule.onNode(hasSetTextAction()).performTextInput("market")
        awaitResult(str(R.string.tx_none))
        rule.onNodeWithText(str(R.string.action_clear_all)).performClick()
        awaitResult("market")
        rule.onNodeWithText(str(R.string.settings_page_money)).performClick()
        rule.runOnIdle { assertTrue(back) }
    }

    @Test fun setOverallBudgetBeforeFirstPaymentThenClearWithoutChangingCategory() {
        val limits = mutableStateOf(mapOf("food" to 50.0))
        rule.setMeenaContent {
            BudgetPage(emptyList(), limits.value, "MYR", "rm", {}, { key, limit ->
                limits.value = if (limit > 0) limits.value + (key to limit) else limits.value - key
                true
            })
        }
        rule.onNodeWithText(str(R.string.spending_budget_set)).performClick()
        rule.onNode(hasSetTextAction()).performTextReplacement("200.05")
        rule.onNodeWithText(str(R.string.action_save)).performClick()
        rule.waitUntil(5000) { limits.value[monthlyLimitKey("MYR")] == 200.05 }
        rule.onNodeWithText(str(R.string.budget_daily)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.budget_change)).performClick()
        rule.onNodeWithText(str(R.string.spending_budget_clear)).performClick()
        rule.waitUntil(5000) { monthlyLimitKey("MYR") !in limits.value }
        assertEquals(mapOf("food" to 50.0), limits.value)
    }

    @Test fun legacyLimitRequiresConfirmationAndDoesNotFollowCurrencyChanges() {
        val currency = mutableStateOf("MYR")
        val limits = mutableStateOf(mapOf("food" to 50.0))
        rule.setMeenaContent {
            BudgetPage(emptyList(), limits.value, currency.value, currency.value.lowercase(), {}) { key, limit ->
                limits.value = mapOf(key to limit)
                true
            }
        }
        awaitResult(str(R.string.budget_confirm_currency))
        rule.onNodeWithText("food").performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).assertTextEquals("50")
        rule.onNodeWithText(str(R.string.action_save)).performClick()
        rule.waitUntil(5000) { limits.value["@category:MYR:food"] == 50.0 }
        rule.waitUntil(5000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }
        rule.runOnIdle { currency.value = "USD" }
        rule.onNodeWithText("food").performScrollTo().performClick()
        rule.onNode(hasSetTextAction()).assertTextEquals("")
    }

    @Test fun searchesPastFirstScreen() {
        val rows = List(1000) { row.copy(id = it.toString(), merchant = "shop $it") }
        rule.setMeenaContent { TransactionSearch(rows, emptyList(), emptySet(), "rm") {} }
        rule.onNode(hasSetTextAction()).performTextInput("999")
        awaitResult("shop 999")
    }
}
