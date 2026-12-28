package my.hana.meena.ui.hubs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import my.hana.meena.data.system.DuplicateDecision
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.needsReview
import my.hana.meena.data.system.suspiciousMerchant
import my.hana.meena.data.system.SpendingTransaction
import my.hana.meena.data.system.possibleDuplicates
import my.hana.meena.theme.MeenaSpacing
import my.hana.meena.ui.components.MetroListPicker
import my.hana.meena.ui.components.MetroPickerItem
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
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
import androidx.compose.runtime.key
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
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.moneyAccountStore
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
import my.hana.meena.data.model.validMoneyPins
import my.hana.meena.data.system.PrivacyVeil
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.data.system.SpendingRepository
import my.hana.meena.data.system.categoryLimits
import my.hana.meena.data.system.monthlyLimitKey
import my.hana.meena.data.system.spendingTotal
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
    amountsVisible: Boolean,
    onToggleAmounts: () -> Unit,
    onOpenSettings: () -> Unit = {},
    tileTarget: String? = null,
    onTileHandled: () -> Unit = {},
    saveMoneyTiles: suspend (Map<String, String>) -> Unit,
    onToggleWidgetCollapse: (String, Boolean) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val spendingEdits = rememberCoroutineScope()
    val writeFailed = stringResource(R.string.spending_write_failed)
    val removed = stringResource(R.string.spending_deleted)
    val countedOnce = stringResource(R.string.spending_counted_once)
    val keptBoth = stringResource(R.string.spending_kept_both)
    val undone = stringResource(R.string.spending_undo_done)
    fun editSpending(success: String? = null, write: () -> Boolean) {
        spendingEdits.launch {
            val saved = withContext(Dispatchers.IO) { write() }
            val message = if (saved) success else writeFailed
            if (message != null) my.hana.meena.ui.components.MetroMessage.show(message)
        }
    }
    val veiled by PrivacyVeil.hidden.collectAsState()
    val showAmounts = amountsVisible && !veiled
    val amountAction: @Composable () -> Unit = {
        if (!veiled) {
            MetroButton(
                onClick = onToggleAmounts,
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
    val portfolioActions = remember { PortfolioActions() }
    var spendingTarget by remember { mutableStateOf<SpendingTarget?>(null) }
    val spendingEnabled = settings.widgetConfigs[SpendingRepository.id]?.isEnabled == true
    var pickingTiles by remember(showAmounts) { mutableStateOf(false) }
    var accountTarget by remember(showAmounts) { mutableStateOf<String?>(null) }
    var viewingMovements by remember(showAmounts, spendingEnabled) { mutableStateOf(false) }
    var searching by remember(showAmounts, spendingEnabled) { mutableStateOf(false) }
    var budgeting by remember(showAmounts, spendingEnabled) { mutableStateOf(false) }
    var accountsRevision by remember { mutableIntStateOf(0) }
    var accounts by remember(viewingMovements, searching, pickingTiles, accountsRevision) {
        mutableStateOf<List<MoneyAccount>?>(null)
    }
    var accountsFailed by remember(pickingTiles, accountsRevision) { mutableStateOf(false) }
    val movements by SpendingRepository.movements.collectAsState()
    val routeSaved = stringResource(R.string.move_saved)
    val routeUndone = stringResource(R.string.move_undone)
    LaunchedEffect(viewingMovements, searching, pickingTiles, accountsRevision) {
        if (viewingMovements || searching || pickingTiles) {
            accounts = withContext(Dispatchers.IO) { moneyAccountStore(context).load() }
            accountsFailed = accounts == null
        }
    }
    val isSpendingDetailOpen = spendingTarget != null || viewingMovements || searching || budgeting || pickingTiles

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

    var budgetsLoaded by remember(spendingEnabled) { mutableStateOf<Boolean?>(null) }
    var movementsLoaded by remember(spendingEnabled) { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(spendingEnabled) {
        SpendingRepository.isOptedIn = spendingEnabled
        if (spendingEnabled) {
            movementsLoaded = withContext(Dispatchers.IO) { SpendingRepository.loadMovements(context) }
            budgetsLoaded = withContext(Dispatchers.IO) { SpendingRepository.readBudgets(context) }
        }
    }

    LaunchedEffect(tileTarget, movementsLoaded, budgetsLoaded) {
        val target = tileTarget ?: return@LaunchedEffect
        if (spendingEnabled && (movementsLoaded == null || budgetsLoaded == null)) return@LaunchedEffect
        spendingTarget = null
        viewingMovements = false
        searching = false
        budgeting = false
        pickingTiles = false
        accountTarget = null
        if (showAmounts) {
            when {
                target == "available" -> listState.scrollToItem(0)
                target.startsWith("account:") -> {
                    listState.scrollToItem(0)
                    accountTarget = target.removePrefix("account:")
                }
                !spendingEnabled -> onOpenSettings()
                movementsLoaded != true || target == "budget" && budgetsLoaded != true -> listState.scrollToItem(0)
                target == "spending" -> spendingTarget = SpendingTarget(SpendingPeriod.DAY)
                target == "budget" -> budgeting = true
                target == "review" -> spendingTarget = SpendingTarget(view = SpendingView.REVIEW)
            }
        }
        onTileHandled()
    }

    val financeState by FinanceRepository.state.collectAsState()
    val exchangeRateState by ExchangeRateRepository.state.collectAsState()
    val marketsState by MarketsRepository.state.collectAsState()
    val spendingState by SpendingRepository.state.collectAsState()

    val liveTransactions = (spendingState as? WidgetState.Ready)?.data ?: emptyList()
    val selectedTransactions = remember(liveTransactions, settings.currencyCode) {
        liveTransactions.forCurrency(settings.currencyCode)
    }
    val duplicates = remember(liveTransactions) { possibleDuplicates(liveTransactions) }
    val excludedEntries by SpendingRepository.excludedEntries.collectAsState()
    val flagged = remember(liveTransactions) { liveTransactions.filter { it.id in duplicates || it.needsReview() } }
    val excludedMessage = stringResource(R.string.spending_excluded_status)
    val keptMessage = stringResource(R.string.spending_kept_status)
    val spendingBudgets by SpendingRepository.budgetsFlow.collectAsState()
    val categoryBudgets = remember(spendingBudgets, settings.currencyCode) {
        categoryLimits(spendingBudgets, settings.currencyCode)
    }
    val monthlyLimit = spendingBudgets[monthlyLimitKey(settings.currencyCode)]

    val financeWidgets = settings.widgetConfigs.entries
        .filter { (it.value.hubId == "money" || it.value.hubId == "finance") && it.value.isEnabled }
        .sortedBy { it.value.position }

    val financeSaveFailed = stringResource(R.string.finance_save_failed)
    PortfolioDialogs(portfolioActions,
        onDelete = { holding ->
            spendingEdits.launch {
                val saved = withContext(Dispatchers.IO) {
                    if (PrivacyVeil.hidden.value) return@withContext null
                    FinanceRepository.removeHolding(context, holding.id)
                }
                if (saved == false) my.hana.meena.ui.components.MetroMessage.show(financeSaveFailed)
            }
        },
        onReset = {
            spendingEdits.launch(Dispatchers.IO) {
                if (!PrivacyVeil.hidden.value) FinanceRepository.resetPortfolioStorage(context)
            }
        }
    )

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = my.hana.meena.theme.MeenaSpacing.l),
        verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.l)
    ) {
        item {
            Spacer(modifier = Modifier.height(my.hana.meena.theme.MeenaSpacing.m))
            if (!isSpendingDetailOpen) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { amountAction() }
                    if (showAmounts) AccountAction(R.string.money_tiles_title, Modifier.weight(1f)) { pickingTiles = true }
                }
            }
        }

        item(key = "money-accounts") {
            if (!isSpendingDetailOpen) {
                if (showAmounts && spendingEnabled && movementsLoaded == null) {
                    Text(stringResource(R.string.accounts_load), color = MeenaTextMuted)
                } else {
                    MoneyAccounts(showAmounts, settings.currencyCode,
                        movements = movements.takeIf { spendingEnabled && movementsLoaded == true },
                        openAccountId = accountTarget, onAccountOpened = { accountTarget = null },
                        loadFailed = movementsLoaded == false) { accountsRevision++ }
                }
                if (showAmounts && spendingEnabled) {
                    ReviewLink(R.string.move_title, movements.size) { viewingMovements = true }
                }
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
                                onDeleteHolding = portfolioActions::delete,
                                onOpenSettings = onOpenSettings,
                                errorHint = if (FinanceRepository.isStorageLocked) stringResource(R.string.finance_unlock_failed_hint) else "tap to retry",
                                onRefresh = {
                                    if (FinanceRepository.isStorageLocked) {
                                        portfolioActions.reset()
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
                            duplicates = duplicates,
                            budgets = categoryBudgets,
                            monthlyLimit = monthlyLimit,
                            currencyCode = settings.currencyCode,
                            ready = movementsLoaded == true && budgetsLoaded == true,
                            loadFailed = movementsLoaded == false || budgetsLoaded == false,
                            onSearch = { searching = true },
                            onBudget = { budgeting = true },
                            animate = settings.liveTiles && !settings.reducedMotion,
                            covered = isSpendingDetailOpen || portfolioActions.pending != null,
                            maxItems = settings.widgetLines,
                            onOpenSettings = onOpenSettings,
                            reviewCount = flagged.size,
                            excludedCount = excludedEntries.size,
                            onOpenDetail = { spendingTarget = it }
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

    if (pickingTiles) {
        val failed = stringResource(R.string.money_tile_failed)
        var saving by remember { mutableStateOf(false) }
        MoneyTilePicker(settings.moneyTiles, accounts, spendingEnabled,
            onRetryAccounts = if (accountsFailed) ({ accountsRevision++ }) else null,
            onSave = { pins ->
                if (!saving) {
                    saving = true
                    spendingEdits.launch {
                        try {
                            saveMoneyTiles(validMoneyPins(pins))
                            pickingTiles = false
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            my.hana.meena.ui.components.MetroMessage.show(failed)
                        } finally { saving = false }
                    }
                }
            }, onBack = { if (!saving) pickingTiles = false })
    }
    if (viewingMovements) {
        MovementsPage(movements, accounts.orEmpty(), onBack = { viewingMovements = false },
            onRoute = { row, from, to, receipt ->
                editSpending(routeSaved) { SpendingRepository.route(context, row, from, to, receipt) }
            },
            onUndo = { row -> editSpending(routeUndone) { SpendingRepository.undoRoute(context, row) } })
    }

    // Spending detail sub-page overlay
    SpendingDetailHost(spendingTarget) { target ->
        SpendingDetailPage(
            initial = target,
            flagged = flagged,
            excludedEntries = excludedEntries,
            onEntry = { id, decision ->
                val message = if (decision == EntryDecision.EXCLUDE) excludedMessage else keptMessage
                editSpending(message) { SpendingRepository.reviewEntry(context, id, decision) }
            },
            showAmounts = showAmounts,
            amountAction = amountAction,
            currencySymbol = settings.currencySymbol,
            allTransactions = selectedTransactions,
            duplicates = duplicates,
            onBack = { spendingTarget = null },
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
            onReview = { id, partnerId, decision ->
                val message = when (decision) {
                    DuplicateDecision.EXCLUDE -> countedOnce
                    DuplicateDecision.KEEP_BOTH -> keptBoth
                    DuplicateDecision.UNDO -> undone
                }
                editSpending(message) { SpendingRepository.reviewDuplicate(context, id, partnerId, decision) }
            },
            onDeleteTransaction = { txId ->
                editSpending(removed) { SpendingRepository.deleteTransaction(context, txId) }
            },
            onRecategorise = { txId, newCat ->
                editSpending { SpendingRepository.recategorise(context, txId, newCat) }
            },
            onSearch = { searching = true },
            onBudget = { budgeting = true },
            budgetReady = movementsLoaded == true && budgetsLoaded == true
        )
    }
    if (searching) {
        val history = remember(movements, excludedEntries) {
            (movements + excludedEntries).distinctBy { it.id }.sortedByDescending { it.timestamp }
        }
        TransactionSearch(history, accounts.orEmpty(), duplicates.keys, settings.currencySymbol) { searching = false }
    }
    if (budgeting) {
        BudgetPage(liveTransactions, spendingBudgets, settings.currencyCode, settings.currencySymbol,
            onBack = { budgeting = false }) { key, limit -> SpendingRepository.setBudget(context, key, limit) }
    }
}

internal class PortfolioActions {
    sealed interface Request {
        class Delete(val holding: FinanceHolding) : Request
        class Reset : Request
    }

    var pending by mutableStateOf<Request?>(null)
        private set

    fun delete(holding: FinanceHolding) {
        if (!PrivacyVeil.hidden.value) pending = Request.Delete(holding)
    }

    fun reset() {
        if (!PrivacyVeil.hidden.value) pending = Request.Reset()
    }

    fun dismiss() { pending = null }
}

@Composable
internal fun PortfolioDialogs(actions: PortfolioActions, onDelete: (FinanceHolding) -> Unit, onReset: () -> Unit) {
    val request = actions.pending ?: return
    val veiled by PrivacyVeil.hidden.collectAsState()
    if (veiled) {
        androidx.compose.runtime.SideEffect { actions.dismiss() }
        return
    }
    val holding = (request as? PortfolioActions.Request.Delete)?.holding
    MetroDialog(
        title = stringResource(if (holding != null) R.string.finance_delete_title else R.string.dialog_reset_portfolio_title),
        message = if (holding != null) stringResource(R.string.finance_delete_question, holding.symbol.lowercase())
            else stringResource(R.string.dialog_reset_portfolio_question),
        confirmText = stringResource(R.string.action_yes),
        dismissText = stringResource(R.string.action_no),
        onConfirm = {
            // A queued click can arrive after the shake but before Compose removes the dialog.
            if (actions.pending === request) {
                actions.dismiss()
                if (!PrivacyVeil.hidden.value) {
                    when (request) {
                        is PortfolioActions.Request.Delete -> onDelete(request.holding)
                        is PortfolioActions.Request.Reset -> onReset()
                    }
                }
            }
        },
        onDismiss = actions::dismiss
    )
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

@Composable
private fun SpendingSection(
    showAmounts: Boolean,
    state: WidgetState<List<SpendingTransaction>>,
    currencySymbol: String,
    transactions: List<SpendingTransaction>,
    duplicates: Map<String, SpendingTransaction>,
    budgets: Map<String, Double>,
    monthlyLimit: Double?,
    currencyCode: String,
    ready: Boolean,
    loadFailed: Boolean,
    onSearch: () -> Unit,
    onBudget: () -> Unit,
    animate: Boolean,
    covered: Boolean,
    maxItems: Int,
    onOpenSettings: () -> Unit,
    reviewCount: Int,
    excludedCount: Int,
    onOpenDetail: (SpendingTarget) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.s)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .metroClickable { onOpenDetail(SpendingTarget()) },
            horizontalArrangement = Arrangement.spacedBy(my.hana.meena.theme.MeenaSpacing.m)
        ) {
            SectionTitle(stringResource(R.string.widget_name_spending), Modifier.weight(1f).alignByBaseline())
        }
        if (showAmounts && state !is WidgetState.NeedsSetup) {
            if (loadFailed) Text(stringResource(R.string.budget_load_failed), color = MeenaTextMuted)
            if (ready) {
                BudgetGlance(transactions, monthlyLimit, currencyCode, currencySymbol, covered, onBudget)
                AccountAction(R.string.tx_title, action = onSearch)
            }
            if (reviewCount > 0) ReviewLink(R.string.spending_review_duplicates, reviewCount) {
                onOpenDetail(SpendingTarget(view = SpendingView.REVIEW))
            }
            if (excludedCount > 0) ReviewLink(R.string.spending_excluded_entries, excludedCount) {
                onOpenDetail(SpendingTarget(view = SpendingView.EXCLUDED))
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
            transactions.isEmpty() && excludedCount > 0 -> Unit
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
                LiveSpendingGlance(transactions, currencyCode, currencySymbol, budgets, animate, covered) { period, key, category ->
                    onOpenDetail(SpendingTarget(period, key, category = category))
                }
                Text(
                    stringResource(R.string.spending_recent),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = MeenaSpacing.m)
                )
                transactions.take(maxItems).forEach { tx ->
                    SpendingRow(tx, currencySymbol, duplicate = duplicates[tx.id])
                }
                Text(
                    stringResource(R.string.spending_history),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .metroClickable { onOpenDetail(SpendingTarget()) }.padding(vertical = MeenaSpacing.m)
                )

            }
        }
    }
}

