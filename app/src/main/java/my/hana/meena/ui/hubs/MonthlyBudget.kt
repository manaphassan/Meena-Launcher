package my.hana.meena.ui.hubs

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.util.Calendar
import java.util.Locale
import my.hana.meena.data.finance.currencyDecimals
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.SpendingTransaction

internal fun parseMonthlyLimit(input: String, currency: String): Double? {
    val text = input.trim()
    val amount = parseBudgetLimit(text) ?: return null
    val exact = text.toBigDecimalOrNull() ?: return null
    if (exact.scale() > currencyDecimals(currency) || BigDecimal.valueOf(amount).compareTo(exact) != 0) return null
    return amount
}

internal data class MonthlyBudget(
    val spent: Double,
    val remaining: Double,
    val allowance: Double,
    val forecast: Double,
    val daysLeft: Int,
    val fraction: Float,
    val omitted: Int,
    val legacy: Int
)

internal fun monthlyBudget(
    rows: List<SpendingTransaction>,
    limit: Double,
    currency: String,
    now: Calendar
): MonthlyBudget {
    val monthKey = String.format(Locale.US, "%04d-%02d", now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1)
    val elapsed = now.get(Calendar.DAY_OF_MONTH)
    val length = now.getActualMaximum(Calendar.DAY_OF_MONTH)
    val daysLeft = length - elapsed + 1
    val digits = currencyDecimals(currency)
    var spent = BigDecimal.ZERO
    var omitted = 0
    var legacy = 0
    for (row in rows) {
        if (row.monthKey != monthKey || row.review?.excluded == true || row.entryDecision == EntryDecision.EXCLUDE) continue
        val movement = row.movement
        if (movement?.incoming == true || movement?.transfer == true) continue
        val code = movement?.currency
        if (code.isNullOrBlank()) {
            legacy++
        } else if (!code.equals(currency, ignoreCase = true)) {
            omitted++
            continue
        }
        spent += BigDecimal.valueOf(row.amount)
    }

    val budget = BigDecimal.valueOf(limit)
    val remaining = budget - spent
    val allowance = remaining.max(BigDecimal.ZERO).divide(daysLeft.toBigDecimal(), digits, RoundingMode.FLOOR)
    val forecast = (spent * length.toBigDecimal()).divide(elapsed.toBigDecimal(), digits, RoundingMode.HALF_UP)
    val fraction = if (budget.signum() > 0) {
        spent.divide(budget, MathContext.DECIMAL64).toFloat().coerceIn(0f, 1f)
    } else 0f
    return MonthlyBudget(spent.toDouble(), remaining.toDouble(), allowance.toDouble(), forecast.toDouble(),
        daysLeft, fraction, omitted, legacy)
}
