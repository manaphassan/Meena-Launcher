package my.hana.meena.ui.hubs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import my.hana.meena.ui.components.metroPressEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import my.hana.meena.ui.components.metroClickable
import my.hana.meena.ui.components.metroFeatherIn
import my.hana.meena.ui.components.sensitive
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import my.hana.meena.data.preferences.MAX_SPENDING_BYTES
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import my.hana.meena.R
import my.hana.meena.data.finance.ExchangeRateRepository
import my.hana.meena.data.finance.FinanceHolding
import my.hana.meena.data.finance.FinanceRepository
import my.hana.meena.data.finance.unheldWatchlist
import my.hana.meena.data.finance.KijangEmas
import my.hana.meena.data.finance.KijangEmasData
import my.hana.meena.data.finance.KijangEmasRepository
import my.hana.meena.data.finance.MarketQuote
import my.hana.meena.data.finance.Markets
import my.hana.meena.data.finance.MarketsData
import my.hana.meena.data.finance.MarketsRepository
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.system.PrivacyVeil
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.data.system.SpendingRepository
import my.hana.meena.data.system.SpendingSummary
import my.hana.meena.theme.MeenaProfitGreen
import my.hana.meena.theme.MeenaTextMuted
import my.hana.meena.theme.MeenaTextSecondary
import my.hana.meena.theme.MeenaTextWhite
import my.hana.meena.ui.components.CollapsibleWidget
import my.hana.meena.ui.components.MetroButton
import my.hana.meena.ui.components.MetroDialog
import my.hana.meena.ui.widgets.WidgetState
import my.hana.meena.ui.widgets.updatedAgoText

