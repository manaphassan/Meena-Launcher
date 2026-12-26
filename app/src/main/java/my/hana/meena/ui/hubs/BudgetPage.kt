package my.hana.meena.ui.hubs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.finance.currencyDecimals
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.data.system.categoryLimits
import my.hana.meena.data.system.categoryLimitKey
import my.hana.meena.data.system.monthlyLimitKey
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.LocalLiveTilePaused
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.settings.MetroSubPageHeader

@Composable
internal fun BudgetGlance(rows: List<SpendingTransaction>, limit: Double?, currency: String, symbol: String,
    covered: Boolean, open: () -> Unit) {
    if (limit == null) {
        AccountAction(R.string.spending_budget_set, action = open)
        return
    }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val now = spendingDate(lifecycle.isAtLeast(Lifecycle.State.RESUMED) && !covered && !LocalLiveTilePaused.current)
    val budget = remember(rows, limit, currency, now.get(Calendar.YEAR), now.get(Calendar.DAY_OF_YEAR)) {
        monthlyBudget(rows, limit, currency, now)
    }
    val over = budget.remaining < 0
    val digits = currencyDecimals(currency)
    fun value(n: Double) = "%,.${digits}f".format(Locale.US, n)
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable(onClick = open).padding(vertical = MeenaSpacing.s),
        verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        Text(stringResource(R.string.budget_title), color = MaterialTheme.colorScheme.primary)
        Text(if (over) stringResource(R.string.spending_budget_over, symbol, value(-budget.remaining))
            else stringResource(R.string.spending_budget_remaining, symbol, value(budget.remaining), symbol, value(limit)),
            style = MaterialTheme.typography.titleLarge,
            color = if (over) MaterialTheme.colorScheme.error else MeenaTextWhite)
        Text(stringResource(R.string.budget_per_day, symbol, value(budget.allowance)),
            style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
    }
}

