package my.hana.meena.ui.hubs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Currency
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.finance.*
import my.hana.meena.data.system.SpendingRepository
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroDialog
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroListPickerRow
import my.hana.meena.ui.components.MetroPickerItem
import my.hana.meena.ui.components.MetroToggleRow
import my.hana.meena.ui.components.metroClickable

private val AccountKind.title: Int get() = when (this) {
    AccountKind.BANK -> R.string.accounts_bank
    AccountKind.WALLET -> R.string.accounts_wallet
    AccountKind.CASH -> R.string.accounts_cash
    AccountKind.SAVINGS -> R.string.accounts_savings
    AccountKind.INVESTMENT -> R.string.accounts_investment
    AccountKind.CREDIT -> R.string.accounts_credit
}

private val MoneyAccount.opening: BigDecimal get() =
    BigDecimal.valueOf(openingMinor, Currency.getInstance(currency).defaultFractionDigits)

@Composable
internal fun accountAmount(code: String, amount: BigDecimal): String {
    val unit = if (code == "MYR") "rm" else code.lowercase()
    val formatted = "%,.${amount.scale()}f".format(Locale.US, amount)
    return stringResource(R.string.finance_amount, unit, formatted)
}

internal fun nextBalanceDue(movements: List<SpendingTransaction>, now: Long): Long? {
    var next: Long? = null
    for (row in movements) {
        val route = row.movement ?: continue
        if (!route.confirmed || !route.valid(row)) continue
        val receipt = route.receiptAt
        if (route.receiptId != null && receipt == null) continue
        if (row.timestamp > now && (next == null || row.timestamp < next)) next = row.timestamp
        if (receipt != null && receipt > now && (next == null || receipt < next)) next = receipt
    }
    return next
}

@Composable
internal fun balanceTime(movements: List<SpendingTransaction>, active: Boolean = true): Long {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val running = active && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var now by remember(movements, running) { mutableLongStateOf(System.currentTimeMillis()) }
    val at = now
    LaunchedEffect(movements, running, at) {
        if (!running || movements.isEmpty()) return@LaunchedEffect
        val due = withContext(Dispatchers.Default) { nextBalanceDue(movements, at) } ?: return@LaunchedEffect
        delay((due - System.currentTimeMillis()).coerceAtLeast(1L))
        now = System.currentTimeMillis()
    }
    return at
}

@Composable
internal fun <T : Any> rememberMoneySnapshot(vararg inputs: Any?, compute: () -> T): T? {
    // Replace the result immediately on input changes, without hashing the ledger in key().
    val result = remember(*inputs) { mutableStateOf<T?>(null) }
    LaunchedEffect(result) { result.value = withContext(Dispatchers.Default) { compute() } }
    return result.value
}

private data class AccountSnapshot(
    val balances: List<AccountBalance>, val totals: Map<String, BigDecimal>, val hasUnassigned: Boolean
)