/**
 * Authentic Meena UI Money & Finance Hub.
 * Design language: Clean, light, open, fast (inspired by Windows Phone Metro UI & AIO Launcher).
 * Rules:
 * - 100% lowercase text, no ALL CAPS, no emojis.
 * - Zero cards, zero borders, zero boxes, zero elevation.
 * - Hierarchy comes strictly from type scale and generous 24dp margins.
 * - Real live sources: Frankfurter ECB exchange rates, Google Sheets bridge, bank SMS spending.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FinanceHub(
    settings: MeenaUserSettings,
    listState: LazyListState,
    onOpenSettings: () -> Unit = {},
    onToggleWidgetCollapse: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val spendingEdits = rememberCoroutineScope()
    val writeFailed = stringResource(R.string.spending_write_failed)
    val removed = stringResource(R.string.spending_deleted)
    fun editSpending(success: String? = null, write: () -> Boolean) {
        spendingEdits.launch {
            val saved = withContext(Dispatchers.IO) { write() }
            val message = if (saved) success else writeFailed
            if (message != null) my.hana.meena.ui.components.MetroMessage.show(message)
        }
    }
    var localShowAmounts by remember(settings.showFinanceAmounts) { mutableStateOf(settings.showFinanceAmounts) }
    val veiled by PrivacyVeil.hidden.collectAsState()
    val showAmounts = localShowAmounts && !veiled
    val amountAction: @Composable () -> Unit = {
        if (!veiled) {
            MetroButton(
                onClick = { localShowAmounts = !localShowAmounts },
                containerColor = androidx.compose.ui.graphics.Color.Transparent
            ) {
                Text(
                    text = stringResource(if (showAmounts) R.string.finance_hide_amounts else R.string.finance_show_amounts),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MeenaTextWhite
                )
            }
        }
    }
    var holdingToDelete by remember { mutableStateOf<FinanceHolding?>(null) }
    var showResetPortfolioDialog by remember { mutableStateOf(false) }
    var isSpendingDetailOpen by remember { mutableStateOf(false) }

    // Initialize repositories on entry
    LaunchedEffect(Unit) {
        FinanceRepository.baseCurrency = settings.currencyCode
        withContext(Dispatchers.IO) { FinanceRepository.initialize(context) }
    }
    LaunchedEffect(settings.rateCurrencies, settings.currencyCode) {
        ExchangeRateRepository.initialize(context, settings.rateCurrencies, settings.currencyCode)
    }
    LaunchedEffect(settings.marketTickers) {
        MarketsRepository.initialize(context, settings.marketTickers, settings.currencyCode)
        // Names for tickers beyond the four built-in ones come from the saved ticker list.
        if (!Markets.DEFAULT_TICKERS.containsAll(settings.marketTickers)) {
            my.hana.meena.data.finance.TickerCatalogueRepository.load(context, settings.currencyCode)
        }
    }

    LaunchedEffect(settings) {
        val isSpendingEnabled = settings.widgetConfigs["widget-spending-summary"]?.isEnabled == true
        SpendingRepository.isOptedIn = isSpendingEnabled
        SpendingRepository.load(context)
        SpendingRepository.loadBudgets(context)
    }

    val financeState by FinanceRepository.state.collectAsState()
    val exchangeRateState by ExchangeRateRepository.state.collectAsState()
    val marketsState by MarketsRepository.state.collectAsState()
    val spendingState by SpendingRepository.state.collectAsState()

    val liveTransactions = (spendingState as? WidgetState.Ready)?.data ?: emptyList()
    val totalSpentToday = remember(liveTransactions) {
        val todayStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        liveTransactions.filter { it.timestamp >= todayStart }.sumOf { it.amount }
    }
    val monthSummary = remember(liveTransactions) {
        SpendingRepository.monthSummary(SpendingRepository.thisMonthKey())
    }
    val recentMonths = remember(liveTransactions) {
        SpendingRepository.recentMonths(6)
    }

    val financeWidgets = settings.widgetConfigs.entries
        .filter { (it.value.hubId == "money" || it.value.hubId == "finance") && it.value.isEnabled }
        .sortedBy { it.value.position }

    if (showResetPortfolioDialog) {
        MetroDialog(
            title = stringResource(R.string.dialog_reset_portfolio_title),
            message = stringResource(R.string.dialog_reset_portfolio_question),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                spendingEdits.launch(Dispatchers.IO) { FinanceRepository.resetPortfolioStorage(context) }
                showResetPortfolioDialog = false
            },
            onDismiss = { showResetPortfolioDialog = false }
        )
    }

    val financeSaveFailed = stringResource(R.string.finance_save_failed)
    if (holdingToDelete != null) {
        val holding = holdingToDelete!!
        MetroDialog(
            title = stringResource(R.string.finance_delete_title),
            message = stringResource(R.string.finance_delete_question, holding.symbol.lowercase()),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                spendingEdits.launch {
                    val saved = withContext(Dispatchers.IO) { FinanceRepository.removeHolding(context, holding.id) }
                    if (!saved) my.hana.meena.ui.components.MetroMessage.show(financeSaveFailed)
                }
                holdingToDelete = null
            },
            onDismiss = { holdingToDelete = null }
        )
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)
    ) {
        item {
            Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
            if (!isSpendingDetailOpen && financeWidgets.any { it.key == "widget-finance-charts" || it.key == "widget-spending-summary" }) {
                amountAction()
            }
        }

        items(financeWidgets.size, key = { financeWidgets[it].key }) { index ->
            val (widgetId, _) = financeWidgets[index]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .metroFeatherIn(index = index, reducedMotion = settings.reducedMotion)
            ) {
                when (widgetId) {
                    "widget-markets" -> {
                        CollapsibleWidget(
                            title = stringResource(R.string.widget_name_markets),
                            isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                            onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                            collapsedSummary = {
                                val ready = marketsState as? WidgetState.Ready
                                if (ready != null) {
                                    Text(
                                        text = "${settings.marketTickers.size} tickers",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                }
                            }
                        ) {
                            MarketsSection(
                                state = marketsState,
                                tickers = settings.marketTickers,
                                currencySymbol = settings.currencySymbol,
                                maxItems = settings.widgetLines,
                                onRefresh = { MarketsRepository.refresh(context, force = true, baseCurrency = settings.currencyCode) },
                                onOpenSettings = onOpenSettings,
                                showTitle = false
                            )
                        }
                    }

                    "widget-finance-charts" -> {
                        CollapsibleWidget(
                            title = stringResource(R.string.widget_name_portfolio),
                            isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                            onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                            collapsedSummary = {
                                val ready = financeState as? WidgetState.Ready
                                if (ready != null) {
                                    Text(
                                        modifier = Modifier.sensitive(),
                                        text = "${ready.data.holdings.size} items",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                }
                            }
                        ) {
                            PortfolioSection(
                                state = financeState,
                                showAmounts = showAmounts,
                                currencySymbol = settings.currencySymbol,
                                onDeleteHolding = { holding -> holdingToDelete = holding },
                                onOpenSettings = onOpenSettings,
                                errorHint = if (FinanceRepository.isStorageLocked) stringResource(R.string.finance_unlock_failed_hint) else "tap to retry",
                                onRefresh = {
                                    if (FinanceRepository.isStorageLocked) {
                                        showResetPortfolioDialog = true
                                    } else {
                                        FinanceRepository.refreshPrices(context)
                                    }
                                },
                                showTitle = false
                            )
                        }
                    }

                    "widget-exchange-rates" -> {
                        CollapsibleWidget(
                            title = stringResource(R.string.rates_title),
                            isCollapsed = settings.widgetConfigs[widgetId]?.isCollapsed ?: false,
                            onToggleCollapse = { onToggleWidgetCollapse(widgetId, it) },
                            collapsedSummary = {
                                val ready = exchangeRateState as? WidgetState.Ready
                                if (ready != null) {
                                    Text(
                                        text = "${settings.rateCurrencies.size} currencies",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                }
                            }
                        ) {
                            ExchangeRatesSection(
                                state = exchangeRateState,
                                currencySymbol = settings.currencySymbol,
                                maxRows = settings.widgetLines,
                                onRefresh = { ExchangeRateRepository.refresh(context, force = true, baseCurrency = settings.currencyCode) },
                                onOpenSettings = onOpenSettings,
                                showTitle = false
                            )
                        }
                    }

                    "widget-spending-summary" -> {
                        SpendingSection(
                            showAmounts = showAmounts,
                            state = spendingState,
                            currencySymbol = settings.currencySymbol,
                            transactions = liveTransactions,
                            totalSpentToday = totalSpentToday,
                            monthSummary = monthSummary,
                            recentMonths = recentMonths,
                            maxItems = settings.widgetLines,
                            onOpenSettings = onOpenSettings,
                            onOpenDetail = { isSpendingDetailOpen = true }
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(80.dp)) }
    }

    val savedFile = stringResource(R.string.spending_file_saved)
    val fileFailed = stringResource(R.string.spending_file_failed)
    var parts by remember { mutableStateOf<Iterator<String>?>(null) }
    var partNumber by remember { mutableIntStateOf(0) }
    fun saveFile(uri: android.net.Uri?, json: Boolean) {
        if (uri == null) {
            if (partNumber > 1) my.hana.meena.ui.components.MetroMessage.show(fileFailed)
            parts = null
            partNumber = 0
            return
        }
        val pending = parts
        spendingEdits.launch {
            try {
                val more = withContext(Dispatchers.IO) {
                    val content = if (json) checkNotNull(pending).next() else SpendingRepository.exportCsv()
                    checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(content) }
                    json && pending?.hasNext() == true
                }
                if (more) {
                    partNumber++
                    return@launch
                }
                my.hana.meena.ui.components.MetroMessage.show(savedFile)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                my.hana.meena.ui.components.MetroMessage.show(fileFailed)
            }
            parts = null
            partNumber = 0
        }
    }
    val saveJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        saveFile(it, json = true)
    }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        saveFile(it, json = false)
    }
    LaunchedEffect(partNumber) {
        if (partNumber > 0) try {
            saveJson.launch("meena-spending-$partNumber.json")
        } catch (_: android.content.ActivityNotFoundException) {
            parts = null
            partNumber = 0
            my.hana.meena.ui.components.MetroMessage.show(fileFailed)
        }
    }

    // Spending detail sub-page overlay
    if (isSpendingDetailOpen) {
        SpendingDetailPage(
            showAmounts = showAmounts,
            amountAction = amountAction,
            currencySymbol = settings.currencySymbol,
            allTransactions = liveTransactions,
            onBack = { isSpendingDetailOpen = false },
            onExportJson = {
                if (parts == null) {
                    parts = SpendingRepository.jsonParts(MAX_SPENDING_BYTES).iterator()
                    partNumber = 1
                }
            },
            onExportCsv = {
                if (parts == null) try {
                    saveCsv.launch("meena-spending.csv")
                } catch (_: android.content.ActivityNotFoundException) {
                    my.hana.meena.ui.components.MetroMessage.show(fileFailed)
                }
            },
            onDeleteTransaction = { txId ->
                editSpending(removed) { SpendingRepository.deleteTransaction(context, txId) }
            },
            onRecategorise = { txId, newCat ->
                editSpending { SpendingRepository.recategorise(context, txId, newCat) }
            },
            onSetBudget = { category, limit ->
                editSpending { SpendingRepository.setBudget(context, category, limit) }
            }
        )
    }
}

/**
 * Portfolio and Watchlist Section.
 * Strictly free-tier, Google Sheets bridge or local holdings.
 * Follows Meena UI: no cards, no borders, clean type hierarchy.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PortfolioSection(
    state: WidgetState<my.hana.meena.data.finance.FinanceData>,
    showAmounts: Boolean,
    currencySymbol: String,

    onDeleteHolding: (FinanceHolding) -> Unit,
    onOpenSettings: () -> Unit,
    errorHint: String,
    onRefresh: () -> Unit,
    showTitle: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
        if (showTitle) SectionTitle(stringResource(R.string.widget_name_portfolio))

        when (state) {
            is WidgetState.NeedsSetup -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onOpenSettings() }
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                    verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                ) {
                    Text(
                        text = stringResource(R.string.state_needs_setup),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeenaTextWhite
                    )
                    Text(
                        text = stringResource(R.string.finance_portfolio_setup),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                }
            }

            is WidgetState.Loading -> {
                Text(
                    text = stringResource(R.string.finance_portfolio_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }

            is WidgetState.Ready, is WidgetState.Stale -> {
                val data = if (state is WidgetState.Ready) state.data else (state as WidgetState.Stale).data
                val totals = my.hana.meena.data.finance.portfolioTotals(data.holdings)
                val totalChange = totals.change
                val changePct = totals.changePercent
                val isProfit = (totalChange ?: 0.0) >= 0

                val context = LocalContext.current
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
                    ) {
                        Text(
                            text = when {
                                !showAmounts -> stringResource(R.string.finance_amount_hidden, currencySymbol)
                                // No price yet (sheet not loaded): say so instead of showing rm 0.00.
                                !totals.anyPriced && data.holdings.isNotEmpty() -> stringResource(R.string.finance_amount, currencySymbol, stringResource(R.string.finance_no_price))
                                else -> stringResource(R.string.finance_amount, currencySymbol, "%,.2f".format(totals.value))
                            },
                            style = MaterialTheme.typography.headlineLarge,
                            color = MeenaTextWhite,
                            modifier = Modifier.weight(1f).alignByBaseline()
                        )
                        if (showAmounts && totalChange != null && changePct != null) {
                            Text(
                                text = stringResource(R.string.finance_change, signedAmount(totalChange, currencySymbol), signedPercent(changePct)),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isProfit) MeenaProfitGreen else MaterialTheme.colorScheme.error,
                                modifier = Modifier.alignByBaseline()
                            )
                        }
                    }

                    // One line says where every price comes from: "prices you entered · coins 18 nov via frankfurter".
                    val syncedAt = data.sheetSyncedAt
                    val coins = data.coins
                    val coinIds = coins?.holdingIds.orEmpty()
                    val otherText = if (data.sheetConnected || coinIds.isEmpty() || data.holdings.any { it.id !in coinIds }) {
                        when {
                            !data.sheetConnected && !totals.anyPriced && data.holdings.isNotEmpty() -> stringResource(R.string.finance_needs_prices)
                            !data.sheetConnected -> stringResource(R.string.finance_source_local)
                            syncedAt == null -> stringResource(R.string.finance_sheet_not_loaded)
                            state is WidgetState.Stale -> stringResource(R.string.finance_source_sheet_saved, updatedAgoText(syncedAt))
                            else -> stringResource(R.string.finance_source_sheet, updatedAgoText(syncedAt))
                        }
                    } else null
                    val coinText = coins?.takeIf { !it.failed }?.let { c ->
                        val day = c.date?.let { KijangEmas.dayLabel(it) }.orEmpty()
                        if (day.isEmpty()) stringResource(R.string.finance_coins_loading)
                        else stringResource(R.string.finance_coins_source, day)
                    }
                    val sourceText = when {
                        otherText != null && coinText != null -> stringResource(R.string.settings_status_pair, otherText, coinText)
                        else -> otherText ?: coinText.orEmpty()
                    }
                    if (sourceText.isNotEmpty()) {
                        Text(
                            text = sourceText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MeenaTextMuted
                        )
                    }
                }

                data.coins?.takeIf { it.failed || it.missing.isNotEmpty() }?.let { coins ->
                    CoinProblemLine(coins = coins, onRefresh = onRefresh)
                }

                // Holdings, grouped by account when there is more than one ("luno", "malacca securities cds").
                if (data.holdings.isNotEmpty()) {
                    val groups = data.holdings.groupBy { it.groupName.trim().lowercase() }
                    Column(modifier = Modifier.sensitive()) {
                        groups.entries.forEachIndexed { index, (groupName, holdings) ->
                            if (groups.size > 1) {
                                val subtotal = my.hana.meena.data.finance.portfolioTotals(holdings)
                                GroupLabel(
                                    text = groupName,
                                    value = when {
                                        !showAmounts -> stringResource(R.string.finance_amount_hidden, currencySymbol)
                                        !subtotal.anyPriced -> null
                                        else -> stringResource(R.string.finance_amount, currencySymbol, "%,.2f".format(subtotal.value))
                                    },
                                    first = index == 0
                                )
                            }
                            holdings.forEach { holding ->
                                HoldingRow(
                                    holding = holding,
                                    showAmounts = showAmounts,
                                    currencySymbol = currencySymbol,
                                    onClick = {
                                        // Coins have no quote page to open; a tap loads fresh prices.
                                        if (holding.id in data.coins?.holdingIds.orEmpty()) {
                                            onRefresh()
                                        } else {
                                            val sheetRow = data.watchlist.firstOrNull {
                                                my.hana.meena.data.finance.plainTicker(it.symbol) == my.hana.meena.data.finance.plainTicker(holding.symbol)
                                            }
                                            FinanceRepository.openQuoteUrl(context, my.hana.meena.data.finance.googleQuoteUrl(sheetRow?.symbol ?: holding.symbol))
                                        }
                                    },
                                    onLongClick = { onDeleteHolding(holding) }
                                )
                            }
                        }
                    }
                }

                // Watchlist Items: sheet rows you don't own. Owned ones already show above as holdings.
                val watchlist = data.unheldWatchlist()
                if (watchlist.isNotEmpty()) {
                    GroupLabel(text = stringResource(R.string.finance_watchlist_title), first = data.holdings.isEmpty())
                    Column {
                        watchlist.forEach { item ->
                            val isBull = (item.changePercent ?: 0.0) >= 0
                            val hasPrice = item.price > 0.0
                            val ticker = item.tickerDisplay.lowercase()
                            val name = item.name.lowercase().takeIf { item.name.isNotBlank() && item.name != item.symbol }
                            val muted = MeenaTextMuted
                            // AIO's one-line quote: "ticker name   price  change", or a dash when the sheet has no price.
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .metroClickable {
                                        FinanceRepository.openQuote(context, item)
                                    },
                                horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = androidx.compose.ui.text.buildAnnotatedString {
                                        append(ticker)
                                        if (name != null) {
                                            pushStyle(androidx.compose.ui.text.SpanStyle(color = muted))
                                            append("  ")
                                            append(name)
                                            pop()
                                        }
                                    },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MeenaTextWhite,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (hasPrice) {
                                    Text(
                                        text = "%.2f".format(item.price),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MeenaTextWhite
                                    )
                                    item.changePercent?.let { percent ->
                                        Text(
                                            text = signedPercent(percent),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isBull) MeenaProfitGreen else MaterialTheme.colorScheme.error
                                        )
                                    }
                                } else {
                                    Text(
                                        text = stringResource(R.string.finance_no_price),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MeenaTextMuted
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is WidgetState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onRefresh() }
                ) {
                    Text(
                        text = state.message.lowercase(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = errorHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextMuted
                    )
                }
            }

            is WidgetState.Empty -> {
                Text(
                    text = stringResource(R.string.finance_portfolio_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
        }
    }
}

/**
 * Exchange Rates Section backed by Frankfurter ECB reference rates.
 * Follows Meena UI: no cards, no borders, clean type hierarchy.
 */
