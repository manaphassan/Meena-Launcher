package my.hana.meena.data.system

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.moneyCurrencies
import my.hana.meena.data.finance.parseOpeningMinor

/** The reporting app is only a hint. Only a user action sets source or destination. */
@Serializable
data class Movement(
    val currency: String,
    val linkedId: String? = null,
    val incoming: Boolean = false,
    val source: String? = null,
    val destination: String? = null,
    val receiptId: String? = null,
    val legacy: Boolean = false,
    // Derived only on the displayed copy. Imports must prove the link from both ledger rows.
    @Transient internal val receiptAt: Long? = null
) {
    val confirmed get() = source != null || destination != null
    val transfer get() = source != null && destination != null

    internal fun valid(row: SpendingTransaction): Boolean {
        if (moneyCurrencies.none { it.first == currency } || row.amount <= 0 || !row.amount.isFinite()) return false
        if (listOfNotNull(source, destination, linkedId, receiptId).any { it.isBlank() }) return false
        if (receiptId != null && (!transfer || receiptId == row.id || source != linkedId)) return false
        if (incoming && (source != null || linkedId == null)) return false
        if (!incoming && destination != null && (source == null || source == destination)) return false
        if ((incoming || confirmed) && (row.review != null || row.entryDecision == EntryDecision.EXCLUDE)) return false
        if (legacy && (!confirmed || linkedId != null || incoming)) return false
        return true
    }
}

private const val MATCH_WINDOW = 30 * 60_000L

/** Suggest only unique one-to-one matches, never equate a common amount with a transfer. */
internal fun transferMatches(rows: List<SpendingTransaction>): Map<String, SpendingTransaction> {
    val claimed = rows.mapNotNullTo(mutableSetOf()) { it.movement?.receiptId }
    val eligible = rows.filter { row ->
        val m = row.movement
        m != null && !m.confirmed && m.linkedId != null && row.review == null && row.entryDecision == null &&
            row.timestamp >= 0 && row.id !in claimed
    }
    val matches = mutableMapOf<String, SpendingTransaction>()
    for (group in eligible.groupBy { it.movement!!.currency to it.amount }.values) {
        val (incoming, outgoing) = group.sortedBy { it.timestamp }.partition { it.movement!!.incoming }
        if (incoming.isEmpty() || outgoing.isEmpty()) continue
        fun uniqueNear(candidates: List<SpendingTransaction>, time: Long): SpendingTransaction? {
            val start = candidates.binarySearch { if (it.timestamp < time - MATCH_WINDOW) -1 else 1 }.inv()
            val candidate = candidates.getOrNull(start) ?: return null
            if (candidate.timestamp - time > MATCH_WINDOW) return null
            if (candidates.getOrNull(start + 1)?.let { it.timestamp - time <= MATCH_WINDOW } == true) return null
            return candidate
        }
        for (debit in outgoing) {
            val receipt = uniqueNear(incoming, debit.timestamp) ?: continue
            if (debit.movement!!.linkedId == receipt.movement!!.linkedId) continue
            if (uniqueNear(outgoing, receipt.timestamp)?.id == debit.id) matches[debit.id] = receipt
        }
    }
    return matches
}

internal fun SpendingStorage.route(
    store: PlainStore, selected: SpendingTransaction, accounts: List<MoneyAccount>,
    source: String?, destination: String?, receiptId: String?
): Boolean = edit(store) { rows ->
    if (selected !in movements.value || selected.review != null || selected.movement?.confirmed == true) return@edit null
    val from = accounts.singleOrNull { it.id == source }
    val to = accounts.singleOrNull { it.id == destination }
    if (source != null && from == null || destination != null && to == null) return@edit null
    val currency = from?.currency ?: to?.currency ?: return@edit null
    if (to != null && to.currency != currency || selected.amount <= 0.0) return@edit null
    val original = selected.movement ?: Movement(currency, legacy = true)
    if (original.currency != currency || original.incoming != (source == null)) return@edit null
    val decimal = selected.amount.toBigDecimal().stripTrailingZeros().toPlainString()
    if (parseOpeningMinor(decimal, currency) == null) return@edit null
    if (receiptId != null) {
        val receipt = transferMatches(movements.value)[selected.id] ?: return@edit null
        if (receipt.id != receiptId || original.linkedId != source || receipt.movement?.linkedId != destination) return@edit null
    }
    val next = original.copy(source = source, destination = destination, receiptId = receiptId)
    if (!next.valid(selected)) return@edit null
    rows.map { if (it.id == selected.id) selected.copy(movement = next) else it }
}

internal fun SpendingStorage.undoRoute(store: PlainStore, selected: SpendingTransaction): Boolean = edit(store) { rows ->
    val route = selected.movement?.copy(receiptAt = null) ?: return@edit null
    if (!route.confirmed || selected.copy(movement = route) !in rows) return@edit null
    val prior = if (route.legacy) null else route.copy(source = null, destination = null, receiptId = null)
    rows.map { if (it.id == selected.id) selected.copy(movement = prior) else it }
}

/** An incoming receipt may be in another JSON part. Never hide an unrelated receipt. */
internal fun movementHistory(rows: List<SpendingTransaction>): List<SpendingTransaction> {
    val claims = rows.mapNotNull { it.movement?.receiptId }.groupingBy { it }.eachCount()
    if (claims.isEmpty()) return rows
    val receipts = rows.filter { it.id in claims }.groupBy { it.id }
    val linked = mutableMapOf<String, Long>()
    for (row in rows) {
        val route = row.movement ?: continue
        val id = route.receiptId ?: continue
        if (claims[id] != 1 || !route.valid(row) || row.timestamp < 0) continue
        val receipt = receipts[id]?.singleOrNull() ?: continue
        val other = receipt.movement ?: continue
        if (other.incoming && !other.confirmed && other.valid(receipt) && other.linkedId == route.destination &&
            receipt.timestamp >= 0 && kotlin.math.abs(row.timestamp - receipt.timestamp) <= MATCH_WINDOW &&
            route.currency == other.currency && row.amount == receipt.amount) linked[id] = receipt.timestamp
    }
    return rows.mapNotNull { row ->
        if (row.id in linked) return@mapNotNull null
        val route = row.movement ?: return@mapNotNull row
        val id = route.receiptId ?: return@mapNotNull row
        val at = if (id !in receipts && claims[id] == 1) route.receiptAt else linked[id]
        if (at == route.receiptAt) row else row.copy(movement = route.copy(receiptAt = at))
    }
}
