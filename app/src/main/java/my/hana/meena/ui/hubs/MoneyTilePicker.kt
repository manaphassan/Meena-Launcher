package my.hana.meena.ui.hubs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import my.hana.meena.R
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.theme.MeenaBlack
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroListPickerRow
import my.hana.meena.ui.components.MetroPickerItem
import my.hana.meena.ui.settings.MetroSubPageHeader

@Composable
internal fun MoneyTilePicker(
    pins: Map<String, String>,
    accounts: List<MoneyAccount>?,
    spendingEnabled: Boolean,
    onSave: (Map<String, String>) -> Unit,
    onBack: () -> Unit,
    onRetryAccounts: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val sizes = listOf(
        MetroPickerItem("off", stringResource(R.string.settings_widget_off)),
        MetroPickerItem("small", stringResource(R.string.money_tiles_small)),
        MetroPickerItem("medium", stringResource(R.string.money_tiles_medium)),
        MetroPickerItem("wide", stringResource(R.string.money_tiles_wide))
    )
    val rows = linkedMapOf(
        "available" to stringResource(if (spendingEnabled) R.string.accounts_total else R.string.balance_snapshots),
        "spending" to stringResource(R.string.widget_name_spending),
        "budget" to stringResource(R.string.spending_budget),
        "review" to stringResource(R.string.money_tiles_review)
    )
    var draft by remember(pins) {
        mutableStateOf(my.hana.meena.data.model.validMoneyPins(pins))
    }
    var editing by remember(pins) { mutableStateOf<String?>(null) }
    if (accounts != null) {
        accounts.filter { it.id.isNotBlank() }.forEach { rows.putIfAbsent("account:${it.id}", it.name.lowercase()) }
        val missing = draft.keys.filterNot { it in rows }
        missing.forEachIndexed { index, key ->
            rows[key] = if (missing.size == 1) stringResource(R.string.money_tiles_missing)
                else stringResource(R.string.money_tiles_missing_number, index + 1)
        }
    }

    Column(Modifier.fillMaxSize().background(MeenaBlack).padding(MeenaSpacing.l)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
            MetroSubPageHeader(stringResource(R.string.settings_page_money), stringResource(R.string.money_tiles_title), onBack)
            if (!spendingEnabled) {
                Text(stringResource(R.string.money_tiles_tracking_off), style = MaterialTheme.typography.bodyMedium, color = MeenaTextMuted)
            }
            rows.forEach { (key, label) ->
                val current = sizes.first { it.key == (draft[key] ?: "off") }
                MetroListPickerRow(label, current.title, onClick = { editing = key })
            }
            if (accounts == null) {
                if (onRetryAccounts != null) AccountAction(R.string.accounts_load_error, action = onRetryAccounts)
                else Text(stringResource(R.string.accounts_load), color = MeenaTextMuted)
            }
        }
        Row(Modifier.fillMaxWidth()) {
            AccountAction(R.string.action_save, Modifier.weight(1f)) { onSave(draft) }
            AccountAction(R.string.action_cancel, Modifier.weight(1f), action = onBack)
        }
    }
    editing?.let { key ->
        MetroListPicker(
            title = stringResource(R.string.money_tiles_size),
            items = sizes,
            selectedKey = draft[key] ?: "off",
            onSelect = { size -> draft = if (size == "off") draft - key else draft + (key to size) },
            onDismiss = { editing = null }
        )
    }
}