@Composable
private fun ExchangeRatesSection(
    state: WidgetState<my.hana.meena.data.finance.ExchangeRatesData>,
    currencySymbol: String,
    maxRows: Int,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    showTitle: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
        if (showTitle) SectionTitle(stringResource(R.string.rates_title))

        when (state) {
            is WidgetState.NeedsSetup -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onOpenSettings() }
                ) {
                    Text(
                        text = stringResource(R.string.state_needs_setup),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeenaTextWhite
                    )
                    Text(
                        text = stringResource(R.string.rates_setup),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                }
            }

            is WidgetState.Loading -> {
                Text(
                    text = stringResource(R.string.rates_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }

            is WidgetState.Ready, is WidgetState.Stale -> {
                val data = if (state is WidgetState.Ready) state.data else (state as WidgetState.Stale).data
                val isStale = state is WidgetState.Stale
                val updatedAt = if (state is WidgetState.Ready) state.updatedAt else (state as WidgetState.Stale).updatedAt

                Text(
                    text = if (isStale) {
                        stringResource(R.string.rates_source_saved, updatedAgoText(updatedAt))
                    } else {
                        stringResource(R.string.rates_source_live, updatedAgoText(updatedAt))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextMuted
                )

                // A table, aligned in three columns with no lines: "1 usd   rm 4.09   +0.1%".
                // Small currencies are quoted per 100 or 10,000 so every price reads at two decimals.
                var expanded by remember { mutableStateOf(false) }
                val shown = if (expanded) data.rates else data.rates.take(maxRows)
                RateTableRow(
                    currency = stringResource(R.string.rates_col_currency),
                    price = stringResource(R.string.rates_col_ringgit, currencySymbol),
                    change = stringResource(R.string.rates_col_change),
                    changeValue = null,
                    isHeader = true
                )
                shown.forEach { item ->
                    val unit = Markets.unitFor(item.rateToBase)
                    RateTableRow(
                        currency = stringResource(R.string.rates_unit, java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(unit), item.currency.lowercase()),
                        price = stringResource(R.string.finance_amount, currencySymbol, "%,.2f".format(java.util.Locale.US, item.rateToBase * unit)),
                        change = item.changePercent?.let { signedPercent(it, decimals = 2) } ?: stringResource(R.string.finance_no_price),
                        changeValue = item.changePercent,
                        isHeader = false,
                        onClick = onRefresh
                    )
                }
                if (data.rates.size > maxRows) {
                    ShowMoreRow(hidden = data.rates.size - maxRows, expanded = expanded) { expanded = !expanded }
                }
            }

            is WidgetState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onRefresh() }
                ) {
                    Text(
                        text = state.message.lowercase(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.tap_to_retry),
                        style = MaterialTheme.typography.labelSmall,
                        color = MeenaTextMuted
                    )
                }
            }

            is WidgetState.Empty -> {
                Text(
                    text = stringResource(R.string.rates_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
        }
    }
}

/**
 * Spending section: monthly total with category breakdown bars, recent transactions,
 * and a 6-month trend. All data from bank notification parsing, encrypted on device.
 */