@Composable
internal fun BudgetPage(
    rows: List<SpendingTransaction>, limits: Map<String, Double>, currency: String, symbol: String,
    onBack: () -> Unit, save: (String, Double) -> Boolean
) {
    BackHandler(onBack = onBack)
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val now = spendingDate(lifecycle.isAtLeast(Lifecycle.State.RESUMED))
    val key = monthlyLimitKey(currency)
    val overall = limits[key]
    val budget = remember(rows, overall, currency, now) { monthlyBudget(rows, overall ?: 0.0, currency, now) }
    val categories = remember(limits, currency) { categoryLimits(limits, currency) }
    val legacy = remember(limits) { categoryLimits(limits) }
    val spending = remember(rows, currency, now) {
        spendingSeries(rows.forCurrency(currency), now).categories
    }
    val names = remember(categories, spending, legacy) {
        (spending.keys + categories.keys + legacy.keys + listOf("food", "transport", "shopping", "transfer", "bills", "other"))
            .filterNot { it.startsWith("@monthly:") }
    }
    var editing by remember(currency) { mutableStateOf<String?>(null) }
    val accent = MaterialTheme.colorScheme.primary
    val warning = MaterialTheme.colorScheme.error
    val digits = currencyDecimals(currency)
    fun value(n: Double) = "%,.${digits}f".format(Locale.US, n)
    LazyColumn(Modifier.fillMaxSize().background(MeenaBlack), contentPadding = PaddingValues(MeenaSpacing.l),
        verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
        item { MetroSubPageHeader(stringResource(R.string.settings_page_money), stringResource(R.string.budget_title), onBack) }
        if (overall != null) {
            item {
                val over = budget.remaining < 0
                Text(if (over) stringResource(R.string.spending_budget_over, symbol, value(-budget.remaining))
                    else stringResource(R.string.spending_budget_remaining, symbol, value(budget.remaining), symbol, value(overall)),
                    style = MaterialTheme.typography.headlineMedium, color = if (over) warning else MeenaTextWhite)
                Spacer(Modifier.height(MeenaSpacing.m))
                Box(Modifier.fillMaxWidth().height(6.dp).background(accent.copy(alpha = 0.15f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(budget.fraction).background(if (over) warning else accent))
                }
                Spacer(Modifier.height(MeenaSpacing.s))
                Text(stringResource(R.string.budget_used, stringResource(R.string.finance_amount, symbol, value(budget.spent)),
                    value(overall)), modifier = Modifier.fillMaxWidth(), color = MeenaTextMuted, style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                    SpendingMetric(stringResource(R.string.budget_daily),
                        stringResource(R.string.finance_amount, symbol, value(budget.allowance)), Modifier.weight(1f))
                    SpendingMetric(stringResource(R.string.spending_forecast),
                        stringResource(R.string.finance_amount, symbol, value(budget.forecast)), Modifier.weight(1f))
                }
                Text(pluralStringResource(R.plurals.budget_days_left, budget.daysLeft, budget.daysLeft),
                    color = MeenaTextMuted, style = MaterialTheme.typography.bodySmall)
                if (budget.remaining >= 0 && budget.forecast > overall) {
                    Text(stringResource(R.string.budget_projected_over), color = warning)
                }
            }
        }
        if (budget.omitted > 0) item { Text(stringResource(R.string.budget_foreign), color = MeenaTextMuted) }
        if (budget.legacy > 0) item { Text(stringResource(R.string.budget_legacy, currency.lowercase()), color = MeenaTextMuted) }
        item { AccountAction(if (overall == null) R.string.spending_budget_set else R.string.budget_change) { editing = key } }
        item {
            Text(stringResource(R.string.budget_categories), style = MaterialTheme.typography.headlineMedium, color = MeenaTextWhite)
            Text(stringResource(R.string.budget_independent), style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
            if (legacy.keys.any { it !in categories }) Text(stringResource(R.string.budget_confirm_currency), color = MeenaTextMuted)
        }
        items(names, key = { it }) { name ->
            val limit = categories[name]
            val spent = spending[name] ?: 0.0
            if (limit == null) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable { editing = name },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(name.lowercase(), Modifier.weight(1f), color = MeenaTextWhite)
                    Text(stringResource(if (name in legacy) R.string.budget_unconfirmed else R.string.spending_budget_none), color = accent)
                }
            } else {
                SpendingBar(name, symbol, spent, limit, budget = true) { editing = name }
                if (spent > limit) Text(stringResource(R.string.spending_budget_over, symbol, value(spent - limit)), color = warning)
            }
        }
    }
    editing?.let { target ->
        val category = target.takeUnless { it == key }
        val storageKey = category?.let { categoryLimitKey(currency, it) } ?: key
        BudgetEditor(category, limits[storageKey] ?: legacy[target], currency,
            onClose = { editing = null }, save = { save(storageKey, it) })
    }
}

@Composable
private fun BudgetEditor(category: String?, current: Double?, currency: String, onClose: () -> Unit, save: (Double) -> Boolean) {
    var input by remember { mutableStateOf(current?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    fun commit(amount: Double) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { save(amount) }
            busy = false
            if (ok) onClose() else error = R.string.spending_write_failed
        }
    }
    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(
        securePolicy = SecureFlagPolicy.SecureOn)) {
        Column(Modifier.fillMaxWidth().background(MeenaBlack).imePadding().verticalScroll(rememberScrollState()).padding(MeenaSpacing.l),
            verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            Text(stringResource(if (category == null) R.string.budget_title else R.string.budget_category_edit),
                style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            if (category != null) Text(stringResource(R.string.spending_budget_hint, category.lowercase()), color = MeenaTextWhite)
            AccountField(R.string.spending_budget, input, busy, numeric = true) { if (it.length <= 24) { input = it; error = null } }
            Text(stringResource(R.string.budget_overall_hint, currency.lowercase()), color = MeenaTextMuted)
            error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            Row {
                AccountAction(R.string.action_save, Modifier.weight(1f), !busy) {
                    val limit = parseMonthlyLimit(input, currency)
                    if (limit == null) error = R.string.spending_budget_invalid else commit(limit)
                }
                AccountAction(R.string.action_cancel, Modifier.weight(1f), !busy, onClose)
            }
            if (current != null) AccountAction(R.string.spending_budget_clear, enabled = !busy) { commit(0.0) }
        }
    }
}
