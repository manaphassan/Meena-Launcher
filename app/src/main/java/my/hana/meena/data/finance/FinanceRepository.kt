package my.hana.meena.data.finance

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import my.hana.meena.data.system.KeystoreSecretsManager
import my.hana.meena.data.system.SecureFields
import my.hana.meena.data.system.SecureRead
import my.hana.meena.data.system.SharedPrefsStore
import my.hana.meena.data.system.commitFields
import my.hana.meena.data.system.RollbackFailed
import my.hana.meena.ui.widgets.RefreshPolicy
import my.hana.meena.ui.widgets.WidgetSpec
import my.hana.meena.ui.widgets.WidgetState
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import androidx.core.net.toUri

/**
 * Google Finance's page for a sheet symbol. Sheets write "KLSE:FFB" but the page address is
 * "FFB:KLSE" (checked on google.com/finance, 16 Nov 2026).
 */
fun googleQuoteUrl(symbol: String): String {
    val clean = symbol.trim().uppercase()
    val page = if (':' in clean) "${clean.substringAfter(':')}:${clean.substringBefore(':')}" else clean
    return "https://www.google.com/finance/quote/$page"
}

/**
 * Data model for a portfolio holding.
 */
data class FinanceHolding(
    val id: String = UUID.randomUUID().toString(),
    val symbol: String,             // e.g. "BURSA", "AXIATA", "HLAL"
    val name: String,               // e.g. "Bursa Malaysia Bhd"
    val shares: Double,             // e.g. 500.0
    val averageCost: Double,        // e.g. 7.50
    val currentPrice: Double,       // e.g. 8.90
    val currency: String = "MYR",
    val groupName: String = "mplus" // e.g. "mplus", "luno", "bank"
) {
    /** False when no average cost was given; then there is no gain or loss to show. */
    val hasCost: Boolean get() = averageCost > 0.0
    /** False until a price is known (typed in, or loaded from the sheet). */
    val hasPrice: Boolean get() = currentPrice > 0.0
    val totalCost: Double get() = shares * averageCost
    val currentValue: Double get() = shares * currentPrice
    val profitLoss: Double get() = if (hasCost && hasPrice) currentValue - totalCost else 0.0
    val profitLossPercent: Double get() = if (hasCost && hasPrice) (profitLoss / totalCost) * 100.0 else 0.0
}

/** Validate the entire import separately from the tolerant on-device legacy reader. */
internal fun parseHoldingsJson(raw: String): List<FinanceHolding> =
    Json.parseToJsonElement(raw).jsonArray.map { element ->
        val row = element.jsonObject
        fun text(key: String): String? = row[key]?.jsonPrimitive?.let {
            require(it.isString && it.content.isNotBlank())
            it.content
        }
        fun number(key: String): Double {
            val value = row.getValue(key).jsonPrimitive
            require(!value.isString)
            return value.double.also { require(it.isFinite() && it >= 0.0) }
        }
        FinanceHolding(
            id = text("id") ?: UUID.randomUUID().toString(),
            symbol = requireNotNull(text("symbol")),
            name = requireNotNull(text("name")),
            shares = number("shares").also { require(it > 0.0) },
            averageCost = number("averageCost"),
            currentPrice = number("currentPrice"),
            currency = text("currency") ?: "MYR",
            groupName = text("groupName") ?: "portfolio",
        )
    }

/** Value of the holdings that have a price, and the gain or loss of those that also have a cost. */
data class PortfolioTotals(val value: Double, val change: Double?, val changePercent: Double?, val anyPriced: Boolean)

fun portfolioTotals(holdings: List<FinanceHolding>): PortfolioTotals {
    val priced = holdings.filter { it.hasPrice }
    val costed = priced.filter { it.hasCost }
    val cost = costed.sumOf { it.totalCost }
    val change = costed.sumOf { it.profitLoss }
    return PortfolioTotals(
        value = priced.sumOf { it.currentValue },
        change = if (costed.isEmpty()) null else change,
        changePercent = if (cost > 0.0) change / cost * 100.0 else null,
        anyPriced = priced.isNotEmpty()
    )
}

