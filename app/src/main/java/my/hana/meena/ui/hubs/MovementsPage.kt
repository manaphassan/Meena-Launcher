package my.hana.meena.ui.hubs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import my.hana.meena.R
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.data.system.transferMatches
import my.hana.meena.data.system.suspiciousMerchant
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroDialog
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroListPickerRow
import my.hana.meena.ui.components.MetroPickerItem
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.settings.MetroSubPageHeader

@Composable
internal fun MovementsPage(
    rows: List<SpendingTransaction>, accounts: List<MoneyAccount>, onBack: () -> Unit,
    onRoute: (SpendingTransaction, String?, String?, String?) -> Unit,
    onUndo: (SpendingTransaction) -> Unit
) {
    BackHandler(onBack = onBack)
    val byId = remember(accounts) { accounts.associateBy { it.id } }
    val matches = remember(rows) { transferMatches(rows) }
    var expanded by remember { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize().background(MeenaBlack), contentPadding = PaddingValues(MeenaSpacing.l),
        verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
        item {
            MetroSubPageHeader(stringResource(R.string.settings_page_money), stringResource(R.string.move_title), onBack)
            Text(stringResource(R.string.move_help), style = MaterialTheme.typography.bodyMedium, color = MeenaTextMuted)
        }
        if (rows.isEmpty()) item { Text(stringResource(R.string.move_empty), color = MeenaTextMuted) }
        items(rows, key = { it.id }) { row ->
            val route = row.movement
            val incoming = route?.incoming == true
            val match = matches[row.id]?.takeIf { route?.linkedId in byId && it.movement?.linkedId in byId }
            val unknown = stringResource(R.string.move_unknown)
            val source = byId[route?.source]?.name?.lowercase() ?: unknown
            val destination = byId[route?.destination]?.name?.lowercase() ?: unknown
            val bank = row.bank.lowercase().ifBlank { stringResource(R.string.spending_source_missing) }
            val merchant = row.merchant.lowercase().takeUnless { it.isBlank() || it == bank || suspiciousMerchant(row.merchant) }
                ?: stringResource(R.string.spending_unknown_merchant)
            val title = when {
                route?.transfer == true -> stringResource(R.string.move_route, source, destination)
                incoming && route.confirmed -> stringResource(R.string.move_route, stringResource(R.string.move_incoming), destination)
                route?.confirmed == true -> stringResource(R.string.move_route, source, merchant)
                incoming -> bank
                else -> merchant
            }
            val label = when {
                route?.transfer == true -> R.string.move_internal
                incoming -> R.string.move_incoming
                route?.confirmed == true -> R.string.move_payment
                match != null -> R.string.move_possible
                else -> R.string.move_outgoing
            }
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable {
                expanded = if (expanded == row.id) null else row.id
            }.padding(vertical = MeenaSpacing.s), verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
                Row(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                    Text(title, Modifier.weight(1f), color = MeenaTextWhite, style = MaterialTheme.typography.bodyLarge)
                    Text(movementAmount(row), color = MeenaTextWhite, style = MaterialTheme.typography.titleMedium)
                }
                Text(stringResource(label), color = MaterialTheme.colorScheme.primary)
                Text(stringResource(R.string.settings_status_pair, bank, recordedAt(row)),
                    color = MeenaTextMuted, style = MaterialTheme.typography.bodySmall)
            }
            if (expanded == row.id) {
                when {
                    route?.confirmed == true -> MoveAction(R.string.move_undo) { onUndo(row) }
                    row.review != null -> Text(stringResource(R.string.move_review_first), color = MeenaTextMuted)
                    accounts.isEmpty() -> Text(stringResource(R.string.move_create), color = MeenaTextMuted)
                    else -> RouteEditor(row, accounts, match, onRoute)
                }
            }
        }
    }
}

