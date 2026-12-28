package my.hana.meena.ui.hubs

import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import my.hana.meena.data.system.SpendingTransaction

internal data class SpendingPoint(val key: String, val label: String, val total: Double, val count: Int)

internal data class SpendingSeries(
    val days: List<SpendingPoint>,
    val months: List<SpendingPoint>,
    val categories: Map<String, Double>
)

internal fun List<SpendingTransaction>.forCurrency(currency: String): List<SpendingTransaction> = filter {
    val code = it.movement?.currency
    code.isNullOrBlank() || code.equals(currency, ignoreCase = true)
}

private class SpendingBucket(val key: String, val label: String) {
    private var total = BigDecimal.ZERO
    private var count = 0

    fun add(amount: BigDecimal) {
        total += amount
        count++
    }

    fun point() = SpendingPoint(key, label, total.toDouble(), count)
}

internal fun spendingSeries(rows: List<SpendingTransaction>, now: Calendar): SpendingSeries {
    fun format(pattern: String) = SimpleDateFormat(pattern, Locale.US).apply { timeZone = now.timeZone }
    val dayKey = format("yyyy-MM-dd")
    val weekday = format("EEE")
    val monthKey = format("yyyy-MM")
    val monthName = format("MMM")

    // Use local midnights, not fixed 24-hour intervals, including tomorrow's exclusive bound.
    val cursor = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, -6)
    }
    val starts = LongArray(8) {
        val midnight = (cursor.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, 0) }
        cursor.add(Calendar.DAY_OF_MONTH, 1)
        midnight.timeInMillis
    }
    val days = List(7) { i ->
        SpendingBucket(dayKey.format(starts[i]), weekday.format(starts[i]).lowercase())
    }
    val month = (now.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        add(Calendar.MONTH, -5)
    }
    val months = List(6) {
        val date = month.time
        month.add(Calendar.MONTH, 1)
        SpendingBucket(monthKey.format(date), monthName.format(date).lowercase())
    }
    val byMonth = months.associateBy { it.key }
    val categories = mutableMapOf<String, BigDecimal>()
    for (row in rows) {
        val bucket = byMonth[row.monthKey]
        val inWeek = row.timestamp >= starts.first() && row.timestamp < starts.last()
        if (!inWeek && bucket == null) continue
        val amount = BigDecimal.valueOf(row.amount)
        if (inWeek) {
            val index = starts.indexOfLast { it <= row.timestamp }
            days[index].add(amount)
        }
        bucket?.add(amount)
        if (bucket === months.last()) {
            categories[row.category] = categories.getOrDefault(row.category, BigDecimal.ZERO) + amount
        }
    }
    return SpendingSeries(
        days.map { it.point() },
        months.map { it.point() },
        categories.entries.sortedByDescending { it.value }.associate { it.key to it.value.toDouble() }
    )
}
