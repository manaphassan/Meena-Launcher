package my.hana.meena.ui.hubs

import java.util.Calendar
import java.util.GregorianCalendar
import my.hana.meena.data.system.SpendingPeriod

internal fun parseBudgetLimit(input: String): Double? {
    val text = input.trim()
    if (text.any { it !in '0'..'9' && it != '.' }) return null
    return text.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
}

internal data class SpendingMetrics(
    val elapsed: Int,
    val length: Int,
    val average: Double,
    val forecast: Double?
)

internal fun spendingMetrics(
    period: SpendingPeriod,
    key: String,
    total: Double,
    isCurrent: Boolean,
    now: Calendar = Calendar.getInstance()
): SpendingMetrics {
    val length = when (period) {
        SpendingPeriod.DAY -> 24
        SpendingPeriod.WEEK -> 7
        SpendingPeriod.MONTH -> {
            val (year, month) = key.split('-')
            GregorianCalendar(year.toInt(), month.toInt() - 1, 1).getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        SpendingPeriod.YEAR -> 12
    }
    val elapsed = if (!isCurrent) length else when (period) {
        SpendingPeriod.DAY -> now.get(Calendar.HOUR_OF_DAY).coerceAtLeast(1)
        SpendingPeriod.WEEK -> (now.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1
        SpendingPeriod.MONTH -> now.get(Calendar.DAY_OF_MONTH)
        SpendingPeriod.YEAR -> now.get(Calendar.MONTH) + 1
    }
    val average = total / elapsed
    val forecast = if (isCurrent && period != SpendingPeriod.DAY) average * length else null
    return SpendingMetrics(elapsed, length, average, forecast)
}
