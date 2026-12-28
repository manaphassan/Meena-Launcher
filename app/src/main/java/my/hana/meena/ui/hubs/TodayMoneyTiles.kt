package my.hana.meena.ui.hubs

import android.app.KeyguardManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import java.math.BigDecimal
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.finance.*
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.model.validMoneyPins
import my.hana.meena.data.system.*
import my.hana.meena.ui.components.MoneyTileGrid
import my.hana.meena.ui.widgets.WidgetState

internal enum class MoneyTileSize { SMALL, MEDIUM, WIDE }
internal data class MoneyTile(
    val id: String, val size: MoneyTileSize, val label: String, val value: String, val caption: String,
    val alternate: LiveFace? = null, val bars: List<Double> = emptyList(), val progress: Float? = null
)

@Composable
internal fun moneyContentVisible(amountsVisible: Boolean): Boolean {
    if (!amountsVisible) return false
    val context = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val veiled by PrivacyVeil.hidden.collectAsState()
    val lock = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    return !veiled && lifecycle.isAtLeast(Lifecycle.State.RESUMED) && lock?.isKeyguardLocked == false
}

internal data class MoneyTileSnapshot(
    val totals: Map<String, BigDecimal>, val balances: Map<String, AccountBalance>,
    val series: SpendingSeries, val budget: MonthlyBudget?, val reviewCount: Int
)

internal fun moneyTileSnapshot(
    accounts: List<MoneyAccount>, counted: List<SpendingTransaction>, movements: List<SpendingTransaction>,
    limit: Double?, currency: String, now: Calendar
): MoneyTileSnapshot {
    val balances = estimateBalances(accounts, movements, now.timeInMillis)
    val rows = counted.forCurrency(currency)
    val duplicates = possibleDuplicates(counted)
    return MoneyTileSnapshot(availableTotals(balances), balances.associateBy { it.account.id },
        spendingSeries(rows, now), limit?.let { monthlyBudget(counted, it, currency, now) },
        counted.count { it.id in duplicates || it.needsReview() })
}

@Composable
internal fun TodayMoneyTiles(
    settings: MeenaUserSettings, amountsVisible: Boolean, active: Boolean, onOpen: (String) -> Unit
) {
    val context = LocalContext.current
    val pins = remember(settings.moneyTiles) { validMoneyPins(settings.moneyTiles) }
    if (pins.isEmpty()) return
    if (!moneyContentVisible(amountsVisible)) {
        androidx.compose.material3.Text(stringResource(R.string.money_tile_hidden), color = my.hana.meena.theme.MeenaTextMuted)
        return
    }
    val enabled = settings.widgetConfigs[SpendingRepository.id]?.isEnabled == true
    val needsAccounts = pins.keys.any { it == "available" || it.startsWith("account:") }
    if (!active) return
    val (accounts, ledgerReady, budgetsReady) = key(enabled, needsAccounts) {
        produceState<Triple<List<MoneyAccount>?, Boolean, Boolean>?>(null) {
            value = withContext(Dispatchers.IO) {
                SpendingRepository.isOptedIn = enabled
                val accounts = if (needsAccounts) moneyAccountStore(context).load() else null
                val ledgerReady = enabled && SpendingRepository.loadMovements(context)
                val budgetsReady = enabled && SpendingRepository.readBudgets(context)
                Triple(accounts, ledgerReady, budgetsReady)
            }
        }.value
    } ?: return
    val state by SpendingRepository.state.collectAsState()
    val movements by SpendingRepository.movements.collectAsState()
    val budgets by SpendingRepository.budgetsFlow.collectAsState()
    val code = settings.currencyCode
    val limit = if (budgetsReady) budgets[monthlyLimitKey(code)] else null
    val date = spendingDate(active)
    val rows = accounts.orEmpty()
    val counted = (state as? WidgetState.Ready)?.data.orEmpty()
    val ledger = if (ledgerReady && needsAccounts) movements else emptyList()
    val balanceAt = balanceTime(ledger, active && ledgerReady && needsAccounts)
    val snapshot = rememberMoneySnapshot(rows, counted, ledger, ledgerReady, balanceAt, limit, code,
        date.timeZone.id, date.get(Calendar.YEAR), date.get(Calendar.DAY_OF_YEAR)) {
        moneyTileSnapshot(rows, counted, ledger, limit, code, Calendar.getInstance())
    } ?: return
    val tiles = mutableListOf<MoneyTile>()
    for ((id, sizeName) in pins) {
        val size = MoneyTileSize.entries.first { it.name.equals(sizeName, ignoreCase = true) }
        val tile = moneyTile(id, size, snapshot, code, enabled, ledgerReady, budgetsReady, accounts != null)
        if (tile != null) tiles.add(tile)
    }
    MoneyTileGrid(tiles, active && settings.liveTiles && !settings.reducedMotion, onOpen)
}

