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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.data.system.needsReview
import my.hana.meena.data.system.suspiciousMerchant
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroListPickerRow
import my.hana.meena.ui.components.MetroPickerItem
import my.hana.meena.ui.settings.MetroSubPageHeader
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal enum class SearchType(val label: Int) {
    INCOMING(R.string.move_incoming), OUTGOING(R.string.move_outgoing), TRANSFER(R.string.tx_transfer)
}

internal enum class SearchStatus(val label: Int) {
    PENDING(R.string.tx_pending), REVIEWED(R.string.tx_reviewed),
    EXCLUDED(R.string.spending_excluded_status), RECORDED(R.string.tx_recorded)
}

private fun SpendingTransaction.searchType() = when {
    movement?.transfer == true -> SearchType.TRANSFER
    movement?.incoming == true -> SearchType.INCOMING
    else -> SearchType.OUTGOING
}

private fun SpendingTransaction.searchStatus(duplicateIds: Set<String>) = when {
    entryDecision == EntryDecision.EXCLUDE || review?.excluded == true -> SearchStatus.EXCLUDED
    id in duplicateIds || needsReview() -> SearchStatus.PENDING
    entryDecision == EntryDecision.KEEP || review != null || movement?.confirmed == true -> SearchStatus.REVIEWED
    else -> SearchStatus.RECORDED
}

internal data class TransactionFilter(
    val query: String = "", val account: String? = null, val bank: String? = null,
    val category: String? = null, val type: SearchType? = null, val status: SearchStatus? = null,
    val start: String = "", val end: String = ""
) {
    private fun bounds(): LongRange? {
        if (start.isBlank() && end.isBlank()) return Long.MIN_VALUE..Long.MAX_VALUE
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
        fun midnight(input: String): Long? {
            val date = format.parse(input, java.text.ParsePosition(0)) ?: return null
            return date.time.takeIf { format.format(date) == input }
        }
        val first = if (start.isBlank()) Long.MIN_VALUE else midnight(start) ?: return null
        // Advance a calendar day, not 24 hours, across daylight saving changes.
        val last = if (end.isBlank()) Long.MAX_VALUE else {
            format.calendar.timeInMillis = midnight(end) ?: return null
            format.calendar.add(Calendar.DAY_OF_MONTH, 1)
            format.calendar.timeInMillis - 1
        }
        return (first..last).takeUnless { it.isEmpty() }
    }

    fun validDates() = bounds() != null

    fun select(rows: List<SpendingTransaction>, names: Map<String, String>, duplicateIds: Set<String>): List<SpendingTransaction> {
        if (this == TransactionFilter()) return rows
        val range = bounds() ?: return emptyList()
        val term = query.trim()
        val amount = term.replace(",", "")
        val numeric = amount.any(Char::isDigit)
        fun String?.matchesTerm() = this?.contains(term, ignoreCase = true) == true
        return rows.filter { row ->
            val route = row.movement
            row.timestamp in range &&
                (account == null || route?.source == account || route?.destination == account) &&
                (bank == null || row.bank.trim().equals(bank, true)) &&
                (category == null || row.category.trim().equals(category, true)) &&
                (type == null || row.searchType() == type) &&
                (status == null || row.searchStatus(duplicateIds) == status) &&
                (term.isEmpty() || row.merchant.matchesTerm() || row.bank.matchesTerm() || row.category.matchesTerm() ||
                    names[route?.source].matchesTerm() || names[route?.destination].matchesTerm() ||
                    (numeric && spendingValue(row.amount).replace(",", "").contains(amount)))
        }
    }
}

