package my.hana.meena

import java.util.Calendar
import java.util.GregorianCalendar
import my.hana.meena.data.system.DuplicateReview
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.Movement
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.ui.hubs.MonthlyBudget
import my.hana.meena.ui.hubs.parseMonthlyLimit
import org.junit.Assert.assertNull
import my.hana.meena.ui.hubs.monthlyBudget
import org.junit.Assert.assertEquals
import org.junit.Test

class MonthlyBudgetTest {
    private fun feb(day: Int) = GregorianCalendar(2024, Calendar.FEBRUARY, day)
    private val payment = SpendingTransaction("p", "bank", "b", "shop", "", 10.0, 0L, "",
        monthKey = "2024-02", movement = Movement("MYR"))

    @Test fun storedMonthAndExclusionsApplyBeforeCurrencyCounts() {
        val foreign = payment.copy(movement = Movement("USD"))
        val rows = listOf(
            payment.copy(entryDecision = EntryDecision.KEEP),
            payment.copy(movement = Movement("MYR", source = "cash", legacy = true)),
            payment.copy(movement = null),
            foreign,
            foreign.copy(monthKey = "2023-02"),
            payment.copy(monthKey = "2024-01", movement = null),
            payment.copy(monthKey = "2024-03"),
            payment.copy(movement = Movement("MYR", "bank", incoming = true)),
            payment.copy(movement = Movement("USD", source = "bank", destination = "cash")),
            foreign.copy(review = DuplicateReview("other", excluded = true, keepBoth = false)),
            payment.copy(movement = null, entryDecision = EntryDecision.EXCLUDE)
        )
        assertEquals(MonthlyBudget(30.0, 70.0, 3.5, 87.0, 20, 0.3f, 1, 1),
            monthlyBudget(rows, 100.0, "MYR", feb(10)))
    }

    @Test fun firstDayIncludesAllOfLeapFebruaryAndFloorsAllowance() {
        assertEquals(MonthlyBudget(10.0, 20.0, 0.68, 290.0, 29, 1f / 3, 0, 0),
            monthlyBudget(listOf(payment), 30.0, "MYR", feb(1)))
    }

    @Test fun lastDayLeavesOneDayAndPreservesTheLastCent() {
        val rows = listOf(payment.copy(amount = 0.1), payment.copy(amount = 0.2))
        assertEquals(MonthlyBudget(0.3, 0.01, 0.01, 0.3, 1, 30f / 31, 0, 0),
            monthlyBudget(rows, 0.31, "MYR", feb(29)))
    }

    @Test fun overspendingKeepsDeficitButCapsProgressAndStopsAllowance() {
        assertEquals(MonthlyBudget(10.0, -0.01, 0.0, 10.74, 3, 1f, 0, 0),
            monthlyBudget(listOf(payment), 9.99, "MYR", feb(27)))
    }

    @Test fun forecastRoundsOnceAndAllowanceFloorsAtCurrencyPrecision() {
        val yen = payment.copy(amount = 1.0, movement = Movement("JPY"))
        val dinar = payment.copy(amount = 0.001, movement = Movement("KWD"))
        assertEquals(MonthlyBudget(1.0, 55.0, 1.0, 15.0, 28, 1f / 56, 0, 0),
            monthlyBudget(listOf(yen), 56.0, "JPY", feb(2)))
        assertEquals(MonthlyBudget(0.001, 0.055, 0.001, 0.015, 28, 1f / 56, 0, 0),
            monthlyBudget(listOf(dinar), 0.056, "KWD", feb(2)))
    }

    @Test fun limitsArePositiveAndExactInTheChosenCurrency() {
        assertEquals(100.01, parseMonthlyLimit(" 100.01 ", "MYR")!!, 0.0)
        assertEquals(100.0, parseMonthlyLimit("100", "JPY")!!, 0.0)
        for (bad in listOf("0", "-5", "100.123", "1e2", "1,000", "92233720368547758.07")) {
            assertNull(bad, parseMonthlyLimit(bad, "MYR"))
        }
        assertNull(parseMonthlyLimit("0.10", "JPY"))
    }

    @Test fun emptyMonthWithZeroLimitHasZeroProgress() {
        assertEquals(MonthlyBudget(0.0, 0.0, 0.0, 0.0, 31, 0f, 0, 0),
            monthlyBudget(emptyList(), 0.0, "MYR", GregorianCalendar(2025, Calendar.JANUARY, 1)))
    }
}
