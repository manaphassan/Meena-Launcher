package my.hana.meena

import my.hana.meena.data.system.*
import my.hana.meena.ui.hubs.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class TransactionSearchTest {
    private val names = mapOf("a" to "Everyday", "b" to "Reserve")
    private val row = SpendingTransaction("one", "City Bank", "cb", "Market", "bank", 1234.5,
        100, "", category = "groceries", movement = Movement("MYR", source = "a", destination = "b"))
    private fun matches(filter: TransactionFilter, vararg rows: SpendingTransaction) =
        filter.select(rows.toList(), names, setOf("flag")).map { it.id }

    @Test fun searchesDisplayedFieldsAndBothAmountFormats() {
        for (term in listOf(" MARKET ", "city", "1,234.50", "1234.50", "grocer", "everyday", "reserve")) {
            assertEquals(term, listOf("one"), matches(TransactionFilter(query = term), row))
        }
        assertTrue(matches(TransactionFilter(query = "missing"), row).isEmpty())
    }

    @Test fun intersectsFiltersAndNeverTreatsALinkSuggestionAsConfirmed() {
        val filter = TransactionFilter(query = "mark", account = "b", bank = "city bank",
            category = "groceries", type = SearchType.TRANSFER, status = SearchStatus.REVIEWED)
        assertEquals(listOf("one"), matches(filter, row, row.copy(id = "two", bank = "other"),
            row.copy(id = "three", category = "other"), row.copy(id = "four", merchant = "store")))
        assertEquals(listOf("one"), matches(filter.copy(account = "a"), row))
        val suggested = row.copy(movement = Movement("MYR", "a"))
        assertTrue(matches(TransactionFilter(account = "a"), suggested).isEmpty())
        assertTrue(matches(TransactionFilter(query = "everyday"), suggested).isEmpty())
    }

    @Test fun separatesLegacyPaymentsReceiptsAndTransfers() {
        val rows = arrayOf(row, row.copy(id = "in", movement = Movement("MYR", incoming = true)),
            row.copy(id = "out", movement = null))
        assertEquals(listOf("in"), matches(TransactionFilter(type = SearchType.INCOMING), *rows))
        assertEquals(listOf("out"), matches(TransactionFilter(type = SearchType.OUTGOING), *rows))
    }

    @Test fun separatesExcludedPendingReviewedAndOrdinaryRecords() {
        val plain = row.copy(movement = null)
        val rows = arrayOf(plain, plain.copy(id = "flag"), plain.copy(id = "check", merchant = plain.bank),
            plain.copy(id = "skip", entryDecision = EntryDecision.EXCLUDE), plain.copy(id = "keep", entryDecision = EntryDecision.KEEP),
            plain.copy(id = "pair", review = DuplicateReview("other", false, true)))
        fun ids(status: SearchStatus) = matches(TransactionFilter(status = status), *rows)
        assertEquals(listOf("skip"), ids(SearchStatus.EXCLUDED))
        assertEquals(listOf("flag", "check"), ids(SearchStatus.PENDING))
        assertEquals(listOf("keep", "pair"), ids(SearchStatus.REVIEWED))
        assertEquals(listOf("one"), ids(SearchStatus.RECORDED))
        assertEquals(rows.size, matches(TransactionFilter(), *rows).size)
    }

    @Test fun includesEntireLocalEndDayAndRejectsInvalidOrReversedDates() {
        val day = Calendar.getInstance().apply { clear(); set(2024, Calendar.MARCH, 10) }
        val start = day.timeInMillis
        day.add(Calendar.DAY_OF_MONTH, 1)
        val next = day.timeInMillis
        val filter = TransactionFilter(start = "2024-03-10", end = "2024-03-10")
        assertEquals(listOf("first", "last"), matches(filter, row.copy(timestamp = start - 1),
            row.copy(id = "first", timestamp = start), row.copy(id = "last", timestamp = next - 1),
            row.copy(id = "after", timestamp = next)))
        assertFalse(filter.copy(start = "2024-02-30").validDates())
        assertFalse(filter.copy(end = "2024-03-09").validDates())
        assertTrue(filter.copy(start = "").validDates())
    }
}