@Composable
internal fun TransactionSearch(
    rows: List<SpendingTransaction>, accounts: List<MoneyAccount>, duplicateIds: Set<String>,
    currencySymbol: String, onBack: () -> Unit
) {
    var filter by remember { mutableStateOf(TransactionFilter()) }
    var editing by remember { mutableStateOf(false) }
    val names = remember(accounts) { accounts.associate { it.id to it.name.lowercase() } }
    val page = Modifier.fillMaxSize().background(MeenaBlack).imePadding()
    if (editing) {
        SearchFilters(page, rows, accounts, filter, cancel = { editing = false }) {
            filter = it
            editing = false
        }
        return
    }
    BackHandler(onBack = onBack)
    val request = filter
    // A fresh state prevents old matches flashing while a new search runs.
    val searchKey = remember(rows, names, duplicateIds, request) { Any() }
    val results = key(searchKey) {
        produceState<List<SpendingTransaction>?>(null) {
            value = withContext(Dispatchers.Default) { request.select(rows, names, duplicateIds) }
        }.value
    }
    LazyColumn(page, contentPadding = PaddingValues(MeenaSpacing.l),
        verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
        item {
            Column {
                MetroSubPageHeader(stringResource(R.string.settings_page_money), stringResource(R.string.tx_title), onBack)
                AccountField(R.string.tx_query, filter.query, false) { filter = filter.copy(query = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                    AccountAction(R.string.tx_filters, Modifier.weight(1f)) { editing = true }
                    AccountAction(R.string.action_clear_all, Modifier.weight(1f)) { filter = TransactionFilter() }
                }
            }
        }
        when {
            results == null -> item { Text(stringResource(R.string.tx_searching), color = MeenaTextMuted) }
            results.isEmpty() -> item {
                Text(stringResource(if (rows.isEmpty()) R.string.move_empty else R.string.tx_none), color = MeenaTextMuted)
            }
            else -> items(results) { SearchResult(it, names, duplicateIds, currencySymbol) }
        }
    }
}

@Composable
private fun SearchFilters(
    modifier: Modifier, rows: List<SpendingTransaction>, accounts: List<MoneyAccount>, initial: TransactionFilter,
    cancel: () -> Unit, apply: (TransactionFilter) -> Unit
) {
    BackHandler(onBack = cancel)
    var draft by remember { mutableStateOf(initial) }
    val valid = remember(draft.start, draft.end) { draft.validDates() }
    fun choices(field: (SpendingTransaction) -> String) = rows.asSequence().map { field(it).trim().lowercase() }
        .filter { it.isNotEmpty() }.distinct().sorted().map { MetroPickerItem(it, it) }.toList()
    Column(modifier.verticalScroll(rememberScrollState()).padding(MeenaSpacing.l)) {
        MetroSubPageHeader(stringResource(R.string.tx_title), stringResource(R.string.tx_filters), cancel)
        SearchChoice(R.string.tx_account, draft.account, accounts.map {
            MetroPickerItem(it.id, it.name.lowercase(), it.currency.lowercase())
        }) { draft = draft.copy(account = it) }
        SearchChoice(R.string.tx_bank, draft.bank, remember(rows) { choices { it.bank } }) {
            draft = draft.copy(bank = it)
        }
        SearchChoice(R.string.tx_category, draft.category, remember(rows) { choices { it.category } }) {
            draft = draft.copy(category = it)
        }
        SearchChoice(R.string.tx_type, draft.type?.name, SearchType.entries.map {
            MetroPickerItem(it.name, stringResource(it.label))
        }) { draft = draft.copy(type = it?.let(SearchType::valueOf)) }
        SearchChoice(R.string.tx_status, draft.status?.name, SearchStatus.entries.map {
            MetroPickerItem(it.name, stringResource(it.label))
        }) { draft = draft.copy(status = it?.let(SearchStatus::valueOf)) }
        AccountField(R.string.tx_start, draft.start, false) { draft = draft.copy(start = it.trim()) }
        AccountField(R.string.tx_end, draft.end, false) { draft = draft.copy(end = it.trim()) }
        if (!valid) Text(stringResource(R.string.tx_dates_error), color = MeenaTextWhite)
        AccountAction(R.string.tx_apply, enabled = valid) { apply(draft) }
    }
}

@Composable
private fun SearchChoice(label: Int, selected: String?, choices: List<MetroPickerItem>, change: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val title = stringResource(label)
    val any = MetroPickerItem("", stringResource(R.string.tx_any))
    MetroListPickerRow(title, choices.find { it.key == selected }?.title ?: any.title, { open = true })
    if (open) MetroListPicker(title, listOf(any) + choices, selected.orEmpty(),
        onSelect = { change(it.ifEmpty { null }) }, onDismiss = { open = false })
}

@Composable
private fun SearchResult(row: SpendingTransaction, names: Map<String, String>, duplicateIds: Set<String>, symbol: String) {
    val route = row.movement
    val currency = row.spendingUnit(symbol)
    val bank = row.bank.trim().lowercase().ifBlank { stringResource(R.string.spending_source_missing) }
    val merchant = row.merchant.trim().lowercase().takeUnless { it == bank || suspiciousMerchant(it) }
        ?: stringResource(R.string.spending_unknown_merchant)
    val missing = stringResource(R.string.move_unknown)
    val account = when {
        route?.transfer == true -> stringResource(R.string.move_route, names[route.source] ?: missing, names[route.destination] ?: missing)
        route?.confirmed == true -> names[route.source ?: route.destination] ?: missing
        else -> null
    }
    val status = when {
        row.id in duplicateIds && row.searchStatus(duplicateIds) == SearchStatus.PENDING -> R.string.spending_possible_duplicate
        row.review?.keepBoth == true -> R.string.spending_kept_both
        row.review?.excluded == false -> R.string.spending_counted_once
        row.entryDecision == EntryDecision.KEEP -> R.string.spending_kept_status
        else -> row.searchStatus(duplicateIds).label
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        Row(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            Text(merchant, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite)
            Text(stringResource(R.string.finance_amount, currency, spendingValue(row.amount)),
                style = MaterialTheme.typography.titleMedium, color = MeenaTextWhite)
        }
        Text(stringResource(R.string.spending_row_details, stringResource(row.searchType().label),
            account?.let { stringResource(R.string.settings_status_pair, bank, it) } ?: bank, stringResource(status)),
            style = MaterialTheme.typography.bodyMedium, color = MeenaTextWhite)
        Text(stringResource(R.string.settings_status_pair, row.category.lowercase(), recordedAt(row)),
            style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
    }
}