/**
 * Watchlist ticker item.
 */
data class FinanceTicker(
    val symbol: String,             // e.g. "BURSA", "KLCI", "AXIATA"
    val tickerDisplay: String,      // "BURSA", "KLCI", "AXIATA"
    val name: String,
    val exchange: String = "KLSE",
    val currency: String = "MYR",
    val price: Double = 0.0,
    /** Null when the sheet cell is blank or an error such as #N/A, so no made-up 0 is shown. */
    val change: Double? = null,
    val changePercent: Double? = null,
    val dayHigh: Double = 0.0,
    val dayLow: Double = 0.0,
    val sparkline: List<Double> = emptyList(),
    val quoteUrl: String = ""
)

/**
 * Summary account model for portfolio groups.
 */
data class PortfolioAccount(
    val name: String,
    val value: Double,
    val change: Double,
    val changePercent: Double,
    val currency: String = "MYR"
)

/**
 * OHLC Candle model for chart rendering.
 */
data class FinanceCandle(
    val timeLabel: String,
    val dateLabel: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long = 0L,
    val timestamp: Long = 0L
)

/**
 * Complete finance state representation.
 */
data class FinanceData(
    val holdings: List<FinanceHolding> = emptyList(),
    val portfolios: List<PortfolioAccount> = emptyList(),
    val watchlist: List<FinanceTicker> = emptyList(),
    val sheetConnected: Boolean = false,
    val sheetUrl: String = "",
    /** When the sheet last loaded successfully; null if it hasn't loaded since the app started. */
    val sheetSyncedAt: Long? = null,
    /** Coin holdings priced from Frankfurter; null when there are none. */
    val coins: CoinPricing? = null
)

/** "KLSE:FFB", "ffb" and "FFB.KL" all mean FFB, so a holding matches its sheet row however it was typed. */
fun plainTicker(symbol: String): String = symbol.trim().uppercase()
    .removePrefix("KLSE:").removeSuffix(".KL").removePrefix("NASDAQ:").removePrefix("NYSE:")

/** Sheet rows the person doesn't own; owned ones already show as holdings, so they aren't listed twice. */
fun FinanceData.unheldWatchlist(): List<FinanceTicker> {
    val held = holdings.map { plainTicker(it.symbol) }.toSet()
    return watchlist.filter { plainTicker(it.symbol) !in held }
}

/**
 * Whether the portfolio may be saved. Only after the saved copy has been read, so an empty list
 * that was never loaded can't replace it, and never while that copy can't be decrypted.
 */
fun mayWrite(isLoaded: Boolean, isStorageLocked: Boolean): Boolean = isLoaded && !isStorageLocked

/**
 * Compliance-ready Finance Repository.
 * Primary live quote source: Google Sheets bridge (user's sheet with GOOGLEFINANCE formulas).
 * Local portfolio holdings management with zero hardcoded sample data (Hard Rule 1).
 * Replaces trademarked GoogleFinanceRepository and removes unauthorized Yahoo scraping.
 */
object FinanceRepository : FinanceRepositoryCore()