@Composable
private fun SpendingSection(
    showAmounts: Boolean,
    state: WidgetState<List<my.hana.meena.data.system.SpendingTransaction>>,
    currencySymbol: String,
    transactions: List<my.hana.meena.data.system.SpendingTransaction>,
    totalSpentToday: Double,
    monthSummary: my.hana.meena.data.system.SpendingMonth,
    recentMonths: List<my.hana.meena.data.system.SpendingMonth>,
    maxItems: Int,
    onOpenSettings: () -> Unit,
    onOpenDetail: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .metroClickable(onClick = onOpenDetail),
            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
        ) {
            SectionTitle(stringResource(R.string.widget_name_spending), Modifier.weight(1f).alignByBaseline())
            if (showAmounts && totalSpentToday > 0 && state is WidgetState.Ready) {
                Text(
                    text = stringResource(R.string.spending_today, currencySymbol, "%.2f".format(totalSpentToday)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MeenaTextWhite,
                    modifier = Modifier.alignByBaseline()
                )
            }
        }

        when {
            state is WidgetState.NeedsSetup -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onOpenSettings() },
                    verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                ) {
                    Text(
                        text = stringResource(R.string.spending_turn_on),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeenaTextWhite
                    )
                    Text(
                        text = stringResource(R.string.spending_opt_in),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                }
            }
            transactions.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onOpenSettings() },
                    verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                ) {
                    Text(
                        text = stringResource(R.string.spending_quiet),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeenaTextWhite
                    )
                    Text(
                        text = stringResource(R.string.spending_quiet_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MeenaTextMuted
                    )
                }
            }
            !showAmounts -> {
                Text(
                    text = stringResource(R.string.finance_amount_hidden, currencySymbol),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MeenaTextWhite
                )
            }
            else -> {
                // Monthly total
                if (monthSummary.total > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                        Text(
                            text = stringResource(R.string.spending_month_total, currencySymbol, "%.2f".format(monthSummary.total)),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MeenaTextWhite
                        )
                        val change = my.hana.meena.data.system.SpendingRepository.thisMonthVsLast()
                        if (change != 0.0) {
                            Text(
                                text = stringResource(
                                    if (change > 0) R.string.spending_up_vs_last else R.string.spending_down_vs_last,
                                    "%.0f".format(kotlin.math.abs(change))
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (change > 0) MaterialTheme.colorScheme.error else MeenaProfitGreen
                            )
                        }
                    }
                }

                // Inline 6-month mini trend chart
                val trendMonths = recentMonths.filter { it.total > 0 }
                if (trendMonths.size >= 2) {
                    val trendAccent = MaterialTheme.colorScheme.primary
                    val trendMax = trendMonths.maxOf { it.total }
                    val thisKey = my.hana.meena.data.system.SpendingRepository.thisMonthKey()
                    Row(
                        modifier = Modifier.fillMaxWidth().height(36.dp),
                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        recentMonths.reversed().forEach { month ->
                            val trendFraction = if (trendMax > 0) (month.total / trendMax).toFloat() else 0f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(trendFraction.coerceIn(0.04f, 1f))
                                    .background(if (month.monthKey == thisKey) trendAccent else trendAccent.copy(alpha = 0.3f))
                            )
                        }
                    }
                }

                // Category breakdown bars
                if (monthSummary.byCategory.isNotEmpty() && monthSummary.total > 0) {
                    val accent = MaterialTheme.colorScheme.primary
                    val maxCat = monthSummary.byCategory.values.maxOrNull() ?: 1.0
                    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
                        monthSummary.byCategory.entries
                            .sortedByDescending { it.value }
                            .forEach { (cat, amount) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted,
                                        modifier = Modifier.width(72.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(6.dp)
                                            .background(my.hana.meena.theme.MeenaDarkSlate)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth((amount / maxCat).toFloat().coerceIn(0.02f, 1f))
                                                .background(accent)
                                        )
                                    }
                                    Text(
                                        text = "%.0f".format(amount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextSecondary,
                                        modifier = Modifier.width(56.dp),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.End
                                    )
                                }
                            }
                    }
                }

                // 6-month trend bars
                val nonZeroMonths = recentMonths.filter { it.total > 0 }
                if (nonZeroMonths.size >= 2) {
                    val accent = MaterialTheme.colorScheme.primary
                    val maxMonth = nonZeroMonths.maxOf { it.total }
                    Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.s))
                    Row(
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        recentMonths.reversed().forEach { month ->
                            val fraction = if (maxMonth > 0) (month.total / maxMonth).toFloat() else 0f
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(fraction.coerceIn(0.04f, 1f))
                                        .background(if (month.monthKey == my.hana.meena.data.system.SpendingRepository.thisMonthKey()) accent else accent.copy(alpha = 0.4f))
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                    ) {
                        recentMonths.reversed().forEach { month ->
                            Text(
                                text = month.monthKey.takeLast(2),
                                style = MaterialTheme.typography.labelSmall,
                                color = MeenaTextMuted,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Recent transactions
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.s))
                Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)) {
                    transactions.take(maxItems).forEach { tx ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.merchant.lowercase(),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MeenaTextWhite
                                )
                                Text(
                                    text = stringResource(R.string.settings_status_pair, tx.category, tx.formattedTime),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                            }
                            Text(
                                text = stringResource(R.string.spending_amount, currencySymbol, "%.2f".format(tx.amount)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}





/**
 * Markets: AIO's quotes chart and finance list in one. A year of gold, bitcoin, ether and silver on
 * one chart, then "name   price   change" per line, each name in its line's colour.
 * Daily reference prices from Frankfurter, said plainly so nobody takes them for live quotes.
 */
@Composable
private fun MarketsSection(
    state: WidgetState<MarketsData>,
    tickers: List<String>,
    currencySymbol: String,
    maxItems: Int,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    showTitle: Boolean = true
) {
    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
        if (showTitle) SectionTitle(stringResource(R.string.widget_name_markets))

        when {
            tickers.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onOpenSettings() }
                ) {
                    Text(stringResource(R.string.markets_none), style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite)
                    Text(stringResource(R.string.markets_none_hint), style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
                }
            }

            state is WidgetState.NeedsSetup || state is WidgetState.Loading -> {
                Text(
                    text = stringResource(R.string.markets_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }

            state is WidgetState.Ready || state is WidgetState.Stale -> {
                val data = if (state is WidgetState.Ready) state.data else (state as WidgetState.Stale).data
                val updatedAt = if (state is WidgetState.Ready) state.updatedAt else (state as WidgetState.Stale).updatedAt
                val palette = my.hana.meena.theme.LocalMeenaPalette.current
                val colours = my.hana.meena.theme.chartSeriesColours(palette)
                val catalogue by my.hana.meena.data.finance.TickerCatalogueRepository.state.collectAsState()
                var expanded by remember { mutableStateOf(false) }
                val shownTickers = if (expanded) tickers else tickers.take(maxItems)
                val byCode = data.quotes.associateBy { it.code }
                val colourOf = { code: String -> colours[tickers.indexOf(code).coerceIn(0, colours.lastIndex)] }
                val names = shownTickers.map { marketName(it, catalogue) }
                val quotes = shownTickers.mapNotNull { byCode[it] }

                my.hana.meena.ui.components.MarketChart(
                    series = quotes.map { my.hana.meena.ui.components.ChartSeries(it.history, colourOf(it.code)) },
                    zeroLineColor = MeenaTextMuted,
                    monochrome = palette.monochrome,
                    description = stringResource(R.string.markets_chart_description, names.joinToString(", ")),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                )
                val firstDate = quotes.mapNotNull { it.history.firstOrNull()?.date }.minOrNull()
                val lastDate = quotes.maxOfOrNull { it.date }
                if (firstDate != null && lastDate != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(Markets.monthLabel(firstDate), style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
                        Text(Markets.monthLabel(lastDate), style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
                    }
                }

                // AIO's finance list: "name   price   change", or "name   -" when there is no price yet.
                shownTickers.forEachIndexed { index, code ->
                    val quote = byCode[code]
                    val change = quote?.dayChangePercent
                    val perOunce = code == "XAU" || code == "XAG" || code == "XPT" || code == "XPD"
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = names[index],
                            style = MaterialTheme.typography.bodyLarge,
                            color = colourOf(code),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = when {
                                quote == null -> stringResource(R.string.finance_no_price)
                                perOunce -> stringResource(R.string.markets_price_ounce, currencySymbol, Markets.formatPrice(quote.price))
                                else -> stringResource(R.string.finance_amount, currencySymbol, Markets.formatPrice(quote.price))
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum"),
                            color = if (quote == null) MeenaTextMuted else MeenaTextWhite
                        )
                        Text(
                            text = if (change == null) stringResource(R.string.finance_no_price) else signedPercent(change),
                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                            color = when {
                                change == null -> MeenaTextMuted
                                change >= 0 -> MeenaProfitGreen
                                else -> MaterialTheme.colorScheme.error
                            },
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier.widthIn(min = 48.dp)
                        )
                    }
                }
                if (tickers.size > maxItems) {
                    ShowMoreRow(hidden = tickers.size - maxItems, expanded = expanded) { expanded = !expanded }
                }

                Text(
                    text = if (state is WidgetState.Stale) stringResource(R.string.markets_source_saved, updatedAgoText(updatedAt))
                    else stringResource(R.string.markets_source, updatedAgoText(updatedAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextMuted
                )
                Text(
                    text = stringResource(R.string.markets_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MeenaTextMuted
                )
            }

            state is WidgetState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .metroClickable { onRefresh() }
                ) {
                    Text(
                        text = state.message.lowercase(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            else -> {
                Text(
                    text = stringResource(R.string.markets_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MeenaTextMuted
                )
            }
        }
    }
}

/** One line of the rates table; the header row uses the same columns in small grey type. */
@Composable
private fun RateTableRow(
    currency: String,
    price: String,
    change: String,
    changeValue: Double?,
    isHeader: Boolean,
    onClick: (() -> Unit)? = null
) {
    val small = MaterialTheme.typography.labelSmall
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isHeader) Modifier else Modifier.heightIn(min = 48.dp))
            .then(if (onClick != null) Modifier.metroClickable { onClick() } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = currency,
            style = if (isHeader) small else MaterialTheme.typography.bodyLarge,
            color = if (isHeader) MeenaTextMuted else MeenaTextWhite,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = price,
            style = if (isHeader) small else MaterialTheme.typography.bodyMedium,
            color = if (isHeader) MeenaTextMuted else MeenaTextWhite,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.widthIn(min = 96.dp)
        )
        Text(
            text = change,
            style = small,
            color = when {
                isHeader || changeValue == null || kotlin.math.abs(changeValue) < 0.005 -> MeenaTextMuted
                changeValue >= 0 -> MeenaProfitGreen
                else -> MaterialTheme.colorScheme.error
            },
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            modifier = Modifier.widthIn(min = 56.dp)
        )
    }
}

/**
 * Spending detail sub-page — Metro UI style with multi-period pivot.
 * Period tabs (day / week / month / year) at the top, prev/next navigation,
 * accent-tiled metrics, category donut with budget bars, trend chart, then history.
 * Long-press a transaction to delete or recategorise.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpendingDetailPage(
    showAmounts: Boolean,
    amountAction: @Composable () -> Unit,
    currencySymbol: String,
    allTransactions: List<my.hana.meena.data.system.SpendingTransaction>,
    onBack: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onRecategorise: (String, String) -> Unit,
    onSetBudget: (String, Double) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val gap = my.hana.meena.theme.MeenaSpacing.s

    // Period state
    var selectedPeriod by remember { mutableStateOf(SpendingPeriod.MONTH) }
    var selectedKey by remember { mutableStateOf(SpendingRepository.currentKey(SpendingPeriod.MONTH)) }

    // Delete confirmation dialog state
    var txToDelete by remember { mutableStateOf<my.hana.meena.data.system.SpendingTransaction?>(null) }
    // Category picker dialog state
    var txToRecategorise by remember { mutableStateOf<my.hana.meena.data.system.SpendingTransaction?>(null) }
    // Budget dialog state
    var budgetCategory by remember { mutableStateOf<String?>(null) }


    // Recompute summary and transactions when period or key changes
    val summary = remember(allTransactions, selectedPeriod, selectedKey) {
        SpendingRepository.periodSummary(selectedPeriod, selectedKey)
    }
    val periodTransactions = remember(allTransactions, selectedPeriod, selectedKey) {
        SpendingRepository.transactionsForPeriod(selectedPeriod, selectedKey)
    }
    val change = remember(allTransactions, selectedPeriod, selectedKey) {
        SpendingRepository.vsLastPeriod(selectedPeriod, selectedKey)
    }
    val trendCount = when (selectedPeriod) {
        SpendingPeriod.DAY -> 7
        SpendingPeriod.WEEK -> 6
        SpendingPeriod.MONTH -> 6
        SpendingPeriod.YEAR -> 3
    }
    val trendSummaries = remember(allTransactions, selectedPeriod, selectedKey) {
        (0 until trendCount).map { offset ->
            val key = SpendingRepository.navigatePeriod(selectedPeriod, selectedKey, -offset)
            SpendingRepository.periodSummary(selectedPeriod, key)
        }
    }
    val budgets by SpendingRepository.budgetsFlow.collectAsState()
    val recurring = remember(allTransactions) { SpendingRepository.detectRecurring() }
    val fixedSpending = remember(allTransactions) { SpendingRepository.fixedMonthlySpending() }
    val variableSpending = remember(allTransactions) { SpendingRepository.variableMonthlySpending() }

    val isCurrentPeriod = selectedKey == SpendingRepository.currentKey(selectedPeriod)
    val metrics = spendingMetrics(selectedPeriod, selectedKey, summary.total, isCurrentPeriod)
    val avgLabel = when (selectedPeriod) {
        SpendingPeriod.DAY -> R.string.spending_avg_hourly
        SpendingPeriod.WEEK, SpendingPeriod.MONTH -> R.string.spending_avg_daily
        SpendingPeriod.YEAR -> R.string.spending_avg_monthly
    }
    val progressLabel = when (selectedPeriod) {
        SpendingPeriod.DAY -> R.string.spending_hour_of_day
        SpendingPeriod.WEEK -> R.string.spending_day_of_week
        SpendingPeriod.MONTH -> R.string.spending_day_of_month
        SpendingPeriod.YEAR -> R.string.spending_month_of_year
    }
    val forecastLabel = when (selectedPeriod) {
        SpendingPeriod.DAY -> null
        SpendingPeriod.WEEK -> R.string.spending_forecast_week
        SpendingPeriod.MONTH -> R.string.spending_forecast
        SpendingPeriod.YEAR -> R.string.spending_forecast_year
    }
    val canGoNext = !isCurrentPeriod

    // Delete confirmation dialog
    if (showAmounts && txToDelete != null) {
        val tx = txToDelete!!

        MetroDialog(
            title = stringResource(R.string.spending_delete_title),
            message = stringResource(R.string.spending_delete_question, currencySymbol, "%.2f".format(tx.amount), tx.merchant.lowercase()),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                onDeleteTransaction(tx.id)

                txToDelete = null
            },
            onDismiss = { txToDelete = null }
        )
    }

    // Category picker dialog
    if (showAmounts && txToRecategorise != null) {
        val tx = txToRecategorise!!
        val categories = listOf("food", "transport", "shopping", "transfer", "bills", "other")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(my.hana.meena.theme.MeenaBlack.copy(alpha = 0.9f))
                .metroClickable { txToRecategorise = null }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(my.hana.meena.theme.MeenaSpacing.l)
                    .align(Alignment.Center),
                verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
            ) {
                Text(
                    text = stringResource(R.string.spending_pick_category),
                    style = MaterialTheme.typography.headlineSmall,
                    color = accent
                )
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                categories.forEach { cat ->
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (cat == tx.category) accent else MeenaTextWhite,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .metroClickable {
                                onRecategorise(tx.id, cat)
                                txToRecategorise = null
                            }
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
                Text(
                    text = stringResource(R.string.action_back),
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .metroClickable { txToRecategorise = null }
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                )
            }
        }
    }

    // Budget setting dialog
    if (showAmounts && budgetCategory != null) {
        val cat = budgetCategory!!
        val currentLimit = budgets[cat]
        var budgetInput by remember(cat, currentLimit) {
            mutableStateOf(currentLimit?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty())
        }
        var showError by remember(cat, currentLimit) { mutableStateOf(false) }
        androidx.compose.ui.window.Dialog(onDismissRequest = { budgetCategory = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(my.hana.meena.theme.MeenaBlack)
                    .padding(my.hana.meena.theme.MeenaSpacing.l),
                verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
            ) {
                Text(
                    text = stringResource(R.string.spending_budget_set),
                    style = MaterialTheme.typography.headlineSmall,
                    color = accent
                )
                val hint = stringResource(R.string.spending_budget_hint, cat)
                Text(text = hint, style = MaterialTheme.typography.bodyMedium, color = MeenaTextMuted)
                androidx.compose.foundation.text.BasicTextField(
                    value = budgetInput,
                    onValueChange = {
                        budgetInput = it
                        showError = false
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal
                    ),
                    textStyle = MaterialTheme.typography.headlineMedium.copy(color = MeenaTextWhite),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(accent),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = hint }
                )
                if (showError) {
                    Text(
                        text = stringResource(R.string.spending_budget_invalid),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MeenaTextWhite
                    )
                }
                if (currentLimit != null) {
                    Text(
                        text = stringResource(R.string.spending_budget_clear),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.heightIn(min = 48.dp)
                            .metroClickable {
                                onSetBudget(cat, 0.0)
                                budgetCategory = null
                            }
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.action_yes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .metroClickable {
                                val limit = parseBudgetLimit(budgetInput)
                                if (limit == null) {
                                    showError = true
                                } else {
                                    onSetBudget(cat, limit)
                                    budgetCategory = null
                                }
                            }
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                    Text(
                        text = stringResource(R.string.action_no),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .metroClickable { budgetCategory = null }
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(my.hana.meena.theme.MeenaBlack)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
            verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
        ) {
            // Page title
            item {
                Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.l))
                Text(
                    text = stringResource(R.string.widget_name_spending),
                    style = MaterialTheme.typography.displayLarge,
                    color = accent
                )
            }

            item { amountAction() }

            // Period pivot: day  week  month  year
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)
                ) {
                    SpendingPeriod.entries.forEach { period ->
                        val isSelected = period == selectedPeriod
                        Text(
                            text = when (period) {
                                SpendingPeriod.DAY -> stringResource(R.string.spending_period_day)
                                SpendingPeriod.WEEK -> stringResource(R.string.spending_period_week)
                                SpendingPeriod.MONTH -> stringResource(R.string.spending_period_month)
                                SpendingPeriod.YEAR -> stringResource(R.string.spending_period_year)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (isSelected) accent else MeenaTextMuted,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .metroClickable {
                                    selectedPeriod = period
                                    selectedKey = SpendingRepository.currentKey(period)
                                }
                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                        )
                    }
                }
            }

            // Period navigation: < label >
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "<",
                        style = MaterialTheme.typography.headlineMedium,
                        color = accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .metroClickable {
                                selectedKey = SpendingRepository.navigatePeriod(selectedPeriod, selectedKey, -1)
                            }
                            .padding(my.hana.meena.theme.MeenaSpacing.s)
                    )
                    Text(
                        text = summary.periodLabel.lowercase(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeenaTextWhite
                    )
                    Text(
                        text = ">",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (canGoNext) accent else MeenaTextMuted.copy(alpha = 0.3f),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .widthIn(min = 48.dp)
                            .then(
                                if (canGoNext) Modifier.metroClickable {
                                    selectedKey = SpendingRepository.navigatePeriod(selectedPeriod, selectedKey, 1)
                                } else Modifier
                            )
                            .padding(my.hana.meena.theme.MeenaSpacing.s)
                    )
                }
            }

            if (!showAmounts) {
                item {
                    Text(
                        text = stringResource(R.string.finance_amount_hidden, currencySymbol),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MeenaTextWhite
                    )
                    MetroButton(onClick = onBack, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                        Text(text = stringResource(R.string.action_back), color = accent)
                    }
                }
                return@LazyColumn
            }

            // Hero: big period total as an accent tile
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accent)
                        .padding(my.hana.meena.theme.MeenaSpacing.l)
                ) {
                    Column {
                        Text(
                            text = stringResource(R.string.finance_amount, currencySymbol, "%.2f".format(summary.total)),
                            style = MaterialTheme.typography.displaySmall,
                            color = my.hana.meena.theme.MeenaOnAccent
                        )
                        Text(
                            text = summary.periodLabel.lowercase(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = my.hana.meena.theme.MeenaOnAccent
                        )
                        if (change != 0.0) {
                            val (upRes, downRes) = when (selectedPeriod) {
                                SpendingPeriod.DAY -> R.string.spending_up_vs_yesterday to R.string.spending_down_vs_yesterday
                                SpendingPeriod.WEEK -> R.string.spending_up_vs_last_week to R.string.spending_down_vs_last_week
                                SpendingPeriod.MONTH -> R.string.spending_up_vs_last to R.string.spending_down_vs_last
                                SpendingPeriod.YEAR -> R.string.spending_up_vs_last_year to R.string.spending_down_vs_last_year
                            }
                            Text(
                                text = stringResource(
                                    if (change > 0) upRes else downRes,
                                    "%.0f".format(kotlin.math.abs(change))
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = my.hana.meena.theme.MeenaOnAccent
                            )
                        }
                    }
                }
            }

            // Metric tiles: 2x2 grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    MetricTile(
                        label = stringResource(avgLabel),
                        value = "$currencySymbol %.2f".format(metrics.average),
                        modifier = Modifier.weight(1f)
                    )
                    if (metrics.forecast != null && forecastLabel != null) {
                        MetricTile(
                            label = stringResource(forecastLabel),
                            value = "$currencySymbol %.0f".format(metrics.forecast),
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        MetricTile(
                            label = stringResource(R.string.spending_transactions),
                            value = summary.count.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(gap)
                ) {
                    if (metrics.forecast != null) {
                        MetricTile(
                            label = stringResource(R.string.spending_transactions),
                            value = summary.count.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MetricTile(
                        label = stringResource(progressLabel),
                        value = "${metrics.elapsed} / ${metrics.length}",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Category donut + legend + budget bars
            if (summary.byCategory.isNotEmpty() && summary.total > 0) {
                item {
                    Text(
                        text = stringResource(R.string.spending_by_category),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MeenaTextWhite,
                        modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
                item {
                    val sorted = summary.byCategory.entries.sortedByDescending { it.value }
                    val chartColors = listOf(
                        accent,
                        accent.copy(alpha = 0.7f),
                        accent.copy(alpha = 0.5f),
                        accent.copy(alpha = 0.35f),
                        accent.copy(alpha = 0.22f),
                        accent.copy(alpha = 0.12f)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Donut chart
                        androidx.compose.foundation.Canvas(
                            modifier = Modifier.height(120.dp).fillMaxWidth(0.35f)
                        ) {
                            val strokeW = 24.dp.toPx()
                            val r = (this.size.minDimension - strokeW) / 2f
                            val cx = this.size.width / 2f
                            val cy = this.size.height / 2f
                            var startAngle = -90f
                            sorted.forEachIndexed { idx, (_, amount) ->
                                val sweep = (amount / summary.total).toFloat() * 360f
                                drawArc(
                                    color = chartColors.getOrElse(idx) { chartColors.last() },
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = androidx.compose.ui.geometry.Offset(cx - r, cy - r),
                                    size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(strokeW)
                                )
                                startAngle += sweep
                            }
                        }
                        // Legend
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                        ) {
                            sorted.forEachIndexed { idx, (cat, amount) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(12.dp)
                                            .width(12.dp)
                                            .background(chartColors.getOrElse(idx) { chartColors.last() })
                                    )
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextWhite,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = stringResource(R.string.finance_amount, currencySymbol, "%.0f".format(amount)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // Budget progress bars per category (month view only)
                if (selectedPeriod == SpendingPeriod.MONTH) {
                    if (budgets.isNotEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.spending_budget),
                                style = MaterialTheme.typography.headlineSmall,
                                color = MeenaTextWhite,
                                modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                            )
                        }
                        val sortedCats = summary.byCategory.entries.sortedByDescending { it.value }
                        sortedCats.forEach { (cat, spent) ->
                            val limit = budgets[cat]
                            item(key = "budget-$cat") {
                                if (limit != null && limit > 0) {
                                    val fraction = (spent / limit).toFloat().coerceIn(0f, 1.5f)
                                    val isOver = spent > limit
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .metroClickable { budgetCategory = cat },
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = cat,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MeenaTextWhite
                                            )
                                            Text(
                                                text = if (isOver)
                                                    stringResource(R.string.spending_budget_over, currencySymbol, "%.0f".format(spent - limit))
                                                else
                                                    stringResource(R.string.spending_budget_remaining, currencySymbol, "%.0f".format(limit - spent), currencySymbol, "%.0f".format(limit)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isOver) MaterialTheme.colorScheme.error else MeenaProfitGreen
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .background(my.hana.meena.theme.MeenaDarkSlate)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxHeight()
                                                    .fillMaxWidth(fraction.coerceAtMost(1f))
                                                    .background(if (isOver) MaterialTheme.colorScheme.error else accent)
                                            )
                                        }
                                    }
                                } else {
                                    // No budget for this category — show tappable "no budget set"
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .metroClickable { budgetCategory = cat },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = cat,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MeenaTextWhite
                                        )
                                        Text(
                                            text = stringResource(R.string.spending_budget_none),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MeenaTextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Tap a category to set its budget
                    item {
                        Text(
                            text = stringResource(R.string.spending_budget_set),
                            style = MaterialTheme.typography.bodySmall,
                            color = accent,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .metroClickable {
                                    // Show picker for the first category without a budget,
                                    // or the top-spending category
                                    val catToSet = summary.byCategory.keys.firstOrNull { it !in budgets }
                                        ?: summary.byCategory.keys.firstOrNull()
                                        ?: "other"
                                    budgetCategory = catToSet
                                }
                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                        )
                    }
                }
            }

            // Trend chart
            val nonZeroTrend = trendSummaries.filter { it.total > 0 }
            if (nonZeroTrend.size >= 2) {
                item {
                    val trendTitle = when (selectedPeriod) {
                        SpendingPeriod.DAY -> stringResource(R.string.spending_trend_daily)
                        SpendingPeriod.WEEK -> stringResource(R.string.spending_trend_weekly)
                        SpendingPeriod.MONTH -> stringResource(R.string.spending_trend)
                        SpendingPeriod.YEAR -> stringResource(R.string.spending_trend_yearly)
                    }
                    Text(
                        text = trendTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MeenaTextWhite,
                        modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
                item {
                    val maxTotal = trendSummaries.maxOf { it.total }.coerceAtLeast(1.0)
                    val items = trendSummaries.reversed()
                    androidx.compose.foundation.Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    ) {
                        val w = size.width
                        val h = size.height
                        val padding = 8.dp.toPx()
                        val chartW = w - padding * 2
                        val chartH = h - padding * 2
                        val step = if (items.size > 1) chartW / (items.size - 1) else chartW

                        val points = items.mapIndexed { idx, s ->
                            val x = padding + idx * step
                            val y = padding + chartH * (1f - (s.total / maxTotal).toFloat())
                            androidx.compose.ui.geometry.Offset(x, y)
                        }

                        if (points.size >= 2) {
                            val fillPath = androidx.compose.ui.graphics.Path().apply {
                                moveTo(points.first().x, padding + chartH)
                                points.forEach { lineTo(it.x, it.y) }
                                lineTo(points.last().x, padding + chartH)
                                close()
                            }
                            drawPath(fillPath, accent.copy(alpha = 0.15f))
                            for (i in 0 until points.size - 1) {
                                drawLine(
                                    accent,
                                    points[i],
                                    points[i + 1],
                                    strokeWidth = 2.dp.toPx(),
                                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                                )
                            }
                            points.forEach { pt ->
                                drawCircle(accent, 4.dp.toPx(), pt)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        items.forEach { s ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = trendLabel(selectedPeriod, s.periodKey),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                                if (s.total > 0) {
                                    Text(
                                        text = "%.0f".format(s.total),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recurring transactions (month view only)
            if (selectedPeriod == SpendingPeriod.MONTH && recurring.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.spending_recurring),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MeenaTextWhite,
                            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                        )
                    }
                    // Fixed vs variable summary
                    item {
                        val total = (fixedSpending + variableSpending).coerceAtLeast(1.0)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.spending_fixed),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                                Text(
                                    text = "$currencySymbol %.0f".format(fixedSpending),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MeenaTextWhite
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.spending_variable),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                                Text(
                                    text = "$currencySymbol %.0f".format(variableSpending),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MeenaTextWhite
                                )
                            }
                        }
                        // Mini bar showing fixed vs variable proportion
                        Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.s))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight((fixedSpending / total).toFloat().coerceIn(0.02f, 0.98f))
                                    .fillMaxHeight()
                                    .background(accent)
                            )
                            Box(
                                modifier = Modifier
                                    .weight((variableSpending / total).toFloat().coerceIn(0.02f, 0.98f))
                                    .fillMaxHeight()
                                    .background(accent.copy(alpha = 0.3f))
                            )
                        }
                    }
                    // Individual recurring items
                    recurring.take(5).forEach { rec ->
                        item(key = "recurring-${rec.merchant}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rec.merchant,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MeenaTextWhite
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.spending_recurring_hint,
                                            rec.monthsActive.toString(),
                                            currencySymbol,
                                            "%.2f".format(rec.medianAmount)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MeenaTextMuted
                                    )
                                }
                                Text(
                                    text = rec.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MeenaTextMuted
                                )
                            }
                        }
                    }
                }

            // Top merchants
            if (summary.topMerchants.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.spending_top_merchants),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MeenaTextWhite,
                        modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
                summary.topMerchants.forEachIndexed { idx, (merchant, amount) ->
                    item(key = "merchant-$selectedPeriod-$selectedKey-$idx") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = gap),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = merchant,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MeenaTextWhite,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(R.string.finance_amount, currencySymbol, "%.2f".format(amount)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MeenaTextSecondary
                            )
                        }
                    }
                }
            }

            // Transactions with long-press to delete or recategorise
            if (periodTransactions.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.spending_history),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MeenaTextWhite,
                        modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
                // Group by date for headers
                val grouped = periodTransactions.groupBy { tx ->
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(tx.timestamp))
                }
                val dateLabel = java.text.SimpleDateFormat("EEE, d MMM", java.util.Locale.US)
                grouped.forEach { (dateKey, txsForDate) ->
                    // Date header
                    item(key = "date-header-$selectedPeriod-$selectedKey-$dateKey") {
                        Text(
                            text = dateLabel.format(
                                java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(dateKey)!!
                            ).lowercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MeenaTextMuted,
                            modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                        )
                    }
                    txsForDate.forEach { tx ->
                        item(key = "${selectedPeriod}-${selectedKey}-${tx.id}") {
                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            var showActions by remember { mutableStateOf(false) }
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .metroPressEffect(isPressed)
                                        .combinedClickable(
                                            interactionSource = interactionSource,
                                            indication = null,
                                            onClick = { showActions = !showActions },
                                            onLongClick = { txToDelete = tx }
                                        )
                                        .padding(vertical = gap),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.merchant.lowercase(),
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MeenaTextWhite
                                        )
                                        Text(
                                            text = "${tx.category} ${tx.formattedTime}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MeenaTextMuted
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.spending_amount, currencySymbol, "%.2f".format(tx.amount)),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                if (showActions) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = gap),
                                        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.spending_recategorise),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = accent,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .metroClickable { txToRecategorise = tx; showActions = false }
                                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                                        )
                                        Text(
                                            text = stringResource(R.string.spending_delete_title),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .metroClickable { txToDelete = tx; showActions = false }
                                                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (summary.total == 0.0) {
                item {
                    val emptyMsg = when (selectedPeriod) {
                        SpendingPeriod.DAY -> stringResource(R.string.spending_no_spending_day)
                        SpendingPeriod.WEEK -> stringResource(R.string.spending_no_spending_week)
                        SpendingPeriod.MONTH -> stringResource(R.string.spending_quiet)
                        SpendingPeriod.YEAR -> stringResource(R.string.spending_no_spending_year)
                    }
                    Text(
                        text = emptyMsg,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MeenaTextMuted,
                        modifier = Modifier.padding(vertical = my.hana.meena.theme.MeenaSpacing.l)
                    )
                }
            }

            // Actions: export JSON, export CSV, back
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = my.hana.meena.theme.MeenaSpacing.l),
                    horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)
                ) {
                    Text(
                        text = stringResource(R.string.spending_export_json),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .metroClickable(onClick = onExportJson)
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                    Text(
                        text = stringResource(R.string.spending_export_csv),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .metroClickable(onClick = onExportCsv)
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(R.string.action_back),
                        style = MaterialTheme.typography.bodyMedium,
                        color = accent,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .metroClickable(onClick = onBack)
                            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(80.dp)) }
        }
    }

    androidx.activity.compose.BackHandler(onBack = onBack)
}

/** Short label for trend chart x-axis. */
private fun trendLabel(period: SpendingPeriod, key: String): String {
    return when (period) {
        SpendingPeriod.DAY -> key.takeLast(2) // dd
        SpendingPeriod.WEEK -> {
            val w = key.substringAfter("W", "")
            if (w.isNotEmpty()) "w$w" else key
        }
        SpendingPeriod.MONTH -> key.takeLast(2) // MM
        SpendingPeriod.YEAR -> key // yyyy
    }
}


/** A single metric shown as an accent-tinted tile with big value and small label. */
@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(72.dp)
            .background(my.hana.meena.theme.MeenaAccentFill.copy(alpha = 0.18f))
            .padding(my.hana.meena.theme.MeenaSpacing.m)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = MeenaTextWhite
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MeenaTextMuted
            )
        }
    }
}