@Composable
internal fun moneyTile(
    id: String, size: MoneyTileSize, snapshot: MoneyTileSnapshot, code: String, enabled: Boolean,
    ledgerReady: Boolean, budgetsReady: Boolean, accountsReady: Boolean
): MoneyTile? {
    val setup = stringResource(R.string.money_tile_missing)
    val check = stringResource(R.string.money_tile_check)
    val status = stringResource(if (ledgerReady) R.string.money_tile_estimate else R.string.money_tile_saved)
    val unavailable = enabled && !ledgerReady
    @Composable fun amount(value: Double) = accountAmount(code, BigDecimal.valueOf(value).setScale(
        currencyDecimals(code), java.math.RoundingMode.HALF_UP))
    return when (id) {
        "available" -> {
            val selected = snapshot.totals.entries.firstOrNull { it.key == code } ?: snapshot.totals.entries.firstOrNull()
            val label = stringResource(if (enabled) R.string.money_tile_balance else R.string.balance_snapshots)
            when {
                unavailable || !accountsReady -> MoneyTile(id, size, label, check, "")
                selected == null -> MoneyTile(id, size, label, setup, "")
                else -> {
                    val other = snapshot.totals.entries.firstOrNull { it.key != selected.key }
                    MoneyTile(id, size, label, accountAmount(selected.key, selected.value), status,
                        other?.let { LiveFace(accountAmount(it.key, it.value), label, status) })
                }
            }
        }
        "spending" -> {
            val label = stringResource(R.string.money_tile_spent)
            if (!ledgerReady) return MoneyTile(id, size, label, if (enabled) check else setup, "")
            val today = snapshot.series.days.last()
            val month = snapshot.series.months.last()
            MoneyTile(id, size, label, amount(today.total),
                pluralStringResource(R.plurals.spending_payment_count, today.count, today.count),
                LiveFace(amount(month.total), stringResource(R.string.spending_glance_month),
                    pluralStringResource(R.plurals.spending_payment_count, month.count, month.count)),
                bars = snapshot.series.days.map { it.total })
        }
        "budget" -> {
            val label = stringResource(R.string.budget_title)
            val b = snapshot.budget
            if (unavailable || enabled && !budgetsReady) return MoneyTile(id, size, label, check, "")
            if (!enabled || b == null) return MoneyTile(id, size, label, setup, "")
            MoneyTile(id, size, label, amount(kotlin.math.abs(b.remaining)),
                stringResource(if (b.remaining < 0) R.string.money_tile_over else R.string.money_tile_remaining),
                LiveFace(amount(b.allowance), stringResource(R.string.budget_daily)), progress = b.fraction)
        }
        "review" -> if (ledgerReady && snapshot.reviewCount > 0) MoneyTile(id, size,
            stringResource(R.string.money_tiles_review), snapshot.reviewCount.toString(),
            stringResource(R.string.money_tile_review)) else null
        else -> {
            val b = snapshot.balances[id.removePrefix("account:")]
            if (accountsReady && b == null) return null
            if (!accountsReady || b == null || unavailable) return MoneyTile(id, size, stringResource(R.string.accounts_title), check, "")
            val credit = b.account.kind == AccountKind.CREDIT
            val caption = when {
                credit && b.amount.signum() < 0 -> stringResource(
                    if (ledgerReady) R.string.balance_card_credit else R.string.money_tile_saved_credit)
                credit -> stringResource(if (ledgerReady) R.string.balance_estimate_owed else R.string.money_tile_saved_owed)
                b.pending > 0 -> check
                else -> status
            }
            val name = b.account.name.lowercase()
            MoneyTile(id, size, name, accountAmount(b.account.currency,
                if (credit) b.amount.abs() else b.amount), caption,
                LiveFace(balanceDate(b.asOf), name, stringResource(R.string.balance_baseline)))
        }
    }
}
