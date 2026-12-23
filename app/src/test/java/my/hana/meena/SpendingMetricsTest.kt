package my.hana.meena

import java.util.Calendar
import java.util.GregorianCalendar
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.ui.hubs.parseBudgetLimit
import my.hana.meena.ui.hubs.spendingMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpendingMetricsTest {
    private val now = GregorianCalendar(2025, Calendar.MARCH, 5, 10, 0)

    @Test fun onlyPositiveFiniteDecimalLimitsCanBeSaved() {
        for (input in listOf("", " ", ".", "1..5", "-2", "0.0", "12x", "NaN", "Infinity", "9".repeat(400))) {
            assertNull(input, parseBudgetLimit(input))
        }
        assertEquals(12.75, parseBudgetLimit(" 12.75 ")!!, 0.0)
    }

    @Test fun completedPeriodsUseAllUnitsAndHaveNoForecast() {
        fun checkPeriod(period: SpendingPeriod, key: String, units: Int) {
            val metrics = spendingMetrics(period, key, units * 2.0, false, now)
            assertEquals(units, metrics.elapsed)
            assertEquals(units, metrics.length)
            assertEquals(2.0, metrics.average, 0.0)
            assertNull(metrics.forecast)
        }
        checkPeriod(SpendingPeriod.DAY, "2025-03-04", 24)
        checkPeriod(SpendingPeriod.WEEK, "2025-W09", 7)
        checkPeriod(SpendingPeriod.MONTH, "2024-02", 29)
        checkPeriod(SpendingPeriod.MONTH, "2025-02", 28)
        checkPeriod(SpendingPeriod.YEAR, "2024", 12)
    }

    @Test fun currentPeriodsUseElapsedUnitsAndOnlyProjectWeekMonthAndYear() {
        val day = spendingMetrics(SpendingPeriod.DAY, "2025-03-05", 20.0, true, now)
        assertEquals(2.0, day.average, 0.0)
        assertNull(day.forecast)
        val week = spendingMetrics(SpendingPeriod.WEEK, "2025-W10", 6.0, true, now)
        assertEquals(14.0, week.forecast!!, 0.0)
        val month = spendingMetrics(SpendingPeriod.MONTH, "2025-03", 10.0, true, now)
        assertEquals(62.0, month.forecast!!, 0.0)
        val year = spendingMetrics(SpendingPeriod.YEAR, "2025", 6.0, true, now)
        assertEquals(24.0, year.forecast!!, 0.0)
    }
}
