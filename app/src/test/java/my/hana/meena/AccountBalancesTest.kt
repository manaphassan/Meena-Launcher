package my.hana.meena

import java.math.BigDecimal
import my.hana.meena.data.finance.AccountBalance
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.finance.BalanceConfirmation
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.availableTotals
import my.hana.meena.data.finance.estimateBalances
import my.hana.meena.data.system.DuplicateReview
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.Movement
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.data.system.movementHistory
import my.hana.meena.ui.hubs.nextBalanceDue
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountBalancesTest {
    private val mae = MoneyAccount("mae", "daily", AccountKind.BANK, "MYR", 100000, 1, true)
    private val tng = MoneyAccount("tng", "wallet", AccountKind.WALLET, "MYR", 2000, 1, true)
    private val accounts = listOf(mae, tng)
    private val debit = SpendingTransaction("debit", "MAE", "mae", "TNG", "", 100.0, 5, "",
        movement = Movement("MYR", "mae"))
    private val receipt = debit.copy(id = "receipt", movement = Movement("MYR", "tng", incoming = true))
    private val reload = debit.copy(movement = Movement("MYR", "mae", source = "mae",
        destination = "tng", receiptId = receipt.id))
    private val payment = debit.copy(id = "purchase", amount = 12.35, timestamp = 10,
        movement = Movement("MYR", linkedId = "mae", source = "tng"))
    private val zero = BigDecimal("0.00")
    private val hundred = BigDecimal("100.00")

    @Test fun pairedReloadMovesMoneyOnceAndExplicitPaymentOverridesAppHint() {
        val rows = movementHistory(listOf(receipt, reload, payment))
        val balances = estimateBalances(accounts, rows, 10)
        assertEquals(listOf(
            AccountBalance(mae, 1, BigDecimal("1000.00"), zero, zero, zero, hundred, BigDecimal("900.00"), 0, 1),
            AccountBalance(tng, 1, BigDecimal("20.00"), zero, BigDecimal("12.35"), hundred, zero,
                BigDecimal("107.65"), 0, 2)
        ), balances)
        assertEquals(mapOf("MYR" to BigDecimal("1007.65")), availableTotals(balances))
    }

    @Test fun nextBalanceDueAdvancesAcrossConfirmedLegsOnly() {
        val rows = movementHistory(listOf(payment, receipt.copy(timestamp = 7), reload,
            debit.copy(id = "hint", timestamp = 4),
            payment.copy(id = "excluded", timestamp = 6, entryDecision = EntryDecision.EXCLUDE),
            reload.copy(id = "partial", timestamp = 8, movement = reload.movement!!.copy(receiptId = "missing"))))
        assertEquals(5L, nextBalanceDue(rows, 3))
        assertEquals(7L, nextBalanceDue(rows, 5))
        assertEquals(10L, nextBalanceDue(rows, 7))
        assertEquals(null, nextBalanceDue(rows, 10))
        val receiptFirst = movementHistory(listOf(reload.copy(timestamp = 9), receipt))
        assertEquals(5L, nextBalanceDue(receiptFirst, 4))
        assertEquals(9L, nextBalanceDue(receiptFirst, 5))
    }

    @Test fun pairedLegsUseTheirOwnCutoffsAndFutureChecks() {
        val cutoff = listOf(mae.copy(confirmedAt = 5), tng.copy(confirmedAt = 5))
        val laterReceipt = movementHistory(listOf(receipt.copy(timestamp = 7), reload))
        assertEquals(1, laterReceipt.size)
        val balances = estimateBalances(cutoff, laterReceipt, 7)
        assertEquals(listOf(0, 1), balances.map { it.applied })
        assertEquals(BigDecimal("120.00"), balances.last().amount)
        val earlierReceipt = listOf(reload.copy(timestamp = 7), receipt)
        assertEquals(listOf(1, 0), estimateBalances(cutoff, earlierReceipt, 7).map { it.applied })
        val beforeCredit = estimateBalances(accounts, laterReceipt, 6)
        assertEquals(listOf(1, 0), beforeCredit.map { it.applied })
        assertEquals(1, beforeCredit.last().pending)
        assertEquals(listOf(0, 1), estimateBalances(accounts, earlierReceipt, 6).map { it.applied })
    }

    @Test fun partialImportWaitsForReceiptButManualTransferNeedsNone() {
        val partial = movementHistory(listOf(reload))
        val pending = estimateBalances(accounts, partial, 10)
        assertEquals(listOf(0, 0), pending.map { it.applied })
        assertEquals(listOf(1, 1), pending.map { it.pending })
        for (rows in listOf(partial + receipt, listOf(receipt, reload))) {
            assertEquals(listOf(1, 1), estimateBalances(accounts, movementHistory(rows), 10).map { it.applied })
        }
        val manual = reload.copy(movement = reload.movement!!.copy(receiptId = null))
        assertEquals(listOf(1, 1), estimateBalances(accounts, listOf(manual), 10).map { it.applied })
    }

    @Test fun sharedReceiptStaysVisibleAndNeitherClaimAppliesUntilUndo() {
        val other = reload.copy(id = "other")
        val rows = listOf(reload, receipt, other)
        assertEquals(rows, movementHistory(rows))
        assertEquals(listOf(0, 0), estimateBalances(accounts, rows, 10).map { it.applied })
        val afterUndo = movementHistory(listOf(reload, receipt, debit.copy(id = other.id)))
        assertEquals(listOf(1, 1), estimateBalances(accounts, afterUndo, 10).map { it.applied })
    }

    @Test fun mismatchedReceiptsStayVisibleAndNeverFundTheTransfer() {
        for (wrong in listOf(receipt.copy(amount = 99.99), receipt.copy(timestamp = 1_800_006),
            receipt.copy(movement = Movement("USD", "tng", incoming = true)),
            receipt.copy(movement = Movement("MYR", "mae", incoming = true)),
            receipt.copy(movement = Movement("MYR", "tng")))) {
            val rows = listOf(reload, wrong)
            assertEquals(rows, movementHistory(rows))
            assertEquals(listOf(0, 0), estimateBalances(accounts, rows, 2_000_000).map { it.applied })
        }
    }

    @Test fun ambiguousLinksAndUndoNeverInferFunding() {
        val rows = listOf(debit, receipt, debit.copy(id = "another"), debit.copy(id = "old", movement = null),
            debit.copy(id = "unknown", movement = Movement("MYR")))
        val balances = estimateBalances(accounts, rows, 10)
        assertEquals(listOf(2, 1), balances.map { it.pending })
        assertEquals(listOf(0, 0), balances.map { it.applied })
        assertEquals(listOf(BigDecimal("1000.00"), BigDecimal("20.00")), balances.map { it.amount })
    }

    @Test fun correctionsAndUndoReplayOnlyAfterEachSidesCutoff() {
        val first = BalanceConfirmation(3, 95000, "1000.00")
        val second = BalanceConfirmation(5, 86000, "850.00")
        val corrected = mae.copy(confirmations = listOf(first, second))
        val rows = listOf(reload, receipt, debit.copy(id = "opening", timestamp = 1),
            debit.copy(id = "before", timestamp = 2), payment)
        val (bank, wallet) = estimateBalances(listOf(corrected, tng), rows, 10)
        assertEquals(5L, bank.asOf)
        assertEquals(BigDecimal("860.00"), bank.baseline)
        assertEquals(bank.baseline, bank.amount)
        assertEquals(0, bank.applied)
        assertEquals(0, bank.pending)
        assertEquals(BigDecimal("107.65"), wallet.amount)
        val undone = corrected.copy(confirmations = listOf(first, second.copy(undone = true)))
        val previous = estimateBalances(listOf(undone, tng.copy(confirmedAt = 5)), rows, 10)
        assertEquals(BigDecimal("850.00"), previous.first().amount)
        assertEquals(BigDecimal("7.65"), previous.last().amount)
        assertEquals(1, estimateBalances(accounts, rows, 10).first().pending)
    }

    @Test fun incomingAndRepaymentsReduceDebtAndPurchasesIncreaseIt() {
        val card = tng.copy(kind = AccountKind.CREDIT, openingMinor = 20000, included = false)
        val refund = receipt.copy(id = "refund", amount = 0.10,
            movement = Movement("MYR", "tng", incoming = true, destination = "tng"))
        val balances = estimateBalances(listOf(mae, card), listOf(reload, receipt, payment, refund), 10)
        assertEquals(BigDecimal("0.10"), balances.last().incoming)
        assertEquals(BigDecimal("112.25"), balances.last().amount)
        assertEquals(mapOf("MYR" to BigDecimal("900.00")), availableTotals(balances))
        assertEquals(emptyMap<String, BigDecimal>(), availableTotals(listOf(balances.last().copy(account = card.copy(included = true)))))
    }

    @Test fun totalsPreserveIsoScaleAndDoNotOverflowMinorUnits() {
        val yen = mae.copy(currency = "JPY", openingMinor = Long.MAX_VALUE)
        val dinar = tng.copy(currency = "KWD", openingMinor = 1)
        val hidden = mae.copy(id = "hidden", included = false)
        val credit = receipt.copy(amount = 1.0, movement = Movement("JPY", "mae", true, destination = "mae"))
        val balances = estimateBalances(listOf(dinar, hidden, yen), listOf(credit), 10)
        assertEquals(mapOf("KWD" to BigDecimal("0.001"), "JPY" to BigDecimal("9223372036854775808")),
            availableTotals(balances))
        assertEquals(BigDecimal("0.000"), balances.first().payments)
    }

    @Test fun invalidAndFutureRowsArePendingButExcludedAndRepeatedRowsAreIgnored() {
        val rows = listOf(payment, payment, payment.copy(id = "future", timestamp = 11),
            payment.copy(id = "fraction", amount = 0.001), payment.copy(id = "bad", amount = Double.NaN),
            payment.copy(id = "wrong", movement = Movement("USD", source = "tng")),
            payment.copy(id = "self", movement = Movement("MYR", source = "tng", destination = "tng")),
            payment.copy(id = "excluded", entryDecision = EntryDecision.EXCLUDE),
            payment.copy(id = "duplicate", review = DuplicateReview(payment.id, true, false)))
        val (bank, wallet) = estimateBalances(accounts, rows, 10)
        assertEquals(0, bank.pending)
        assertEquals(5, wallet.pending)
        assertEquals(1, wallet.applied)
        assertEquals(BigDecimal("7.65"), wallet.amount)
    }

    @Test fun missingOrCrossCurrencyCounterpartInvalidatesEntireTransfer() {
        val balances = estimateBalances(listOf(mae, tng.copy(currency = "USD")), listOf(reload, receipt), 10)
        assertEquals(listOf(1, 1), balances.map { it.pending })
        assertEquals(listOf(0, 0), balances.map { it.applied })
        val bank = estimateBalances(listOf(mae), listOf(reload, receipt), 10).single()
        assertEquals(1, bank.pending)
        assertEquals(bank.baseline, bank.amount)
    }
}
