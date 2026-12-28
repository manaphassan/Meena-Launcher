package my.hana.meena.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import my.hana.meena.R
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.system.Movement
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.ui.hubs.MovementsPage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MovementsUiTest {
    @get:Rule val rule = createComposeRule()
    private val bank = MoneyAccount("a", "mae", AccountKind.BANK, "MYR", 0, 1, true)
    private val wallet = bank.copy(id = "b", name = "tng", kind = AccountKind.WALLET)
    private val debit = SpendingTransaction("d", "bank", "m", "wallet reload", "bank", 100.0, 100, "10:30 am",
        movement = Movement("MYR", "a"))
    private val receipt = debit.copy(id = "r", bank = "wallet", timestamp = 200, movement = Movement("MYR", "b", true))

    @Test fun matchNeedsConfirmationAndCanBeCancelled() {
        var saved: List<String?>? = null
        rule.setMeenaContent {
            MovementsPage(listOf(debit, receipt), listOf(bank, wallet), {},
                { row, from, to, match -> saved = listOf(row.id, from, to, match) }, {})
        }
        rule.onNodeWithText(str(R.string.move_possible)).performClick()
        rule.onNodeWithText(str(R.string.move_confirm)).performScrollTo().performClick()
        rule.onNodeWithText(str(R.string.action_no)).performClick()
        rule.runOnIdle { assertNull(saved) }
        rule.onNodeWithText(str(R.string.move_confirm)).performClick()
        rule.onNodeWithText(str(R.string.action_yes)).performClick()
        rule.runOnIdle { assertEquals(listOf("d", "a", "b", "r"), saved) }
    }

    @Test fun confirmedTransferHasAnUndoAction() {
        val linked = debit.copy(movement = Movement("MYR", "a", source = "a", destination = "b", receiptId = "r"))
        var undone: SpendingTransaction? = null
        rule.setMeenaContent {
            MovementsPage(listOf(linked), listOf(bank, wallet), {}, { _, _, _, _ -> }, { undone = it })
        }
        rule.onNodeWithText("mae to tng").performClick()
        rule.onNodeWithText(str(R.string.move_undo)).performClick()
        rule.runOnIdle { assertEquals(linked, undone) }
    }
}