@Composable
internal fun MoneyAccounts(
    visible: Boolean, defaultCurrency: String, storage: MoneyAccountStore? = null,
    movements: List<SpendingTransaction>? = emptyList(), loadFailed: Boolean = false,
    openAccountId: String? = null, onAccountOpened: () -> Unit = {},
    onAccountsChanged: () -> Unit = {}
) {
    if (!visible) return
    val context = LocalContext.current
    val store = remember(storage, context) { storage ?: moneyAccountStore(context) }
    var accounts by remember { mutableStateOf<List<MoneyAccount>?>(null) }
    var loading by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<MoneyAccount?>(null) }
    LaunchedEffect(loading) {
        if (loading) {
            accounts = withContext(Dispatchers.IO) { store.load() }
            loading = false
        }
    }
    val rows = accounts
    LaunchedEffect(openAccountId, loading) {
        if (openAccountId == null || loading) return@LaunchedEffect
        rows?.firstOrNull { it.id == openAccountId }?.let {
            selected = it
            editing = true
        }
        onAccountOpened()
    }
    val snapshot = if (loading || rows.isNullOrEmpty()) null else {
        val now = balanceTime(movements.orEmpty())
        rememberMoneySnapshot(rows, movements, now) {
            val balances = estimateBalances(rows, movements.orEmpty(), now)
            val earliest = rows.minOf { it.confirmations.lastOrNull { c -> !c.undone }?.at ?: it.confirmedAt }
            val hasUnassigned = movements.orEmpty().any { row ->
                row.timestamp > earliest && row.movement?.confirmed != true && row.movement?.linkedId == null
            }
            AccountSnapshot(balances, availableTotals(balances), hasUnassigned)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        when {
            loading || (!rows.isNullOrEmpty() && snapshot == null) ->
                Text(stringResource(R.string.accounts_load), color = MeenaTextMuted)
            rows == null -> AccountAction(R.string.accounts_load_error) { loading = true }
            else -> {
                if (snapshot != null) {
                    Text(stringResource(R.string.accounts_title), style = MaterialTheme.typography.headlineMedium, color = MeenaTextWhite)
                    val totals = snapshot.totals
                    if (totals.isNotEmpty()) {
                        Text(stringResource(if (movements == null) R.string.balance_snapshots else R.string.accounts_total), style = MaterialTheme.typography.bodyMedium, color = MeenaTextMuted)
                        totals.forEach { (code, total) ->
                            Text(accountAmount(code, total), style = MaterialTheme.typography.headlineLarge, color = MeenaTextWhite)
                        }
                    }
                    val hint = when {
                        loadFailed -> R.string.balance_unreadable
                        movements == null -> R.string.balance_off
                        snapshot.hasUnassigned -> R.string.balance_unassigned
                        else -> R.string.accounts_manual
                    }
                    Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
                    snapshot.balances.forEach { balance ->
                        AccountRow(balance) { selected = balance.account; editing = true }
                    }
                }
                AccountAction(R.string.accounts_add) { selected = null; editing = true }
            }
        }
    }
    if (editing && rows != null) {
        val balance = snapshot?.balances?.firstOrNull { it.account == selected }
        AccountEditor(selected, rows, defaultCurrency, store, balance, movements != null, onClose = { editing = false }) {
            editing = false
            loading = true
            onAccountsChanged()
        }
    }
}

@Composable
internal fun balanceDate(time: Long): String = remember(time) {
    SimpleDateFormat("d MMM yyyy, HH:mm", Locale.US).format(Date(time)).lowercase()
}