open class FinanceRepositoryCore internal constructor(
    private val persist: ((List<FinanceHolding>, String) -> Boolean)? = null,
) : WidgetSpec<FinanceData> {
    private companion object {
        const val TAG = "FinanceRepository"
        const val PREFS_NAME = "meena_finance_data"
        // Plain keys are only read to move data from older builds; new data goes to the enc_ keys.
        const val KEY_HOLDINGS_JSON = "user_holdings_json"
        const val KEY_SHEET_URL = "user_sheet_url"
        const val KEY_HOLDINGS_ENC = "enc_user_holdings_json"
        const val KEY_SHEET_URL_ENC = "enc_user_sheet_url"
        const val UNLOCK_FAILED_MESSAGE = "couldn't unlock your portfolio"
    }

    override val id = "widget-finance-charts"
    override val title = "portfolio & watchlist"
    override val source = "Google Sheets Bridge & Local Holdings"
    override val refreshPolicy = RefreshPolicy.PERIODIC_MINUTES
    override val defaultRefreshMinutes = 15

    private val _state = MutableStateFlow<WidgetState<FinanceData>>(WidgetState.NeedsSetup)
    val state: StateFlow<WidgetState<FinanceData>> = _state.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val holdingsList = mutableListOf<FinanceHolding>()
    private val watchlistItems = mutableListOf<FinanceTicker>()
    @Volatile private var sheetUrlConfigured: String = ""
    private var sheetSyncedAt: Long? = null
    private var sheetRevision = 0L
    private var coinPricing: CoinPricing? = null
    internal var baseCurrency: String = "MYR"
    private var appContext: Context? = null
    /** One price load at a time, so the sheet and the coin prices never write over each other. */
    private val refreshMutex = Mutex()

    /**
     * True when saved holdings exist but can't be decrypted. Saving is blocked so the
     * saved data is never overwritten; only [resetPortfolioStorage] clears it.
     */
    var isStorageLocked: Boolean = false
        private set

    /**
     * True once the saved holdings and sheet link have been read. Until then the lists in memory
     * are empty, not "nothing saved", so nothing may be written: a save would replace the stored
     * portfolio with that empty list (found 20 Nov 2026: settings could open before the money page).
     */
    @Volatile
    private var isLoaded = persist != null

    @Synchronized fun initialize(context: Context) {
        appContext = context.applicationContext
        loadSavedData(context)
        if (isStorageLocked) return
        evaluateState()
        refreshPrices(context)
    }

    /** Reads the saved portfolio if it hasn't been read yet, without loading prices. */
    @Synchronized fun ensureLoaded(context: Context) {
        if (isLoaded) return
        appContext = context.applicationContext
        loadSavedData(context)
        if (!isStorageLocked) evaluateState()
    }

    /** Deletes saved holdings and the sheet link. Only call after the user says yes. */
    @Synchronized fun resetPortfolioStorage(context: Context) {
        appContext = context.applicationContext
        val store = SharedPrefsStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
        listOf(KEY_HOLDINGS_ENC, KEY_HOLDINGS_JSON, KEY_SHEET_URL_ENC, KEY_SHEET_URL).forEach { store.remove(it) }
        holdingsList.clear()
        watchlistItems.clear()
        replaceSheet("")
        coinPricing = null
        isStorageLocked = false
        isLoaded = true
        evaluateState()
    }

    override fun fetchInitialState(): WidgetState<FinanceData> = _state.value

    override suspend fun refresh(): WidgetState<FinanceData> {
        if (isStorageLocked) return _state.value
        refreshAll(appContext)
        return _state.value
    }

    fun getTotalPortfolioValue(): Double {
        return holdingsList.sumOf { it.currentValue }
    }

    fun getTotalPortfolioChange(): Double {
        return holdingsList.sumOf { it.profitLoss }
    }

    fun getTotalPortfolioChangePercent(): Double = portfolioTotals(holdingsList).changePercent ?: 0.0

    @Synchronized fun addHolding(context: Context, holding: FinanceHolding): Boolean {
        ensureLoaded(context)
        if (!addHolding(holding)) return false
        // A new coin gets its price straight away.
        val app = context.applicationContext
        scope.launch { refreshMutex.withLock { refreshCoinsInternal(app) } }
        return true
    }

    @Synchronized fun removeHolding(context: Context, holdingId: String): Boolean {
        ensureLoaded(context)
        return removeHolding(holdingId)
    }

    @Synchronized internal fun addHolding(holding: FinanceHolding): Boolean =
        replaceHoldings(holdingsList.filterNot { it.id == holding.id } + holding)

    @Synchronized internal fun removeHolding(holdingId: String): Boolean =
        replaceHoldings(holdingsList.filterNot { it.id == holdingId })

    private fun replaceHoldings(next: List<FinanceHolding>): Boolean {
        if (!saveData(appContext, next)) return false
        holdingsList.clear()
        holdingsList.addAll(next)
        evaluateState()
        return true
    }

    /** Export holdings as a JSON array string for backup. */
    @Synchronized fun exportHoldingsJson(): String {
        val arr = org.json.JSONArray()
        for (h in holdingsList) {
            val obj = org.json.JSONObject().apply {
                put("id", h.id)
                put("symbol", h.symbol)
                put("name", h.name)
                put("shares", h.shares)
                put("averageCost", h.averageCost)
                put("currentPrice", h.currentPrice)
                put("currency", h.currency)
                put("groupName", h.groupName)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    /** Import holdings from a JSON array string, merging with existing. */
    fun importHoldingsJson(context: Context, jsonString: String): Boolean = try {
        restoreFinance(context, parseHoldingsJson(jsonString), null)
    } catch (_: Exception) {
        false
    }

    @Synchronized internal fun restoreFinance(context: Context, holdings: List<FinanceHolding>?, sheetUrl: String?): Boolean {
        ensureLoaded(context)
        if (!mayWrite(isLoaded, isStorageLocked)) return false
        val ids = holdingsList.mapTo(mutableSetOf()) { it.id }
        val additions = holdings.orEmpty().filter { ids.add(it.id) }
        if (!saveData(context, holdingsList + additions, sheetUrl ?: sheetUrlConfigured, restoring = true)) return false
        holdingsList.addAll(additions)
        if (sheetUrl != null) replaceSheet(sheetUrl)
        evaluateState()
        if (sheetUrl != null) refreshPrices(context)
        return true
    }

    /** Get the configured Google Sheets URL for backup. */
    fun getSheetUrl(): String = sheetUrlConfigured

    @Synchronized fun setSheetUrl(context: Context, url: String): Boolean {
        ensureLoaded(context)
        if (!setSheetUrl(url)) return false
        refreshPrices(context)
        return true
    }

    @Synchronized internal fun setSheetUrl(url: String): Boolean {
        val next = url.trim()
        if (!saveData(appContext, sheetUrl = next)) return false
        replaceSheet(next)
        evaluateState()
        return true
    }

    private fun replaceSheet(url: String) {
        sheetRevision++
        if (url != sheetUrlConfigured) watchlistItems.clear()
        sheetUrlConfigured = url
        sheetSyncedAt = null
    }

    /** Loads the sheet (if linked), then coin prices from Frankfurter. */
    fun refreshPrices(context: Context) {
        if (isStorageLocked) return
        val app = context.applicationContext
        scope.launch { refreshAll(app) }
    }

    private suspend fun refreshAll(context: Context?) = refreshMutex.withLock {
        refreshSheetInternal { httpClient.newCall(it).execute() }
        refreshCoinsInternal(context)
    }

    /**
     * Prices coin holdings (XRP, BTC, BCH; XBT for Luno's bitcoin) in ringgit from Frankfurter's
     * latest daily rates. A failed load keeps whatever price each holding had and says so;
     * it never fills in a price.
     */
    private suspend fun refreshCoinsInternal(context: Context?) {
        val ctx = context ?: appContext ?: return
        if (isStorageLocked || holdingsList.isEmpty()) {
            coinPricing = null
            publish()
            return
        }
        val catalogue = TickerCatalogueRepository.tickers(ctx)
        if (catalogue.isEmpty()) {
            // Without Frankfurter's list there's no telling which holdings are coins.
            coinPricing = coinPricing?.copy(failed = true)
            publish()
            return
        }
        val sheetSymbols = synchronized(this) { watchlistItems.map { plainTicker(it.symbol) }.toSet() }
        val snapshot = synchronized(this) { holdingsList.toList() }
        val coins = CoinPrices.coinHoldings(snapshot, CoinPrices.priceableCodes(catalogue), sheetSymbols)
        if (coins.isEmpty()) {
            coinPricing = null
            publish()
            return
        }
        val before = coinPricing
        coinPricing = before?.copy(holdingIds = coins.keys, failed = false) ?: CoinPricing(coins.keys)
        publish()

        coinPricing = try {
            val request = Request.Builder().url(CoinPrices.latestUrl(coins.values.toSet(), baseCurrency)).build()
            httpClient.newCall(request).execute().use { response ->
                val body = if (response.isSuccessful) response.body.string() else ""
                val latest = CoinPrices.latest(Markets.parse(body))
                val result = CoinPrices.summarise(coins, latest)
                if (result.failed) {
                    Log.w(TAG, "No coin prices came back (http ${response.code})")
                    (before ?: result).copy(holdingIds = coins.keys, failed = true)
                } else {
                    synchronized(this) {
                        for (i in holdingsList.indices) {
                            holdingsList[i] = CoinPrices.priced(holdingsList[i], coins, latest)
                        }
                        saveData(ctx)
                    }
                    result
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't load coin prices: ${e.javaClass.simpleName}")
            (before ?: CoinPricing(coins.keys)).copy(holdingIds = coins.keys, failed = true)
        }
        publish()
    }

    /** Shows the latest holdings without hiding a sheet problem: a saved copy stays marked as saved. */
    @Synchronized private fun publish() {
        when (val current = _state.value) {
            is WidgetState.Stale -> _state.value = WidgetState.Stale(buildData(), current.updatedAt)
            is WidgetState.Error -> Unit
            else -> evaluateState()
        }
    }

    internal fun refreshSheetInternal(execute: (Request) -> Response) {
        val (url, revision) = synchronized(this) {
            if (sheetUrlConfigured.isBlank() || isStorageLocked) return
            val current = _state.value
            if (current is WidgetState.Ready && (current.data.holdings.isNotEmpty() || current.data.watchlist.isNotEmpty())) {
                _state.value = WidgetState.Stale(current.data, current.updatedAt)
            } else if (current !is WidgetState.Stale) {
                _state.value = WidgetState.Loading
            }
            sheetUrlConfigured to sheetRevision
        }

        try {
            val request = Request.Builder().url(normalizeSheetUrl(url)).build()
            val csvContent = execute(request).use { response ->
                if (!response.isSuccessful) {
                    handleFailure(revision, "couldn't load sheet (http ${response.code})")
                    return
                }
                response.body.string()
            }
            synchronized(this) {
                if (revision != sheetRevision) return
                parseCsvSheet(csvContent)
                sheetSyncedAt = System.currentTimeMillis()
                saveData(appContext)
                evaluateState()
            }
        } catch (_: Exception) {
            handleFailure(revision, "couldn't reach google sheet. tap to retry.")
        }
    }

    private fun normalizeSheetUrl(inputUrl: String): String {
        val url = inputUrl.trim()
        return if (url.contains("docs.google.com/spreadsheets/d/")) {
            val sheetId = url.substringAfter("/d/").substringBefore("/")
            "https://docs.google.com/spreadsheets/d/$sheetId/export?format=csv"
        } else {
            url
        }
    }

    /**
     * Parses standard CSV line respecting quotes and escaped quotes.
     */
    fun parseCsvLine(line: String): List<String> {
        val tokens = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '\"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '\"') {
                    sb.append('\"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == ',' && !inQuotes) {
                tokens.add(sb.toString().trim())
                sb.setLength(0)
            } else {
                sb.append(c)
            }
            i++
        }
        tokens.add(sb.toString().trim())
        return tokens
    }

    /**
     * Sanitizes numerical string removing currency symbols, percentage signs, and commas.
     */
    fun parseNumeric(value: String?): Double = parseNumericOrNull(value) ?: 0.0

    /** Like [parseNumeric], but null for a blank cell or a sheet error such as #N/A. */
    fun parseNumericOrNull(value: String?): Double? {
        if (value.isNullOrBlank()) return null
        val cleaned = value
            .replace("RM", "", ignoreCase = true)
            .replace("$", "")
            .replace("%", "")
            .replace(",", "")
            .replace("+", "")
            .trim()
        return cleaned.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
    }

    /**
     * Parses standard CSV exported from Google Sheets.
     * Expected columns or rows: symbol, price, change, changePercent, name
     */
    fun parseCsvSheet(csvText: String) {
        if (csvText.isBlank()) return
        val lines = csvText.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return

        val newWatchlist = mutableListOf<FinanceTicker>()
        // Determine header indices if first row has headers
        val header = lines.first().lowercase()
        val hasHeaders = header.contains("symbol") || header.contains("ticker") || header.contains("price")

        val dataLines = if (hasHeaders) lines.drop(1) else lines

        for (line in dataLines) {
            val cols = parseCsvLine(line)
            if (cols.isEmpty() || cols[0].isBlank()) continue

            val rawSymbol = cols[0]
            val symbol = rawSymbol.uppercase()
            val price = parseNumeric(cols.getOrNull(1))
            val change = parseNumericOrNull(cols.getOrNull(2))
            val changePercent = parseNumericOrNull(cols.getOrNull(3))
            val name = cols.getOrNull(4)?.ifBlank { null } ?: symbol

            val cleanTicker = symbol
                .removePrefix("KLSE:")
                .removeSuffix(".KL")
                .removePrefix("NASDAQ:")
                .removePrefix("NYSE:")

            newWatchlist.add(
                FinanceTicker(
                    symbol = symbol,
                    tickerDisplay = cleanTicker,
                    name = name,
                    price = price,
                    change = change,
                    changePercent = changePercent,
                    currency = "MYR",
                    quoteUrl = googleQuoteUrl(symbol)
                )
            )

            // Also update any matching local holdings with current live price from sheet
            for (i in holdingsList.indices) {
                val h = holdingsList[i]
                if (h.symbol.equals(symbol, ignoreCase = true) ||
                    h.symbol.equals(cleanTicker, ignoreCase = true) ||
                    h.symbol.equals(rawSymbol, ignoreCase = true)
                ) {
                    if (price > 0.0) {
                        holdingsList[i] = h.copy(currentPrice = price)
                    }
                }
            }
        }

        if (newWatchlist.isNotEmpty()) {
            watchlistItems.clear()
            watchlistItems.addAll(newWatchlist)
        }
    }

    fun openQuote(context: Context, ticker: FinanceTicker) {
        openQuoteUrl(context, ticker.quoteUrl)
    }

    fun openQuoteUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {}
    }

    private fun evaluateState() {
        if (holdingsList.isEmpty() && watchlistItems.isEmpty() && sheetUrlConfigured.isBlank()) {
            _state.value = WidgetState.NeedsSetup
        } else {
            _state.value = WidgetState.Ready(data = buildData(), updatedAt = System.currentTimeMillis())
        }
    }

    @Synchronized private fun buildData(): FinanceData {
        val groups = holdingsList.groupBy { it.groupName }
        val accounts = groups.map { (groupName, list) ->
            val totals = portfolioTotals(list)
            PortfolioAccount(
                name = groupName,
                value = totals.value,
                change = totals.change ?: 0.0,
                changePercent = totals.changePercent ?: 0.0,
                currency = "MYR"
            )
        }
        val coins = coinPricing?.let { c ->
            c.copy(holdingIds = c.holdingIds.filterTo(mutableSetOf()) { id -> holdingsList.any { it.id == id } })
        }?.takeIf { it.holdingIds.isNotEmpty() }
        return FinanceData(
            holdings = holdingsList.toList(),
            portfolios = accounts,
            watchlist = watchlistItems.toList(),
            sheetConnected = sheetUrlConfigured.isNotBlank(),
            sheetUrl = sheetUrlConfigured,
            sheetSyncedAt = sheetSyncedAt,
            coins = coins
        )
    }

    @Synchronized private fun handleFailure(revision: Long, message: String) {
        if (revision != sheetRevision || _state.value is WidgetState.Stale) return
        _state.value = WidgetState.Error(message)
    }

    private fun loadSavedData(context: Context) {
        isStorageLocked = false
        val store = SharedPrefsStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
        val cipher = KeystoreSecretsManager.fieldCipher

        val sheet = SecureFields.read(store, cipher, KEY_SHEET_URL_ENC, KEY_SHEET_URL)
        val holdings = SecureFields.read(store, cipher, KEY_HOLDINGS_ENC, KEY_HOLDINGS_JSON)
        if (sheet !is SecureRead.Value || holdings !is SecureRead.Value) {
            lockStorage("saved portfolio can't be decrypted")
            return
        }

        try {
            val loaded = mutableListOf<FinanceHolding>()
            val holdingsStr = holdings.text
            if (!holdingsStr.isNullOrBlank()) {
                val arr = JSONArray(holdingsStr)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    loaded.add(
                        FinanceHolding(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            symbol = obj.optString("symbol"),
                            name = obj.optString("name"),
                            shares = obj.optDouble("shares", 0.0),
                            averageCost = obj.optDouble("averageCost", 0.0),
                            currentPrice = obj.optDouble("currentPrice", 0.0),
                            currency = obj.optString("currency", "MYR"),
                            groupName = obj.optString("groupName", "portfolio")
                        )
                    )
                }
            }
            holdingsList.clear()
            holdingsList.addAll(loaded)
            val url = sheet.text.orEmpty()
            if (url != sheetUrlConfigured) replaceSheet(url)
            isLoaded = true
        } catch (e: Exception) {
            // JSONException messages quote the input, so log the type only (hard rule 6).
            lockStorage("saved portfolio can't be parsed: ${e.javaClass.simpleName}")
        }
    }

    private fun lockStorage(reason: String) {
        Log.w(TAG, reason)
        isStorageLocked = true
        holdingsList.clear()
        watchlistItems.clear()
        replaceSheet("")
        _state.value = WidgetState.Error(UNLOCK_FAILED_MESSAGE)
    }

    private fun saveData(
        context: Context?,
        holdings: List<FinanceHolding> = holdingsList,
        sheetUrl: String = sheetUrlConfigured,
        restoring: Boolean = false,
    ): Boolean {
        if (!mayWrite(isLoaded, isStorageLocked)) {
            Log.w(TAG, "Not saving: the saved portfolio hasn't been read yet")
            return false
        }
        return try {
            if (persist != null) return persist(holdings, sheetUrl)
            if (context == null) return false
            val arr = JSONArray()
            for (h in holdings) {
                val obj = JSONObject().apply {
                    put("id", h.id)
                    put("symbol", h.symbol)
                    put("name", h.name)
                    put("shares", h.shares)
                    put("averageCost", h.averageCost)
                    put("currentPrice", h.currentPrice)
                    put("currency", h.currency)
                    put("groupName", h.groupName)
                }
                arr.put(obj)
            }

            val store = SharedPrefsStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
            val cipher = KeystoreSecretsManager.fieldCipher
            val fields = mapOf(
                KEY_HOLDINGS_ENC to cipher.encrypt(arr.toString()),
                KEY_SHEET_URL_ENC to sheetUrl.takeIf { it.isNotEmpty() }?.let(cipher::encrypt),
                KEY_HOLDINGS_JSON to null,
                KEY_SHEET_URL to null
            )
            commitFields(store, fields) { true }
        } catch (e: RollbackFailed) {
            if (restoring) throw e
            false
        } catch (e: Exception) {
            if (context != null) Log.w(TAG, "Couldn't save finance data: ${e.javaClass.simpleName}")
            false
        }
    }
}