/** "show 4 more" under a list cut to the widget length, and "show fewer" once opened. */
@Composable
private fun ShowMoreRow(hidden: Int, expanded: Boolean, onToggle: () -> Unit) {
    Text(
        text = if (expanded) stringResource(R.string.finance_show_fewer) else stringResource(R.string.notes_show_more, hidden),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .metroClickable { onToggle() }
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.m)
    )
}

/**
 * A widget's title on the money page: 24sp Light (plan §2.4), with 12dp to its content
 * (6dp padding plus the section's 6dp spacing).
 */
@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.padding(bottom = my.hana.meena.theme.MeenaSpacing.s)
    )
}

/**
 * A small grey label over a group of rows, with an optional value on the right ("luno   rm 3.04").
 * [first] is false for later groups, which get 12dp more space above so groups sit 24dp apart.
 */
@Composable
private fun GroupLabel(text: String, value: String? = null, first: Boolean = true) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (first) my.hana.meena.theme.MeenaSpacing.s else my.hana.meena.theme.MeenaSpacing.s + my.hana.meena.theme.MeenaSpacing.m),
        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MeenaTextMuted,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Text(text = value, style = MaterialTheme.typography.labelSmall, color = MeenaTextMuted)
        }
    }
}

/**
 * One holding: symbol over units on the left, value over gain or loss on the right, with the two
 * first lines on one baseline. Rows are at least 48dp and sit 12dp apart (6dp padding each).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HoldingRow(
    holding: FinanceHolding,
    showAmounts: Boolean,
    currencySymbol: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .metroPressEffect(isPressed)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = my.hana.meena.theme.MeenaSpacing.s),
        horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
    ) {
        Column(modifier = Modifier.weight(1f).alignByBaseline()) {
            Text(
                text = my.hana.meena.data.finance.plainTicker(holding.symbol).lowercase(),
                style = MaterialTheme.typography.bodyLarge,
                color = MeenaTextWhite
            )
            val units = java.math.BigDecimal.valueOf(holding.shares).stripTrailingZeros().toPlainString()
            Text(
                text = when {
                    !showAmounts && holding.hasCost -> stringResource(R.string.finance_units_hidden, currencySymbol)
                    !showAmounts -> stringResource(R.string.finance_units, stringResource(R.string.finance_units_hidden_count))
                    holding.hasCost -> stringResource(R.string.finance_units_avg, units, currencySymbol, "%.2f".format(holding.averageCost))
                    else -> stringResource(R.string.finance_units, units)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MeenaTextMuted
            )
        }
        Column(modifier = Modifier.alignByBaseline(), horizontalAlignment = Alignment.End) {
            Text(
                text = when {
                    !showAmounts -> stringResource(R.string.finance_amount_hidden, currencySymbol)
                    !holding.hasPrice -> stringResource(R.string.finance_no_price)
                    else -> stringResource(R.string.finance_amount, currencySymbol, "%,.2f".format(holding.currentValue))
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (holding.hasPrice || !showAmounts) MeenaTextWhite else MeenaTextMuted
            )
            // Gain or loss only when both a cost and a price are known.
            if (showAmounts && holding.hasCost && holding.hasPrice) {
                Text(
                    text = stringResource(
                        R.string.finance_change,
                        signedAmount(holding.profitLoss, currencySymbol),
                        signedPercent(holding.profitLossPercent)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (holding.profitLoss >= 0) MeenaProfitGreen else MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** Built-in names for the four default tickers; others use the ticker list's name, or the code. */
