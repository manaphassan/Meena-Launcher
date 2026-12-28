package my.hana.meena.data.finance

import android.content.Context
import java.math.BigDecimal
import java.util.Currency
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import my.hana.meena.data.system.BatchStore
import my.hana.meena.data.system.FieldCipher
import my.hana.meena.data.system.KeystoreSecretsManager
import my.hana.meena.data.system.SharedPrefsStore
import my.hana.meena.data.system.SpendingRepository
import my.hana.meena.data.system.commitFields

internal val moneyCurrencies = listOf(
    "MYR" to "rm", "USD" to "$", "EUR" to "\u20ac", "GBP" to "\u00a3",
    "SGD" to "s$", "AUD" to "a$", "CAD" to "c$", "JPY" to "\u00a5",
    "INR" to "\u20b9", "IDR" to "rp", "THB" to "\u0e3f", "PHP" to "\u20b1",
    "KRW" to "\u20a9", "CNY" to "\u00a5", "HKD" to "hk$", "TWD" to "nt$",
    "NZD" to "nz$", "CHF" to "chf", "SEK" to "kr", "NOK" to "kr",
    "DKK" to "kr", "AED" to "aed", "SAR" to "sar", "QAR" to "qar",
    "BRL" to "r$", "ZAR" to "r", "TRY" to "\u20ba", "PLN" to "z\u0142"
)

@Serializable
internal enum class AccountKind { BANK, WALLET, CASH, SAVINGS, INVESTMENT, CREDIT }

@Serializable
internal data class BalanceConfirmation(
    val at: Long,
    val amountMinor: Long,
    val priorEstimate: String,
    val undone: Boolean = false
)

@Serializable
internal data class MoneyAccount(
    val id: String,
    val name: String,
    val kind: AccountKind,
    val currency: String,
    val openingMinor: Long,
    val confirmedAt: Long,
    val included: Boolean,
    val linkedApp: String? = null,
    val confirmations: List<BalanceConfirmation> = emptyList()
)

private val decimal = Regex("""[+-]?[0-9]+(?:\.[0-9]+)?""")
private val accountId = Regex("[a-zA-Z0-9_-]+")

private fun minorDigits(code: String): Int? {
    if (code.length != 3 || code.any { it !in 'A'..'Z' } || code == "XXX") return null
    return try {
        Currency.getInstance(code).defaultFractionDigits.takeIf { it >= 0 }
    } catch (_: IllegalArgumentException) {
        null
    }
}

internal fun parseOpeningMinor(input: String, currency: String): Long? {
    val digits = minorDigits(currency) ?: return null
    if (!decimal.matches(input)) return null
    val fraction = input.substringAfter('.', "")
    if (fraction.length > digits) return null
    return (input.substringBefore('.') + fraction.padEnd(digits, '0')).toLongOrNull()
}

internal fun openingTotals(accounts: List<MoneyAccount>): Map<String, BigDecimal> = buildMap {
    for (account in accounts) {
        if (!account.included || account.kind == AccountKind.CREDIT) continue
        val code = account.currency
        val amount = BigDecimal.valueOf(account.openingMinor, requireNotNull(minorDigits(code)))
        put(code, (get(code) ?: BigDecimal.ZERO) + amount)
    }
}

private fun MoneyAccount.validHistory(): Boolean {
    val digits = minorDigits(currency) ?: return false
    var previous = confirmedAt
    for (entry in confirmations) {
        if (entry.at <= previous || kind == AccountKind.CREDIT && entry.amountMinor < 0) return false
        if (entry.priorEstimate.length > 48 || !decimal.matches(entry.priorEstimate) ||
            entry.priorEstimate.toBigDecimal().scale() != digits) return false
        previous = entry.at
    }
    return true
}

private fun validAccounts(accounts: List<MoneyAccount>): Boolean {
    val ids = mutableSetOf<String>()
    val linkedApps = mutableSetOf<String>()
    val names = sortedSetOf(String.CASE_INSENSITIVE_ORDER)
    return accounts.all { account ->
        val app = account.linkedApp
        (app == null || (account.kind != AccountKind.CASH && app in SpendingRepository.BANK_ALLOWLIST && linkedApps.add(app))) &&
            accountId.matches(account.id) && ids.add(account.id) &&
            account.name.length in 1..40 && account.name.isNotBlank() &&
            account.name.none { it.isISOControl() } && names.add(account.name.trim()) &&
            account.confirmedAt > 0 && account.validHistory() &&
            (account.kind != AccountKind.CREDIT || (!account.included && account.openingMinor >= 0))
    }
}

internal class MoneyAccountStore(private val store: BatchStore, private val cipher: FieldCipher) {
    private companion object {
        const val KEY = "accounts_encrypted"
        // Different UI instances can wrap the same preferences, including during rollback.
        val lock = Any()
    }

    fun load(): List<MoneyAccount>? = synchronized(lock) {
        try {
            val encoded = store.get(KEY) ?: return emptyList()
            val plain = cipher.decryptOrNull(encoded) ?: return null
            // Retiring a supported app must not lock the user out of their accounts.
            Json.decodeFromString<List<MoneyAccount>>(plain).map { account ->
                if (account.linkedApp != null && account.linkedApp !in SpendingRepository.BANK_ALLOWLIST)
                    account.copy(linkedApp = null) else account
            }.takeIf(::validAccounts)
        } catch (_: Exception) {
            null
        }
    }

    fun save(account: MoneyAccount, previous: MoneyAccount?): Boolean = synchronized(lock) {
        if (account.confirmations != previous?.confirmations.orEmpty()) return false
        if (previous != null && account.currency != previous.currency) return false
        if (previous != null && previous.confirmations.isNotEmpty() &&
            (account.openingMinor != previous.openingMinor || account.confirmedAt != previous.confirmedAt ||
                account.kind != previous.kind)) return false
        replace(account, previous)
    }

    fun confirm(previous: MoneyAccount, entry: BalanceConfirmation): Boolean = synchronized(lock) {
        if (entry.undone) return false
        replace(previous.copy(confirmations = previous.confirmations + entry), previous)
    }

    fun undoConfirmation(previous: MoneyAccount): Boolean = synchronized(lock) {
        val history = previous.confirmations.toMutableList()
        val index = history.indexOfLast { !it.undone }
        if (index < 0) return false
        history[index] = history[index].copy(undone = true)
        replace(previous.copy(confirmations = history), previous)
    }

    private fun replace(account: MoneyAccount, previous: MoneyAccount?): Boolean {
        val accounts = load()?.toMutableList() ?: return false
        val index = accounts.indexOfFirst { it.id == account.id }
        if (accounts.getOrNull(index) != previous) return false
        if (previous == null) accounts.add(account) else accounts[index] = account
        return validAccounts(accounts) && write(accounts)
    }

    fun remove(account: MoneyAccount): Boolean = synchronized(lock) {
        val accounts = load()?.toMutableList() ?: return false
        accounts.remove(account) && write(accounts)
    }

    private fun write(accounts: List<MoneyAccount>): Boolean = try {
        val encrypted = cipher.encrypt(Json.encodeToString(accounts))
        commitFields(store, mapOf(KEY to encrypted)) { load() == accounts }
    } catch (_: Exception) {
        false
    }
}

internal fun moneyAccountStore(context: Context): MoneyAccountStore {
    val prefs = context.applicationContext.getSharedPreferences("meena_money_accounts", Context.MODE_PRIVATE)
    return MoneyAccountStore(SharedPrefsStore(prefs), KeystoreSecretsManager.fieldCipher)
}
