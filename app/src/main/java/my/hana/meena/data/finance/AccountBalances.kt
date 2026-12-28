package my.hana.meena.data.finance

import java.math.BigDecimal
import java.util.Currency
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.data.system.movementHistory

internal data class AccountBalance(
    val account: MoneyAccount,
    val asOf: Long,
    val baseline: BigDecimal,
    val incoming: BigDecimal,
    val payments: BigDecimal,
    val transfersIn: BigDecimal,
    val transfersOut: BigDecimal,
    val amount: BigDecimal,
    val pending: Int,
    val applied: Int
)

private class RunningBalance(val account: MoneyAccount) {
    private val confirmation = account.confirmations.lastOrNull { !it.undone }
    private val asOf = confirmation?.at ?: account.confirmedAt
    private val scale = Currency.getInstance(account.currency).defaultFractionDigits
    private val baseline = BigDecimal.valueOf(confirmation?.amountMinor ?: account.openingMinor, scale)
    private var incoming = BigDecimal.ZERO.setScale(scale)
    private var payments = incoming
    private var transfersIn = incoming
    private var transfersOut = incoming
    private var pending = 0
    private var applied = 0

    // A reconciliation can already cover one side of a transfer but not the other.
    fun record(timestamp: Long, minor: Long?, inward: Boolean, transfer: Boolean) {
        if (timestamp <= asOf) return
        if (minor == null) {
            pending++
            return
        }
        val value = BigDecimal.valueOf(minor, scale)
        when {
            transfer && inward -> transfersIn += value
            transfer -> transfersOut += value
            inward -> incoming += value
            else -> payments += value
        }
        applied++
    }

    fun result(): AccountBalance {
        val net = incoming + transfersIn - payments - transfersOut
        val amount = if (account.kind == AccountKind.CREDIT) baseline - net else baseline + net
        return AccountBalance(account, asOf, baseline, incoming, payments, transfersIn, transfersOut,
            amount, pending, applied)
    }
}

internal fun estimateBalances(
    accounts: List<MoneyAccount>, movements: List<SpendingTransaction>, now: Long
): List<AccountBalance> {
    val balances = accounts.map(::RunningBalance)
    val byId = balances.associateBy { it.account.id }
    val seen = mutableSetOf<String>()
    for (row in movementHistory(movements)) {
        val route = row.movement ?: continue
        if (row.entryDecision == EntryDecision.EXCLUDE || row.review?.excluded == true || !seen.add(row.id)) continue
        if (!route.confirmed) {
            byId[route.linkedId]?.record(row.timestamp, null, inward = route.incoming, transfer = false)
            continue
        }

        val from = byId[route.source]
        val to = byId[route.destination]
        val destinationAt = if (route.receiptId == null) row.timestamp else route.receiptAt
        val valid = destinationAt != null && route.valid(row) &&
            (route.source == null || from?.account?.currency == route.currency) &&
            (route.destination == null || to?.account?.currency == route.currency)
        val minor = if (valid) {
            parseOpeningMinor(row.amount.toBigDecimal().stripTrailingZeros().toPlainString(), route.currency)
        } else null
        from?.record(row.timestamp, minor.takeIf { row.timestamp <= now }, inward = false, transfer = route.transfer)
        if (to !== from) {
            val at = destinationAt ?: row.timestamp
            to?.record(at, minor.takeIf { at <= now }, inward = true, transfer = route.transfer)
        }
    }
    return balances.map { it.result() }
}

internal fun availableTotals(balances: List<AccountBalance>): Map<String, BigDecimal> = buildMap {
    for (balance in balances) {
        val account = balance.account
        if (!account.included || account.kind == AccountKind.CREDIT) continue
        val code = account.currency
        put(code, (get(code) ?: BigDecimal.ZERO) + balance.amount)
    }
}
