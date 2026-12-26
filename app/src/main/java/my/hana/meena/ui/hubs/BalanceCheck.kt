package my.hana.meena.ui.hubs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import java.math.BigDecimal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import my.hana.meena.R
import my.hana.meena.data.finance.*
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.MetroDialog

@Composable
internal fun BalanceCheck(
    balance: AccountBalance,
    store: MoneyAccountStore,
    tracking: Boolean,
    onClose: () -> Unit,
    onSaved: () -> Unit
) {
    val account = balance.account
    val code = account.currency
    val credit = account.kind == AccountKind.CREDIT
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    val minor = parseOpeningMinor(input.trim(), code)?.takeIf { !credit || it >= 0 }
    val scale = balance.amount.scale()

    fun write(action: () -> Boolean) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { action() }
            busy = false
            if (ok) onSaved() else error = R.string.accounts_write_error
        }
    }

    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn
    )) {
        LazyColumn(Modifier.fillMaxSize().background(MeenaBlack).imePadding(),
            contentPadding = PaddingValues(MeenaSpacing.l), verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            item {
                Text(account.name.lowercase(), style = MaterialTheme.typography.headlineLarge, color = MeenaTextWhite)
                Text(stringResource(R.string.accounts_entered, balanceDate(balance.asOf)), color = MeenaTextMuted)
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
                    BalanceLine(R.string.balance_baseline, code, balance.baseline)
                    if (tracking) {
                        BalanceLine(R.string.move_incoming, code, balance.incoming)
                        BalanceLine(R.string.balance_payments, code, balance.payments)
                        BalanceLine(R.string.balance_transfers_in, code, balance.transfersIn)
                        BalanceLine(R.string.balance_transfers_out, code, balance.transfersOut)
                        val label = when {
                            !credit -> R.string.balance_estimate
                            balance.amount.signum() < 0 -> R.string.balance_card_credit
                            else -> R.string.balance_estimate_owed
                        }
                        BalanceLine(label, code, if (credit) balance.amount.abs() else balance.amount)
                        if (credit) Text(stringResource(R.string.balance_card_help), color = MeenaTextMuted)
                        if (balance.pending > 0) Text(stringResource(R.string.balance_pending_help), color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item {
                Text(stringResource(R.string.balance_confirm_help), color = MeenaTextMuted)
                AccountField(if (credit) R.string.balance_actual_owed else R.string.balance_actual, input, busy, numeric = true) {
                    if (it.length <= 24) { input = it; error = null }
                }
                if (minor != null) BalanceLine(R.string.balance_difference, code, BigDecimal.valueOf(minor, scale) - balance.amount)
                error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                    AccountAction(R.string.action_save, Modifier.weight(1f), !busy) {
                        if (minor == null) error = R.string.accounts_invalid_amount
                        else {
                            val entry = BalanceConfirmation(System.currentTimeMillis(), minor, balance.amount.toPlainString())
                            write { store.confirm(account, entry) }
                        }
                    }
                    AccountAction(R.string.action_cancel, Modifier.weight(1f), !busy, onClose)
                }
            }
            if (account.confirmations.any { !it.undone }) {
                item { AccountAction(R.string.balance_undo, enabled = !busy) { undo = true } }
            }
            item { Text(stringResource(R.string.balance_history), style = MaterialTheme.typography.headlineMedium, color = MeenaTextWhite) }
            items(account.confirmations.asReversed(), key = { it.at }) { entry ->
                Column {
                    Text(balanceDate(entry.at), color = MeenaTextMuted)
                    Text(accountAmount(code, BigDecimal.valueOf(entry.amountMinor, scale)), color = MeenaTextWhite)
                    Text(stringResource(R.string.balance_prior, accountAmount(code, entry.priorEstimate.toBigDecimal())), color = MeenaTextMuted)
                    if (entry.undone) Text(stringResource(R.string.balance_undone), color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Text(balanceDate(account.confirmedAt), color = MeenaTextMuted)
                BalanceLine(R.string.accounts_opening, code, BigDecimal.valueOf(account.openingMinor, scale))
            }
        }
        if (undo) MetroDialog(
            title = stringResource(R.string.balance_undo), message = stringResource(R.string.balance_undo_question),
            confirmText = stringResource(R.string.action_yes), dismissText = stringResource(R.string.action_no),
            onDismiss = { undo = false }, onConfirm = { undo = false; write { store.undoConfirmation(account) } }
        )
    }
}

@Composable
private fun BalanceLine(label: Int, currency: String, amount: BigDecimal) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
        Text(stringResource(label), Modifier.weight(1f), color = MeenaTextMuted, style = MaterialTheme.typography.bodyMedium)
        Text(accountAmount(currency, amount), color = MeenaTextWhite, style = MaterialTheme.typography.bodyLarge)
    }
}
