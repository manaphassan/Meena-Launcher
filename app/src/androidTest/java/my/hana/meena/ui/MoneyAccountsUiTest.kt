package my.hana.meena.ui

import android.content.Context
import android.os.Looper
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import my.hana.meena.R
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.MoneyAccountStore
import my.hana.meena.data.system.KeystoreSecretsManager
import my.hana.meena.data.system.SharedPrefsStore
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.ui.hubs.MoneyAccounts
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MoneyAccountsUiTest {
    @get:Rule val rule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "qa-accounts-${UUID.randomUUID()}"
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    private val store = MoneyAccountStore(SharedPrefsStore(prefs), KeystoreSecretsManager.fieldCipher)
    private val visible = mutableStateOf(true)

    @After fun cleanup() { context.deleteSharedPreferences(name) }

    private fun show(onChanged: () -> Unit = {}) {
        rule.setMeenaContent { MoneyAccounts(visible.value, "MYR", store, onAccountsChanged = onChanged) }
        rule.waitUntil(5000) { rule.onAllNodesWithText(str(R.string.accounts_add)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(id: Int) = rule.onNodeWithText(str(id)).performScrollTo().performClick()
    private fun type(id: Int, value: String) = rule.onNodeWithContentDescription(str(id)).performScrollTo().performTextReplacement(value)
    private fun waitForText(text: String) = rule.waitUntil(5000) {
        rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    @Test fun linkAndUnlinkBankingAppAndClearSelectionForCash() {
        val bank = MoneyAccount("a", "daily", AccountKind.BANK, "MYR", 100, 1L, true)
        assertTrue(store.save(bank, null))
        show()
        rule.onNodeWithText("daily").performClick()
        rule.onNodeWithText(str(R.string.accounts_no_link)).assertExists()
        tap(R.string.accounts_link_app)
        rule.onNodeWithText("maybank mae").performClick()
        rule.onNodeWithText(str(R.string.accounts_link_notice)).assertExists()
        tap(R.string.action_save)
        waitForText(context.getString(R.string.accounts_linked_to, "maybank mae"))
        assertEquals("com.maybank2u.life", store.load()!!.single().linkedApp)
        rule.onNodeWithText("daily").performClick()
        tap(R.string.accounts_link_app)
        rule.onNodeWithText(str(R.string.accounts_no_link)).performClick()
        tap(R.string.action_save)
        rule.waitUntil(5000) { store.load() == listOf(bank) }
        rule.waitUntil(5000) { rule.onAllNodesWithText(str(R.string.accounts_edit)).fetchSemanticsNodes().isEmpty() }
        waitForText("daily")
        rule.onNodeWithText("daily").performClick()
        tap(R.string.accounts_link_app)
        rule.onNodeWithText("maybank mae").performClick()
        tap(R.string.accounts_type)
        rule.onNodeWithText(str(R.string.accounts_cash)).performClick()
        rule.onNodeWithText(str(R.string.accounts_link_app)).assertDoesNotExist()
        tap(R.string.action_save)
        rule.waitUntil(5000) { store.load()?.singleOrNull()?.kind == AccountKind.CASH }
        assertNull(store.load()!!.single().linkedApp)
    }

    @Test fun saveEditHideAndRemoveWithoutWritingPlaintext() {
        val changes = mutableListOf<Int>()
        show { changes.add(store.load()!!.size) }
        rule.onNodeWithText(str(R.string.accounts_add)).performClick()
        type(R.string.accounts_name, "daily wallet")
        tap(R.string.accounts_type)
        rule.onNodeWithText(str(R.string.accounts_wallet)).performClick()
        type(R.string.accounts_opening, "120.35")
        tap(R.string.action_save)
        waitForText("daily wallet")
        rule.waitUntil(5000) { store.load()?.size == 1 }
        val row = store.load()!!.single()
        assertEquals(12035L, row.openingMinor)
        assertEquals(AccountKind.WALLET, row.kind)
        assertTrue(row.included)
        assertFalse(prefs.all.toString().contains("daily wallet"))
        rule.runOnIdle { visible.value = false }
        rule.onNodeWithText("daily wallet").assertDoesNotExist()
        rule.onNodeWithText("120.35", substring = true).assertDoesNotExist()
        rule.runOnIdle { visible.value = true }
        waitForText("daily wallet")
        rule.onNodeWithText("daily wallet").performClick()
        type(R.string.accounts_opening, "200")
        tap(R.string.action_save)
        rule.waitUntil(5000) { store.load()?.singleOrNull()?.openingMinor == 20000L }
        waitForText("daily wallet")
        rule.onNodeWithText("daily wallet").performClick()
        tap(R.string.accounts_remove)
        rule.onNodeWithText(str(R.string.action_yes)).performClick()
        rule.waitUntil(5000) { store.load()?.isEmpty() == true }
        rule.waitUntil(5000) { changes.size == 3 }
        assertEquals(listOf(1, 1, 0), changes)
        rule.onNodeWithText("daily wallet").assertDoesNotExist()
    }

    @Test fun ledgerReadsStayOffMainAndPendingRefreshCannotExposeOldBalances() {
        val bank = MoneyAccount("a", "daily", AccountKind.BANK, "MYR", 10000, 1L, true)
        assertTrue(store.save(bank, null))
        val payment = SpendingTransaction("p", "bank", "b", "shop", "c", 25.0, 2L, "t",
            movement = my.hana.meena.data.system.Movement("MYR", source = bank.id))
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        val blocked = object : AbstractList<SpendingTransaction>() {
            override val size = 1000
            override fun get(index: Int): SpendingTransaction {
                check(Looper.myLooper() != Looper.getMainLooper()) { "ledger read on main" }
                started.countDown()
                check(release.await(10, TimeUnit.SECONDS))
                return payment.copy(id = index.toString())
            }
        }
        val ledger = mutableStateOf(emptyList<SpendingTransaction>())
        rule.setMeenaContent { MoneyAccounts(visible.value, "MYR", store, movements = ledger.value) }
        waitForText("rm 100.00")
        try {
            rule.runOnIdle { ledger.value = blocked }
            rule.waitUntil(5000) { started.count == 0L }
            rule.onAllNodesWithText("rm 100.00").assertCountEquals(0)
            rule.runOnIdle { visible.value = false }
            rule.onNodeWithText("daily").assertDoesNotExist()
        } finally {
            release.countDown()
        }
        rule.onNodeWithText("daily").assertDoesNotExist()
        rule.runOnIdle {
            ledger.value = listOf(payment)
            visible.value = true
        }
        waitForText("daily")
        rule.onAllNodesWithText("rm 75.00").assertCountEquals(2)
    }

    @Test fun reconcileAndUndoPreserveOpeningAndNeverReplayAnEarlierPayment() {
        val bank = MoneyAccount("a", "daily", AccountKind.BANK, "MYR", 10000, 1L, true)
        assertTrue(store.save(bank, null))
        val payment = my.hana.meena.data.system.SpendingTransaction("p", "bank", "b", "shop", "c", 25.0, 2L, "t",
            movement = my.hana.meena.data.system.Movement("MYR", source = bank.id))
        rule.setMeenaContent { MoneyAccounts(true, "MYR", store, movements = listOf(payment)) }
        waitForText("daily")
        rule.onAllNodesWithText("rm 75.00").assertCountEquals(2)
        rule.onNodeWithText("daily").performClick()
        tap(R.string.balance_confirm)
        type(R.string.balance_actual, "80.25")
        tap(R.string.action_save)
        rule.waitUntil(5000) { store.load()?.single()?.confirmations?.size == 1 }
        waitForText("daily")
        rule.onAllNodesWithText("rm 80.25").assertCountEquals(2)
        val saved = store.load()!!.single()
        assertEquals(10000L, saved.openingMinor)
        assertEquals("75.00", saved.confirmations.single().priorEstimate)
        assertFalse(prefs.all.toString().contains("75.00"))
        rule.onNodeWithText("daily").performClick()
        tap(R.string.balance_confirm)
        tap(R.string.balance_undo)
        rule.onNodeWithText(str(R.string.action_yes)).performClick()
        rule.waitUntil(5000) { store.load()!!.single().confirmations.single().undone }
        waitForText("daily")
        rule.onAllNodesWithText("rm 75.00").assertCountEquals(2)
    }

    @Test fun disabledTrackingUsesLastEnteredSnapshotNotAnEstimate() {
        val bank = MoneyAccount("a", "daily", AccountKind.BANK, "MYR", 10000, 1L, true)
        assertTrue(store.save(bank, null))
        assertTrue(store.confirm(bank, my.hana.meena.data.finance.BalanceConfirmation(2, 8500, "75.00")))
        rule.setMeenaContent { MoneyAccounts(true, "MYR", store, movements = null) }
        waitForText("daily")
        rule.onNodeWithText(str(R.string.accounts_total)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.balance_snapshots)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.balance_off)).assertIsDisplayed()
        rule.onAllNodesWithText("rm 85.00").assertCountEquals(2)
    }

    @Test fun overviewKeepsCurrenciesSeparateAndOmitsExcludedFundsAndCardDebt() {
        val bank = MoneyAccount("a", "bank funds", AccountKind.BANK, "MYR", 12345, 1L, true)
        val rows = listOf(bank,
            bank.copy(id = "b", name = "pocket", kind = AccountKind.CASH, openingMinor = 55),
            bank.copy(id = "c", name = "reserve", kind = AccountKind.SAVINGS, included = false),
            bank.copy(id = "d", name = "card", kind = AccountKind.CREDIT, included = false),
            bank.copy(id = "e", name = "travel", currency = "JPY", openingMinor = 750))
        rows.forEach { assertTrue(store.save(it, null)) }
        show()
        rule.onNodeWithText("rm 124.00").assertIsDisplayed()
        rule.onAllNodesWithText("jpy 750").assertCountEquals(2)
        rule.onNodeWithText(str(R.string.accounts_excluded), substring = true).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.accounts_owed), substring = true).assertIsDisplayed()
    }

    @Test fun creditCannotContributeToCashAndHidingDismissesTheEditor() {
        show()
        rule.onNodeWithText(str(R.string.accounts_add)).performClick()
        tap(R.string.accounts_type)
        rule.onNodeWithText(str(R.string.accounts_credit)).performClick()
        rule.onNodeWithText(str(R.string.accounts_include)).assertDoesNotExist()
        type(R.string.accounts_name, "credit")
        type(R.string.accounts_owed, "42.50")
        tap(R.string.action_save)
        rule.waitUntil(5000) { store.load()?.singleOrNull()?.included == false }
        waitForText("credit")
        rule.onNodeWithText(str(R.string.accounts_total)).assertDoesNotExist()
        rule.onNodeWithText("credit").performClick()
        rule.onNodeWithContentDescription(str(R.string.accounts_owed)).assertExists()
        rule.runOnIdle { visible.value = false }
        rule.onNodeWithContentDescription(str(R.string.accounts_owed)).assertDoesNotExist()
    }
}