internal enum class SpendingView { PERIOD, REVIEW, EXCLUDED }

// Each navigation is a distinct visit, even when the same tile opens twice.
internal class SpendingTarget(
    val period: SpendingPeriod = SpendingPeriod.MONTH,
    val key: String = SpendingRepository.currentKey(period),
    val view: SpendingView = SpendingView.PERIOD,
    val category: String? = null
)

@Composable
internal fun SpendingDetailHost(target: SpendingTarget?, content: @Composable (SpendingTarget) -> Unit) {
    if (target != null) key(target) { content(target) }
}

@Composable
private fun ReviewLink(label: Int, count: Int, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable(onClick = open),
        verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
        Text(count.toString(), color = MeenaTextWhite, style = MaterialTheme.typography.titleMedium)
    }
}

internal fun SpendingTransaction.spendingUnit(fallback: String): String = when (val code = movement?.currency) {
    null -> fallback.lowercase()
    "MYR" -> "rm"
    else -> code.lowercase()
}

internal fun spendingValue(amount: Double) = "%,.2f".format(java.util.Locale.US, amount)

@Composable
internal fun recordedAt(tx: SpendingTransaction): String {
    val date = remember(tx.timestamp) {
        java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.US).format(java.util.Date(tx.timestamp)).lowercase()
    }
    return stringResource(R.string.spending_row_when, date, tx.formattedTime.lowercase())
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SpendingRow(
    tx: SpendingTransaction,
    currencySymbol: String,
    onDelete: ((SpendingTransaction) -> Unit)? = null,
    onCategory: ((SpendingTransaction) -> Unit)? = null,
    duplicate: SpendingTransaction? = null,
    onReview: ((DuplicateDecision) -> Unit)? = null,
    onEntry: ((EntryDecision?) -> Unit)? = null
) {
    var expanded by remember(tx.id) { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val bank = tx.bank.trim().lowercase()
    val merchant = tx.merchant.trim().lowercase()
    val knownMerchant = merchant != bank && !suspiciousMerchant(merchant)
    val unknown = stringResource(R.string.spending_unknown_merchant)
    val title = if (knownMerchant) merchant else bank.ifBlank { unknown }
    val recorded = recordedAt(tx)
    val linked = tx.movement?.confirmed == true
    val canDelete = !linked && tx.review?.keepBoth != false && tx.entryDecision != EntryDecision.EXCLUDE
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).metroPressEffect(pressed)
                .combinedClickable(
                    interactionSource = source, indication = null,
                    onClick = { expanded = !expanded },
                    onLongClick = onDelete?.takeIf { canDelete }?.let { delete -> { delete(tx) } }
                ).padding(vertical = MeenaSpacing.s),
            verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)
        ) {
            val amount = stringResource(R.string.spending_amount, tx.spendingUnit(currencySymbol), spendingValue(tx.amount))
            if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.3f) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite)
                Text(amount, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = MeenaTextWhite)
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, color = MeenaTextWhite,
                        maxLines = if (expanded) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).alignByBaseline())
                    Text(amount, style = MaterialTheme.typography.titleMedium, color = MeenaTextWhite,
                        modifier = Modifier.weight(1f).alignByBaseline(), textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
            }
            Text(
                if (!expanded && knownMerchant && bank.isNotBlank()) stringResource(R.string.spending_row_details, bank, tx.category.lowercase(), recorded)
                else stringResource(R.string.settings_status_pair, tx.category.lowercase(), recorded),
                style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted
            )
            val status = when {
                duplicate != null -> R.string.spending_possible_duplicate
                tx.entryDecision == EntryDecision.EXCLUDE -> R.string.spending_excluded_status
                tx.entryDecision == EntryDecision.KEEP -> R.string.spending_kept_status
                tx.needsReview() -> R.string.spending_check_entry
                tx.review == null -> null
                tx.review.keepBoth -> R.string.spending_kept_both
                else -> R.string.spending_counted_once
            }
            if (status != null) {
                Text(stringResource(status), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (expanded) {
                if (!knownMerchant) {
                    Text(unknown, style = MaterialTheme.typography.bodyMedium, color = MeenaTextWhite)
                    if (merchant.isNotBlank() && merchant != bank) Text(stringResource(R.string.spending_review_label, merchant),
                        style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
                }
                Text(if (bank.isBlank()) stringResource(R.string.spending_source_missing)
                    else stringResource(R.string.spending_source, bank),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                if (duplicate != null) {
                    val otherBank = duplicate.bank.trim().lowercase().ifBlank { stringResource(R.string.spending_source_missing) }
                    Text(stringResource(R.string.spending_match, otherBank, recordedAt(duplicate)),
                        style = MaterialTheme.typography.bodyMedium, color = MeenaTextWhite)
                }
                val hint = when {
                    linked -> R.string.move_unlink_first
                    duplicate != null -> R.string.spending_compare_hint
                    tx.review?.excluded == false && !canDelete -> R.string.spending_excluded_hint
                    tx.needsReview() -> R.string.spending_review_help
                    else -> R.string.spending_record_hint
                }
                Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
            }
        }
        if (expanded && onReview != null) {
            if (duplicate != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                    Text(stringResource(R.string.spending_confirm_duplicate), color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .metroClickable { onReview(DuplicateDecision.EXCLUDE) }.padding(vertical = MeenaSpacing.m))
                    Text(stringResource(R.string.spending_keep_both), color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .metroClickable { onReview(DuplicateDecision.KEEP_BOTH) }.padding(vertical = MeenaSpacing.m))
                }
            } else if (tx.review != null) {
                Text(stringResource(R.string.spending_undo_review), color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .metroClickable { onReview(DuplicateDecision.UNDO) }.padding(vertical = MeenaSpacing.m))
            }
        }
        if (expanded && !linked && onEntry != null && duplicate == null && tx.review == null) {
            if (tx.entryDecision != null) {
                val label = if (tx.entryDecision == EntryDecision.EXCLUDE) R.string.spending_restore_entry else R.string.spending_undo_review
                Text(stringResource(label), color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).metroClickable { onEntry(null) }.padding(vertical = MeenaSpacing.m))
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                    if (tx.needsReview()) Text(stringResource(R.string.spending_keep_entry), color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).metroClickable { onEntry(EntryDecision.KEEP) }.padding(vertical = MeenaSpacing.m))
                    Text(stringResource(R.string.spending_exclude_entry), color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).metroClickable { onEntry(EntryDecision.EXCLUDE) }.padding(vertical = MeenaSpacing.m))
                }
            }
        }
        if (expanded && tx.entryDecision != EntryDecision.EXCLUDE && onCategory != null && onDelete != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                Text(stringResource(R.string.spending_recategorise), color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .metroClickable { expanded = false; onCategory(tx) }.padding(vertical = MeenaSpacing.m))
                if (canDelete) Text(stringResource(R.string.spending_delete_title), color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .metroClickable { expanded = false; onDelete(tx) }.padding(vertical = MeenaSpacing.m))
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

@Composable
internal fun SpendingPeriodControls(current: SpendingPeriod, onPeriod: (SpendingPeriod) -> Unit) {
    fun label(period: SpendingPeriod) = when (period) {
        SpendingPeriod.DAY -> R.string.spending_period_day
        SpendingPeriod.WEEK -> R.string.spending_period_week
        SpendingPeriod.MONTH -> R.string.spending_period_month
        SpendingPeriod.YEAR -> R.string.spending_period_year
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
            SpendingPeriod.entries.forEach { period ->
                Box(Modifier.weight(1f).heightIn(min = 48.dp)
                    .semantics { selected = period == current }
                    .metroClickable { onPeriod(period) }, contentAlignment = Alignment.CenterStart) {
                    val style = MaterialTheme.typography.headlineSmall
                    BasicText(stringResource(label(period)), maxLines = 1,
                        style = style.copy(color = MaterialTheme.colorScheme.primary),
                        autoSize = TextAutoSize.StepBased(14.sp, style.fontSize, 1.sp))
                }
            }
        }
        Text(stringResource(label(current)), Modifier.align(Alignment.CenterHorizontally).semantics { heading() },
            style = MaterialTheme.typography.titleMedium, color = MeenaTextWhite)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpendingDetailPage(
    initial: SpendingTarget,
    flagged: List<SpendingTransaction>,
    excludedEntries: List<SpendingTransaction>,
    onEntry: (String, EntryDecision?) -> Unit,
    showAmounts: Boolean,
    amountAction: @Composable () -> Unit,
    currencySymbol: String,
    allTransactions: List<SpendingTransaction>,
    duplicates: Map<String, SpendingTransaction>,
    onBack: () -> Unit,
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onReview: (String, String, DuplicateDecision) -> Unit,
    onDeleteTransaction: (String) -> Unit,
    onRecategorise: (String, String) -> Unit,
    onSearch: () -> Unit,
    onBudget: () -> Unit,
    budgetReady: Boolean
) {
    val accent = MaterialTheme.colorScheme.primary
    val gap = my.hana.meena.theme.MeenaSpacing.s

    // Period state
    var selectedPeriod by remember { mutableStateOf(initial.period) }
    var selectedKey by remember { mutableStateOf(initial.key) }

    // Delete confirmation dialog state
    var txToDelete by remember { mutableStateOf<SpendingTransaction?>(null) }
    // Category picker dialog state
    var txToRecategorise by remember { mutableStateOf<SpendingTransaction?>(null) }
    var merchantFilter by remember { mutableStateOf<String?>(null) }

    // Recompute summary and transactions when period or key changes
    val summary = remember(allTransactions, selectedPeriod, selectedKey) {
        SpendingRepository.periodSummary(selectedPeriod, selectedKey, allTransactions)
    }
    val periodTransactions = remember(allTransactions, selectedPeriod, selectedKey) {
        SpendingRepository.transactionsForPeriod(selectedPeriod, selectedKey, allTransactions)
    }
    val change = remember(allTransactions, selectedPeriod, selectedKey) {
        SpendingRepository.vsLastPeriod(selectedPeriod, selectedKey, allTransactions)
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
            SpendingRepository.periodSummary(selectedPeriod, key, allTransactions)
        }
    }
    val breakdown = remember(allTransactions, selectedPeriod, selectedKey) {
        if (selectedPeriod == SpendingPeriod.MONTH) SpendingRepository.monthlyBreakdown(allTransactions, selectedKey) else null
    }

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
    var showAll by remember(selectedPeriod, selectedKey) { mutableStateOf(false) }
    var view by remember { mutableStateOf(initial.view) }
    var category by remember { mutableStateOf(initial.category) }
    val detailList = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(view, category, merchantFilter, selectedPeriod, selectedKey) { detailList.scrollToItem(0) }
    val visibleRows = when (view) {
        SpendingView.REVIEW -> flagged
        SpendingView.EXCLUDED -> excludedEntries
        SpendingView.PERIOD -> remember(periodTransactions, category, merchantFilter) {
            when {
                merchantFilter != null -> periodTransactions.filter { it.merchant.lowercase() == merchantFilter }
                category != null -> periodTransactions.filter { it.category == category }
                else -> periodTransactions
            }
        }
    }
    var confirmPair by remember(selectedPeriod, selectedKey, showAmounts) { mutableStateOf<Pair<String, String>?>(null) }
    confirmPair?.let { (id, partnerId) ->
        val tx = flagged.firstOrNull { it.id == id }
        if (tx != null && duplicates[id]?.id == partnerId) {
            MetroDialog(
                title = stringResource(R.string.spending_confirm_duplicate),
                message = stringResource(R.string.spending_exclude_question, tx.spendingUnit(currencySymbol), spendingValue(tx.amount),
                    tx.bank.lowercase().ifBlank { tx.merchant.lowercase() }, recordedAt(tx)),
                confirmText = stringResource(R.string.action_yes),
                dismissText = stringResource(R.string.action_no),
                onConfirm = {
                    confirmPair = null
                    onReview(id, partnerId, DuplicateDecision.EXCLUDE)
                },
                onDismiss = { confirmPair = null }
            )
        }
    }

    // Delete confirmation dialog
    if (showAmounts && txToDelete != null) {
        val tx = txToDelete!!

        MetroDialog(
            title = stringResource(R.string.spending_delete_title),
            message = stringResource(R.string.spending_delete_question, tx.spendingUnit(currencySymbol), spendingValue(tx.amount),
                tx.bank.lowercase().ifBlank { tx.merchant.lowercase() }, recordedAt(tx)),
            confirmText = stringResource(R.string.action_yes),
            dismissText = stringResource(R.string.action_no),
            onConfirm = {
                onDeleteTransaction(tx.id)

                txToDelete = null
            },
            onDismiss = { txToDelete = null }
        )
    }

    if (showAmounts && txToRecategorise != null) {
        val tx = txToRecategorise!!
        MetroListPicker(
            title = stringResource(R.string.spending_pick_category),
            items = listOf(
                MetroPickerItem("food", stringResource(R.string.spending_food)),
                MetroPickerItem("transport", stringResource(R.string.spending_transport)),
                MetroPickerItem("shopping", stringResource(R.string.spending_shopping)),
                MetroPickerItem("transfer", stringResource(R.string.spending_transfer)),
                MetroPickerItem("bills", stringResource(R.string.spending_bills)),
                MetroPickerItem("other", stringResource(R.string.spending_other))
            ),
            selectedKey = tx.category,
            onSelect = { onRecategorise(tx.id, it) },
            onDismiss = { txToRecategorise = null }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(my.hana.meena.theme.MeenaBlack)
    ) {
        LazyColumn(
            state = detailList,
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

            if (view == SpendingView.PERIOD) {
                item {
                    SpendingPeriodControls(selectedPeriod) { period ->
                        selectedPeriod = period
                        selectedKey = SpendingRepository.currentKey(period)
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        my.hana.meena.ui.components.MetroIconButton(onClick = {
                            selectedKey = SpendingRepository.navigatePeriod(selectedPeriod, selectedKey, -1)
                        }) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.spending_previous_period), tint = accent)
                        }
                        Text(summary.periodLabel.lowercase(), style = MaterialTheme.typography.bodyLarge,
                            color = MeenaTextWhite, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.weight(1f))
                        if (canGoNext) {
                            my.hana.meena.ui.components.MetroIconButton(onClick = {
                                selectedKey = SpendingRepository.navigatePeriod(selectedPeriod, selectedKey, 1)
                            }) {
                                Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.spending_next_period),
                                    modifier = Modifier.rotate(180f), tint = accent)
                            }
                        } else Spacer(Modifier.width(48.dp))
                    }
                }

                item {
                    Text(merchantFilter ?: category?.lowercase() ?: stringResource(R.string.spending_recorded_total),
                        style = MaterialTheme.typography.bodyMedium, color = MeenaTextMuted)
                    val style = MaterialTheme.typography.displaySmall
                    BasicText(
                        text = stringResource(R.string.finance_amount, currencySymbol,
                            spendingValue(visibleRows.spendingTotal())),
                        style = style.copy(color = MeenaTextWhite), maxLines = 1,
                        autoSize = TextAutoSize.StepBased(18.sp, style.fontSize, 1.sp)
                    )
                    if (category == null && merchantFilter == null && change != 0.0) {
                        val (up, down) = when (selectedPeriod) {
                            SpendingPeriod.DAY -> R.string.spending_up_vs_yesterday to R.string.spending_down_vs_yesterday
                            SpendingPeriod.WEEK -> R.string.spending_up_vs_last_week to R.string.spending_down_vs_last_week
                            SpendingPeriod.MONTH -> R.string.spending_up_vs_last to R.string.spending_down_vs_last
                            SpendingPeriod.YEAR -> R.string.spending_up_vs_last_year to R.string.spending_down_vs_last_year
                        }
                        Text(stringResource(if (change > 0) up else down, "%.0f".format(kotlin.math.abs(change))),
                            style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
                    }
                }
            }
            if (view == SpendingView.PERIOD) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                        AccountAction(R.string.tx_title, Modifier.weight(1f), action = onSearch)
                        if (budgetReady) AccountAction(R.string.budget_title, Modifier.weight(1f), action = onBudget)
                    }
                }
                if (flagged.isNotEmpty()) item { ReviewLink(R.string.spending_review_duplicates, flagged.size) { view = SpendingView.REVIEW } }
                if (excludedEntries.isNotEmpty()) item { ReviewLink(R.string.spending_excluded_entries, excludedEntries.size) { view = SpendingView.EXCLUDED } }
            } else {
                item {
                    SectionTitle(stringResource(if (view == SpendingView.REVIEW) R.string.spending_review_duplicates else R.string.spending_excluded_entries))
                    Text(stringResource(R.string.spending_review_dates), color = MeenaTextMuted)
                    Text(stringResource(R.string.spending_all_entries), color = accent, modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 48.dp).metroClickable { view = SpendingView.PERIOD }.padding(vertical = MeenaSpacing.m))
                }
            }
            if ((category != null || merchantFilter != null) && view == SpendingView.PERIOD) {
                item {
                    Text(stringResource(R.string.spending_all_entries), color = accent, modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 48.dp).metroClickable { category = null; merchantFilter = null }.padding(vertical = MeenaSpacing.m))
                }
            }
            if (visibleRows.isEmpty()) {
                val empty = when (view) {
                    SpendingView.REVIEW -> R.string.spending_review_clear
                    SpendingView.EXCLUDED -> R.string.spending_excluded_empty
                    SpendingView.PERIOD -> R.string.spending_empty_period
                }
                item { Text(stringResource(empty), color = MeenaTextMuted) }
            } else {
                item { GroupLabel(stringResource(R.string.spending_transactions), visibleRows.size.toString(), first = true) }
                val previewCount = 5
                items(if (showAll || view != SpendingView.PERIOD) visibleRows.size else minOf(previewCount, visibleRows.size),
                    key = { "spending:" + visibleRows[it].id }) { index ->
                    val tx = visibleRows[index]
                    val partnerId = tx.review?.partnerId ?: duplicates[tx.id]?.id
                    SpendingRow(tx, currencySymbol, duplicate = duplicates[tx.id],
                        onDelete = { txToDelete = it }, onCategory = { txToRecategorise = it },
                        onEntry = { onEntry(tx.id, it) },
                        onReview = { decision ->
                            if (partnerId != null) {
                                if (decision == DuplicateDecision.EXCLUDE) confirmPair = tx.id to partnerId
                                else onReview(tx.id, partnerId, decision)
                            }
                        })
                }
                if (view == SpendingView.PERIOD && visibleRows.size > previewCount) {
                    item { ShowMoreRow(visibleRows.size - previewCount, showAll) { showAll = !showAll } }
                }
            }

            if (view != SpendingView.PERIOD || category != null || merchantFilter != null) return@LazyColumn

            if (periodTransactions.isNotEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MeenaSpacing.m)) {
                        SpendingMetric(stringResource(avgLabel),
                            stringResource(R.string.finance_amount, currencySymbol, spendingValue(metrics.average)), Modifier.weight(1f))
                        if (metrics.forecast != null && forecastLabel != null) {
                            SpendingMetric(stringResource(forecastLabel),
                                stringResource(R.string.finance_amount, currencySymbol, spendingValue(metrics.forecast)), Modifier.weight(1f))
                        } else {
                            SpendingMetric(stringResource(progressLabel),
                                stringResource(R.string.spending_progress, metrics.elapsed, metrics.length), Modifier.weight(1f))
                        }
                    }
                }
            }

            // Category shares and budget progress
            if (summary.byCategory.isNotEmpty() && summary.total > 0) {
                item {
                    Text(
                        text = stringResource(R.string.spending_by_category),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MeenaTextWhite,
                        modifier = Modifier.padding(top = my.hana.meena.theme.MeenaSpacing.m)
                    )
                }
                summary.byCategory.entries.sortedByDescending { it.value }.forEach { (name, amount) ->
                    item {
                        SpendingBar(name, currencySymbol, amount, summary.total, budget = false) { category = name }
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
            if (breakdown != null && breakdown.recurring.isNotEmpty()) {
                    val (recurring, fixedSpending, variableSpending) = breakdown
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
                                    text = stringResource(R.string.finance_amount, currencySymbol, spendingValue(fixedSpending)),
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
                                    text = stringResource(R.string.finance_amount, currencySymbol, spendingValue(variableSpending)),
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
                                .metroClickable { merchantFilter = merchant }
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
                                text = stringResource(R.string.finance_amount, currencySymbol, spendingValue(amount)),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MeenaTextSecondary
                            )
                        }
                    }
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

    androidx.activity.compose.BackHandler {
        when {
            view != SpendingView.PERIOD -> view = SpendingView.PERIOD
            merchantFilter != null -> merchantFilter = null
            category != null -> category = null
            else -> onBack()
        }
    }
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


@Composable
internal fun SpendingMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MeenaSpacing.s)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MeenaTextMuted)
        Text(value, style = MaterialTheme.typography.titleMedium, color = MeenaTextWhite)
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
internal fun HoldingRow(
    holding: FinanceHolding,
    showAmounts: Boolean,
    currencySymbol: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val veiled by PrivacyVeil.hidden.collectAsState()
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
                enabled = !veiled,
                onClick = { if (!PrivacyVeil.hidden.value) onClick() },
                onLongClick = { if (!PrivacyVeil.hidden.value) onLongClick() }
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
