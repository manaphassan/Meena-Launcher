package my.hana.meena.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import my.hana.meena.R
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.ui.hubs.MoneyTilePicker
import my.hana.meena.ui.hubs.SpendingDetailHost
import my.hana.meena.ui.hubs.SpendingTarget
import my.hana.meena.ui.hubs.SpendingView
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MoneyTilePickerTest {
    @get:Rule val rule = createComposeRule()
    private val account = MoneyAccount("A_1", "daily", AccountKind.BANK, "MYR", 100, 1L, true)
    private val saves = mutableListOf<Map<String, String>>()
    private var backs = 0

    private fun show(pins: Map<String, String> = emptyMap(), enabled: Boolean = true) {
        rule.setMeenaContent {
            MoneyTilePicker(pins, listOf(account, account), enabled, { saves.add(it) }, { backs++ })
        }
    }

    private fun choose(row: String, size: String) {
        rule.onNodeWithText(row).performScrollTo().performClick()
        rule.onNode(hasText(size) and hasAnyAncestor(isDialog())).performClick()
    }

    @Test fun startsOffAndSavesOnlyExplicitChoicesById() {
        show()
        rule.onAllNodesWithText("off").assertCountEquals(5)
        choose(str(R.string.accounts_total), "small")
        choose(str(R.string.widget_name_spending), "medium")
        choose(str(R.string.spending_budget), "wide")
        choose("review", "small")
        choose("daily", "medium")
        choose("daily", "wide")
        rule.runOnIdle { assertTrue(saves.isEmpty()) }
        rule.onNodeWithText("save").performClick()
        rule.runOnIdle {
            assertEquals(mapOf("available" to "small", "spending" to "medium", "budget" to "wide",
                "review" to "small", "account:A_1" to "wide"), saves.single())
        }
    }

    @Test fun removesMissingAccountAndKeepsValidPinsWhileTrackingIsOff() {
        show(mapOf("account:gone" to "wide", "available" to "small", "budget" to "invalid",
            "unknown" to "medium"), enabled = false)
        rule.onNodeWithText(str(R.string.accounts_total)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.balance_snapshots)).assertExists()
        choose("missing account", "off")
        rule.onNodeWithText("save").performClick()
        rule.runOnIdle { assertEquals(mapOf("available" to "small"), saves.single()) }
    }

    @Test fun unavailableAccountsNeverLookDeletedAndSavingKeepsTheirPins() {
        val failed = mutableStateOf(false)
        val pins = mapOf("account:A_1" to "wide")
        rule.setMeenaContent {
            MoneyTilePicker(pins, null, true, { saves.add(it) }, {},
                onRetryAccounts = if (failed.value) ({ failed.value = false }) else null)
        }
        rule.onNodeWithText(str(R.string.accounts_load)).assertExists()
        rule.onNodeWithText(str(R.string.money_tiles_missing)).assertDoesNotExist()
        choose(str(R.string.money_tiles_review), "small")
        rule.runOnIdle { failed.value = true }
        rule.onNodeWithText(str(R.string.money_tiles_missing)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.accounts_load_error)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.accounts_load)).assertExists()
        rule.onNodeWithText("save").performClick()
        rule.runOnIdle { assertEquals(pins + ("review" to "small"), saves.single()) }
    }

    @Test fun successfulEmptyReadAllowsRemovingMissingPin() {
        val accounts = mutableStateOf<List<MoneyAccount>?>(null)
        rule.setMeenaContent {
            MoneyTilePicker(mapOf("account:gone" to "wide"), accounts.value, true, { saves.add(it) }, {})
        }
        rule.runOnIdle { accounts.value = emptyList() }
        choose(str(R.string.money_tiles_missing), "off")
        rule.onNodeWithText("save").performClick()
        rule.runOnIdle { assertTrue(saves.single().isEmpty()) }
    }

    @Test fun repeatSpendingAndReviewVisitsDiscardRememberedDetailState() {
        val visit = mutableStateOf(SpendingTarget(SpendingPeriod.DAY))
        lateinit var filter: androidx.compose.runtime.MutableState<String?>
        rule.setMeenaContent {
            SpendingDetailHost(visit.value) {
                filter = remember { mutableStateOf<String?>(null) }
            }
        }
        for (next in listOf(SpendingTarget(SpendingPeriod.DAY), SpendingTarget(view = SpendingView.REVIEW),
            SpendingTarget(view = SpendingView.REVIEW))) {
            rule.runOnIdle {
                filter.value = "merchant"
                visit.value = next
            }
            rule.runOnIdle { assertNull(filter.value) }
        }
    }

    @Test fun cancelDiscardsDraft() {
        val pins = mutableMapOf("account:A_1" to "wide")
        show(pins)
        choose("daily", "off")
        rule.onNodeWithText("cancel").performClick()
        rule.runOnIdle {
            assertEquals(1, backs)
            assertTrue(saves.isEmpty())
            assertEquals(mapOf("account:A_1" to "wide"), pins)
        }
    }
}