@Composable
private fun AccountRow(balance: AccountBalance, open: () -> Unit) {
    val account = balance.account
    val entered = balanceDate(balance.asOf)
    val cardCredit = account.kind == AccountKind.CREDIT && balance.amount.signum() < 0
    val amount = accountAmount(account.currency, if (cardCredit) balance.amount.abs() else balance.amount)
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable(onClick = open).padding(vertical = MeenaSpacing.s),
        verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            Text(account.name.lowercase(), style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite,
                modifier = Modifier.weight(1f).alignByBaseline())
            Text(amount, style = MaterialTheme.typography.titleMedium, color = MeenaTextWhite,
                modifier = Modifier.alignByBaseline())
        }
        account.linkedApp?.let { app ->
            val label = SpendingRepository.BANK_ALLOWLIST.getValue(app).first.lowercase()
            Text(stringResource(R.string.accounts_linked_to, label),
                style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
        }
        if (balance.pending > 0) Text(stringResource(R.string.balance_pending, balance.pending),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        val kind = stringResource(account.kind.title)
        val status = when {
            cardCredit -> stringResource(R.string.balance_card_credit)
            account.kind == AccountKind.CREDIT -> stringResource(R.string.settings_status_pair, kind, stringResource(R.string.accounts_owed))
            !account.included -> stringResource(R.string.settings_status_pair, kind, stringResource(R.string.accounts_excluded))
            else -> kind
        }
        Text(stringResource(R.string.settings_status_pair, status, stringResource(R.string.accounts_entered, entered)),
            style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
    }
}

@Composable
private fun AccountEditor(
    previous: MoneyAccount?, accounts: List<MoneyAccount>, defaultCurrency: String, store: MoneyAccountStore,
    balance: AccountBalance?, tracking: Boolean, onClose: () -> Unit, onSaved: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(previous?.name.orEmpty()) }
    var kind by remember { mutableStateOf(previous?.kind ?: AccountKind.BANK) }
    var currency by remember { mutableStateOf(previous?.currency ?: moneyCurrencies.firstOrNull { it.first == defaultCurrency }?.first ?: "MYR") }
    var amount by remember { mutableStateOf(previous?.opening?.toPlainString().orEmpty()) }
    var included by remember { mutableStateOf(previous?.included ?: true) }
    var linkedApp by remember { mutableStateOf(previous?.linkedApp) }
    var pickApp by remember { mutableStateOf(false) }
    var pickKind by remember { mutableStateOf(false) }
    var pickCurrency by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val credit = kind == AccountKind.CREDIT
    var reconciling by remember { mutableStateOf(false) }
    if (previous != null && balance == null) return
    val fixedOpening = previous != null && (previous.confirmations.isNotEmpty() || (balance?.applied ?: 0) > 0 || (balance?.pending ?: 0) > 0)
    fun write(action: () -> Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            val success = withContext(Dispatchers.IO) { action() }
            busy = false
            if (success) onSaved() else error = R.string.accounts_write_error
        }
    }
    fun save() {
        val nickname = name.trim()
        val minor = parseOpeningMinor(amount.trim(), currency)
        when {
            nickname.isBlank() || nickname.any { it.isISOControl() } || accounts.any {
                it.id != previous?.id && it.name.equals(nickname, ignoreCase = true)
            } -> error = R.string.accounts_invalid_name
            minor == null || (credit && minor < 0) -> error = R.string.accounts_invalid_amount
            else -> {
                val confirmed = if (previous != null && previous.openingMinor == minor && previous.kind == kind)
                    previous.confirmedAt else System.currentTimeMillis()
                val account = MoneyAccount(previous?.id ?: UUID.randomUUID().toString(), nickname, kind,
                    currency, minor, confirmed, included && !credit, linkedApp, previous?.confirmations.orEmpty())
                write { store.save(account, previous) }
            }
        }
    }
    if (reconciling && balance != null) {
        BalanceCheck(balance, store, tracking, onClose = { reconciling = false }, onSaved = onSaved)
        return
    }
    AccountDialog(onDismiss = { if (!busy) onClose() }) {
        Column(Modifier.fillMaxSize().background(MeenaBlack).imePadding().verticalScroll(rememberScrollState())
            .padding(MeenaSpacing.l), verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            Text(stringResource(if (previous == null) R.string.accounts_add else R.string.accounts_edit),
                style = MaterialTheme.typography.headlineLarge, color = MeenaTextWhite)
            Text(stringResource(R.string.accounts_privacy), color = MeenaTextMuted, style = MaterialTheme.typography.bodySmall)
            if (previous != null && balance != null) {
                AccountAction(R.string.balance_confirm, enabled = !busy) { reconciling = true }
            }
            AccountField(R.string.accounts_name, name, busy) { if (it.length <= 40) name = it }
            if (fixedOpening) Text(stringResource(kind.title), color = MeenaTextMuted)
            else MetroListPickerRow(stringResource(R.string.accounts_type), stringResource(kind.title), { if (!busy) pickKind = true })
            if (previous == null) {
                MetroListPickerRow(stringResource(R.string.math_currency), currency.lowercase(), { if (!busy) pickCurrency = true })
            } else {
                Text(currency.lowercase(), color = MeenaTextMuted)
            }
            AccountField(if (credit) R.string.accounts_owed else R.string.accounts_opening, amount, busy || fixedOpening, numeric = true) {
                if (it.length <= 24) amount = it
            }
            if (credit) Text(stringResource(R.string.accounts_credit_hint), color = MeenaTextMuted)
            else MetroToggleRow(stringResource(R.string.accounts_include), included, { included = it }, enabled = !busy)
            if (kind != AccountKind.CASH) {
                val label = linkedApp?.let { SpendingRepository.BANK_ALLOWLIST.getValue(it).first }
                MetroListPickerRow(stringResource(R.string.accounts_link_app),
                    label ?: stringResource(R.string.accounts_no_link), { if (!busy) pickApp = true })
                Text(stringResource(R.string.accounts_link_notice), color = MeenaTextMuted,
                    style = MaterialTheme.typography.bodySmall)
            }
            error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                AccountAction(R.string.action_save, Modifier.weight(1f), !busy) { save() }
                AccountAction(R.string.action_cancel, Modifier.weight(1f), !busy, onClose)
            }
            if (previous != null) AccountAction(R.string.accounts_remove, enabled = !busy) { remove = true }
        }
        if (pickKind) MetroListPicker(stringResource(R.string.accounts_type),
            AccountKind.entries.map { MetroPickerItem(it.name, stringResource(it.title)) }, kind.name,
            onSelect = { key ->
                val next = AccountKind.valueOf(key)
                if ((next == AccountKind.CREDIT) != credit) amount = ""
                if (next == AccountKind.CASH) linkedApp = null
                kind = next
            }, onDismiss = { pickKind = false })
        if (pickApp) {
            val noLink = stringResource(R.string.accounts_no_link)
            val choices = remember(accounts, previous, noLink) {
                val taken = accounts.filter { it.id != previous?.id }.mapNotNull { it.linkedApp }.toSet()
                buildList {
                    add(MetroPickerItem("", noLink))
                    SpendingRepository.BANK_ALLOWLIST.forEach { (app, info) ->
                        if (app !in taken) add(MetroPickerItem(app, info.first))
                    }
                }
            }
            MetroListPicker(stringResource(R.string.accounts_link_app), choices, linkedApp.orEmpty(),
                onSelect = { linkedApp = it.ifEmpty { null } }, onDismiss = { pickApp = false })
        }
        if (pickCurrency) MetroListPicker(stringResource(R.string.math_currency),
            moneyCurrencies.map { MetroPickerItem(it.first, it.first.lowercase()) }, currency,
            onSelect = { if (currency != it) amount = ""; currency = it }, onDismiss = { pickCurrency = false })
        if (remove && previous != null) MetroDialog(
            title = stringResource(R.string.accounts_remove),
            message = stringResource(R.string.accounts_remove_question, previous.name.lowercase()),
            confirmText = stringResource(R.string.action_yes), dismissText = stringResource(R.string.action_no),
            onConfirm = { remove = false; write { store.remove(previous) } }, onDismiss = { remove = false }
        )
    }
}

@Composable
private fun AccountDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    // A dialog creates its own window. Keep the same display and text scaling as the Money page.
    val density = LocalDensity.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn
    )) {
        CompositionLocalProvider(LocalDensity provides density, content = content)
    }
}

@Composable
internal fun AccountField(label: Int, value: String, busy: Boolean, numeric: Boolean = false, change: (String) -> Unit) {
    val title = stringResource(label)
    Text(title, color = MeenaTextMuted, style = MaterialTheme.typography.bodyMedium)
    BasicTextField(value, change, singleLine = true, enabled = !busy,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text, autoCorrectEnabled = false),
        textStyle = MaterialTheme.typography.titleLarge.copy(color = MeenaTextWhite),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = title }
            .padding(vertical = MeenaSpacing.s).heightIn(min = 48.dp))
}

@Composable
internal fun AccountAction(label: Int, modifier: Modifier = Modifier, enabled: Boolean = true, action: () -> Unit) {
    Box(modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable(enabled = enabled, onClick = action),
        contentAlignment = Alignment.CenterStart) {
        Text(stringResource(label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
    }
}