@Composable
private fun movementAmount(row: SpendingTransaction, currency: String? = row.movement?.currency): String {
    val unit = if (currency == "MYR") "rm" else currency?.lowercase()
    return if (unit == null) spendingValue(row.amount) else stringResource(R.string.finance_amount, unit, spendingValue(row.amount))
}

@Composable
private fun RouteEditor(row: SpendingTransaction, accounts: List<MoneyAccount>, match: SpendingTransaction?,
    onRoute: (SpendingTransaction, String?, String?, String?) -> Unit) {
    val route = row.movement
    val eligible = accounts.filter { route == null || it.currency == route.currency }
    val incoming = route?.incoming == true
    var pairing by remember(row, match) { mutableStateOf(match != null) }
    var transfer by remember(row, match) { mutableStateOf(match != null) }
    var first by remember(row, match, accounts) { mutableStateOf(eligible.find { it.id == route?.linkedId }) }
    var second by remember(row, match) { mutableStateOf(eligible.find { it.id == match?.movement?.linkedId }) }
    var confirm by remember(row, match) { mutableStateOf(false) }
    val destinations = eligible.filter { it.id != first?.id && it.currency == first?.currency }
    if (eligible.isEmpty()) {
        Text(stringResource(R.string.move_currency_missing), color = MeenaTextMuted)
        return
    }
    if (route == null) Text(stringResource(R.string.move_legacy), color = MeenaTextMuted)
    if (pairing && match != null) {
        Text(stringResource(R.string.move_receipt, match.bank.lowercase(), recordedAt(match)), color = MeenaTextMuted)
        Text(stringResource(R.string.move_route, first?.name.orEmpty().lowercase(), second?.name.orEmpty().lowercase()),
            style = MaterialTheme.typography.titleLarge, color = MeenaTextWhite)
        MoveAction(R.string.move_different) { pairing = false; transfer = false; second = null }
    } else {
        AccountChoice(if (incoming) R.string.move_to else R.string.move_from, eligible, first) {
            first = it
            second = null
            transfer = false
        }
        if (!incoming && destinations.isNotEmpty()) {
            MoveAction(if (transfer) R.string.move_switch_payment else R.string.move_manual_transfer) {
                transfer = !transfer
                second = null
            }
            if (transfer) AccountChoice(R.string.move_to, destinations, second) { second = it }
        }
    }
    val selected = first ?: return
    if (!transfer) {
        MoveAction(R.string.move_assign) {
            if (incoming) onRoute(row, null, selected.id, null) else onRoute(row, selected.id, null, null)
        }
        return
    }
    val to = second ?: return
    MoveAction(R.string.move_confirm) { confirm = true }
    if (confirm) MetroDialog(
        title = stringResource(R.string.move_confirm),
        message = stringResource(if (pairing) R.string.move_pair_question else R.string.move_question,
            movementAmount(row, selected.currency), selected.name.lowercase(), to.name.lowercase()),
        confirmText = stringResource(R.string.action_yes), dismissText = stringResource(R.string.action_no),
        onDismiss = { confirm = false },
        onConfirm = { confirm = false; onRoute(row, selected.id, to.id, if (pairing) match?.id else null) }
    )
}

@Composable
private fun AccountChoice(label: Int, choices: List<MoneyAccount>, selected: MoneyAccount?, choose: (MoneyAccount) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val title = stringResource(label)
    val items = choices.map { MetroPickerItem(it.id, it.name.lowercase(), it.currency.lowercase()) }
    MetroListPickerRow(title, selected?.name ?: stringResource(R.string.move_choose), { picking = true },
        description = selected?.currency?.lowercase())
    if (picking) MetroListPicker(title, items, selected?.id.orEmpty(),
        onSelect = { id -> choices.firstOrNull { it.id == id }?.let(choose) }, onDismiss = { picking = false })
}

@Composable
private fun MoveAction(label: Int, action: () -> Unit) {
    Text(stringResource(label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable(onClick = action).padding(vertical = MeenaSpacing.m))
}
