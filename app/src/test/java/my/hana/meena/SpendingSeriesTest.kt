package my.hana.meena

import java.time.Instant
import java.util.GregorianCalendar
import java.util.TimeZone
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.model.validMoneyPins
import my.hana.meena.ui.hubs.moneyTileSnapshot
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.system.Movement
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.ui.hubs.SpendingPoint
import my.hana.meena.ui.hubs.forCurrency
import my.hana.meena.ui.hubs.spendingSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendingSeriesTest {
    private fun clock(instant: String, zone: String = "Asia/Kuala_Lumpur") =
        GregorianCalendar(TimeZone.getTimeZone(zone)).apply {
            timeInMillis = Instant.parse(instant).toEpochMilli()
        }

    private fun row(instant: String, amount: Double, month: String, category: String = "other") =
        SpendingTransaction(
            id = instant, bank = "", bankCode = "", merchant = "", channel = "",
            amount = amount, timestamp = Instant.parse(instant).toEpochMilli(),
            formattedTime = "", category = category, monthKey = month
        )

    @Test fun tilesStartOffAndIgnoreInvalidPins() {
        assertTrue(MeenaUserSettings().moneyTiles.isEmpty())
        val account = "account:3cf735f0-c371-4c4a-bd43-2a8b604ca732"
        val valid = mapOf("available" to "small", "spending" to "medium", "budget" to "wide",
            "review" to "small", account to "wide", "account:A_1" to "medium")
        assertEquals(valid, validMoneyPins(valid + mapOf("account:abc!" to "small", "account:" to "medium",
            "unknown" to "wide", "account:bad name" to "medium", "$account:extra" to "wide")))
        assertTrue(validMoneyPins(mapOf("review" to "off", "available" to "large", account to "Wide")).isEmpty())
    }

    @Test fun tileSnapshotSeparatesCurrenciesAndDoesNotCountTransfers() {
        val now = clock("2026-01-02T04:00:00Z")
        val bank = MoneyAccount("a", "bank", AccountKind.BANK, "MYR", 10000, 1, true)
        val wallet = bank.copy(id = "b", name = "wallet", kind = AccountKind.WALLET, openingMinor = 0)
        val usd = bank.copy(id = "usd", name = "travel", currency = "USD")
        val shop = row("2026-01-02T03:00:00Z", 12.50, "2026-01").copy(movement = Movement("MYR", source = "a"))
        val foreign = shop.copy(id = "usd-payment", amount = 10.0, movement = Movement("USD", source = "usd"))
        val transfer = shop.copy(id = "reload", amount = 20.0, movement = Movement("MYR", source = "a", destination = "b"))
        val snapshot = moneyTileSnapshot(listOf(bank, wallet, usd), listOf(shop, foreign), listOf(shop, foreign, transfer), 50.0, "MYR", now)
        assertEquals("87.50", snapshot.totals["MYR"].toString())
        assertEquals("90.00", snapshot.totals["USD"].toString())
        assertEquals(12.5, snapshot.series.days.last().total, 0.0)
        assertEquals(37.5, snapshot.budget!!.remaining, 0.0)
        assertEquals(0, snapshot.reviewCount)
    }

    @Test fun decimalPaymentsReachTheExactDayMonthAndCategoryLimit() {
        val rows = listOf(
            row("2026-01-02T01:00:00Z", 0.10, "2026-01", "food"),
            row("2026-01-02T02:00:00Z", 0.20, "2026-01", "food")
        )
        val series = spendingSeries(rows, clock("2026-01-02T04:00:00Z"))
        assertEquals(0.30, series.days.last().total, 0.0)
        assertEquals(0.30, series.months.last().total, 0.0)
        assertEquals(0.30, series.categories.getValue("food"), 0.0)
    }

    @Test fun filteredSeriesMatchesTileWithLegacyAndMixedCurrencies() {
        val now = clock("2026-01-02T04:00:00Z")
        val legacy = row("2026-01-02T01:00:00Z", 2.0, "2026-01")
        val local = legacy.copy(id = "local", amount = 5.0, movement = Movement("MYR"))
        val foreign = legacy.copy(id = "foreign", amount = 10.0, movement = Movement("USD"))
        val rows = listOf(legacy, foreign, local)
        val filtered = rows.forCurrency("myr")
        assertEquals(listOf(legacy, local), filtered)
        val series = spendingSeries(filtered, now)
        val tile = moneyTileSnapshot(emptyList(), rows, rows, 20.0, "MYR", now)
        assertEquals(7.0, series.days.last().total, 0.0)
        assertEquals(2, series.days.last().count)
        assertEquals(series, tile.series)
        assertEquals(series.months.last().total, tile.budget!!.spent, 0.0)
    }

    @Test fun emptyWindowsCrossTheYearInLocalTimeWithoutChangingNow() {
        val now = clock("2024-12-31T16:05:00Z")
        val original = now.clone()
        val series = spendingSeries(emptyList(), now)
        assertEquals(original, now)
        assertEquals(
            listOf("2024-12-26", "2024-12-27", "2024-12-28", "2024-12-29", "2024-12-30", "2024-12-31", "2025-01-01"),
            series.days.map { it.key }
        )
        assertEquals(listOf("thu", "fri", "sat", "sun", "mon", "tue", "wed"), series.days.map { it.label })
        assertEquals(listOf("2024-08", "2024-09", "2024-10", "2024-11", "2024-12", "2025-01"), series.months.map { it.key })
        assertEquals(listOf("aug", "sep", "oct", "nov", "dec", "jan"), series.months.map { it.label })
        assertTrue((series.days + series.months).all { it.total == 0.0 && it.count == 0 })
        assertTrue(series.categories.isEmpty())
    }

    @Test fun daysUseLocalTimeButMonthsAndRankedCategoriesUseStoredKeys() {
        val rows = listOf(
            row("2024-12-31T16:00:00Z", 4.0, "2025-01", "travel"),
            row("2024-12-31T15:59:59Z", 3.0, "2025-01", "food"),
            row("2024-12-31T16:01:00Z", 8.0, "2024-12", "travel"),
            row("2024-12-25T15:59:59.999Z", 100.0, "2024-07"),
            row("2024-12-25T16:00:00Z", 0.0, "2024-08"),
            row("2025-01-01T16:00:00Z", 50.0, "2025-02"),
            row("2024-12-31T16:02:00Z", 2.5, "2025-01", "food")
        )
        val series = spendingSeries(rows, clock("2025-01-01T04:00:00Z"))
        assertEquals(SpendingPoint("2024-12-26", "thu", 0.0, 1), series.days.first())
        assertEquals(SpendingPoint("2024-12-31", "tue", 3.0, 1), series.days[5])
        assertEquals(SpendingPoint("2025-01-01", "wed", 14.5, 3), series.days.last())
        assertEquals(SpendingPoint("2024-08", "aug", 0.0, 1), series.months.first())
        assertEquals(SpendingPoint("2024-12", "dec", 8.0, 1), series.months[4])
        assertEquals(SpendingPoint("2025-01", "jan", 9.5, 3), series.months.last())
        assertEquals(listOf("food" to 5.5, "travel" to 4.0), series.categories.toList())
    }

    @Test fun springForwardDayEndsAfter23Hours() {
        val rows = listOf(
            row("2025-03-09T05:00:00Z", 1.0, "2025-03"),
            row("2025-03-10T03:59:59Z", 2.0, "2025-03"),
            row("2025-03-10T04:00:00Z", 4.0, "2025-03")
        )
        val days = spendingSeries(rows, clock("2025-03-10T04:15:00Z", "America/New_York")).days
        assertEquals(SpendingPoint("2025-03-09", "sun", 3.0, 2), days[5])
        assertEquals(SpendingPoint("2025-03-10", "mon", 4.0, 1), days.last())
    }

    @Test fun fallBackIncludesBothRepeatedHoursAndTheLastHour() {
        val rows = listOf(
            row("2025-11-02T05:30:00Z", 1.0, "2025-11"),
            row("2025-11-02T06:30:00Z", 2.0, "2025-11"),
            row("2025-11-03T04:59:59Z", 4.0, "2025-11"),
            row("2025-11-03T05:00:00Z", 8.0, "2025-11")
        )
        val days = spendingSeries(rows, clock("2025-11-08T12:00:00Z", "America/New_York")).days
        assertEquals(SpendingPoint("2025-11-02", "sun", 7.0, 3), days.first())
        assertEquals(SpendingPoint("2025-11-03", "mon", 8.0, 1), days[1])
    }
}