@Composable
private fun marketName(code: String, catalogue: my.hana.meena.data.finance.TickerCatalogueRepository.State): String = when (code) {
    "XAU" -> stringResource(R.string.markets_gold)
    "BTC" -> stringResource(R.string.markets_bitcoin)
    "ETH" -> stringResource(R.string.markets_ether)
    "XAG" -> stringResource(R.string.markets_silver)
    else -> ((catalogue as? my.hana.meena.data.finance.TickerCatalogueRepository.State.Ready)
        ?.tickers?.firstOrNull { it.code == code }?.let { Markets.displayName(it) } ?: code).lowercase()
}

/** "+rm 1.20" or "-rm 1.20", using the user's currency symbol. */
@androidx.compose.runtime.Composable
private fun signedAmount(value: Double, symbol: String): String =
    stringResource(R.string.finance_signed_amount, if (value < 0) "-" else "+", symbol, "%.2f".format(kotlin.math.abs(value)))

/**
 * Shown only when coin prices didn't load or some coin has no daily price; the normal case is part
 * of the portfolio's source line. A failed load is tappable to try again.
 */
@Composable
private fun CoinProblemLine(coins: my.hana.meena.data.finance.CoinPricing, onRefresh: () -> Unit) {
    val day = coins.date?.let { my.hana.meena.data.finance.KijangEmas.dayLabel(it) }.orEmpty()
    if (coins.failed) {
        Text(
            text = if (day.isNotEmpty()) stringResource(R.string.finance_coins_saved, day)
            else stringResource(R.string.finance_coins_failed),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .metroClickable { onRefresh() }
                .padding(vertical = my.hana.meena.theme.MeenaSpacing.s)
        )
    } else if (coins.missing.isNotEmpty()) {
        Text(
            text = stringResource(R.string.finance_coins_missing, coins.missing.joinToString(", ").lowercase()),
            style = MaterialTheme.typography.labelSmall,
            color = MeenaTextMuted
        )
    }
}

/** "+1.5%" or "-1.5%"; a change that rounds to zero shows as "0.0%", never "-0.0%". */
@androidx.compose.runtime.Composable
private fun signedPercent(value: Double, decimals: Int = 1): String {
    val rounded = "%.${decimals}f".format(java.util.Locale.US, kotlin.math.abs(value))
    val isZero = rounded.all { it == '0' || it == '.' }
    val sign = when {
        isZero -> ""
        value < 0 -> "-"
        else -> "+"
    }
    return stringResource(R.string.finance_signed_percent, sign + rounded)
}
