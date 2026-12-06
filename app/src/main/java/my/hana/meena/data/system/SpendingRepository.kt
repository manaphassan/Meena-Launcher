package my.hana.meena.data.system

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import my.hana.meena.ui.widgets.RefreshPolicy
import my.hana.meena.ui.widgets.WidgetSpec
import my.hana.meena.ui.widgets.WidgetState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Serializable
data class SpendingTransaction(
    val id: String,
    val bank: String,
    val bankCode: String,
    val merchant: String,
    val channel: String,
    val amount: Double,
    val timestamp: Long,
    val formattedTime: String,
    val category: String = "other",
    val monthKey: String = ""
)

/** Monthly spending summary computed from stored transactions. */
data class SpendingMonth(
    val monthKey: String,
    val total: Double,
    val count: Int,
    val byCategory: Map<String, Double>,
    val topMerchants: List<Pair<String, Double>>
)

/** Time period for spending views. */
enum class SpendingPeriod { DAY, WEEK, MONTH, YEAR }

/** Generic spending summary that works for any period. */
data class SpendingSummary(
    val periodKey: String,
    val periodLabel: String,
    val total: Double,
    val count: Int,
    val byCategory: Map<String, Double>,
    val topMerchants: List<Pair<String, Double>>
)

/** Rule-based category detection from merchant names. */
object SpendingCategory {
    private val FOOD = listOf(
        "grab food", "foodpanda", "shopee food", "mcd", "mcdonald", "kfc", "starbucks",
        "restaurant", "cafe", "bakery", "pizza", "burger", "nasi", "ayam", "sushi",
        "chatime", "tealive", "subway", "domino", "kenny rogers", "secret recipe",
        "mamak", "kopitiam", "old town", "zus coffee", "dunkin"
    )
    private val TRANSPORT = listOf(
        "grab", "myrapid", "touch n go", "tng", "parking", "petrol", "shell",
        "petronas", "caltex", "toll", "lrt", "mrt", "ktm", "bus", "taxi", "fuel"
    )
    private val SHOPPING = listOf(
        "shopee", "lazada", "amazon", "mr diy", "uniqlo", "h&m", "daiso",
        "watsons", "guardian", "aeon", "mydin", "tesco", "lotus", "ikea",
        "decathlon", "popular"
    )
    private val TRANSFER = listOf(
        "duitnow", "transfer", "to account", "ibg", "instant transfer"
    )
    private val BILLS = listOf(
        "tenaga", "tnb", "air selangor", "unifi", "celcom", "digi", "maxis",
        "astro", "netflix", "spotify", "insurance", "takaful", "loan", "instalment"
    )

    fun detect(merchant: String): String {
        val lower = merchant.lowercase()
        return when {
            FOOD.any { lower.contains(it) } -> "food"
            TRANSPORT.any { lower.contains(it) } -> "transport"
            SHOPPING.any { lower.contains(it) } -> "shopping"
            TRANSFER.any { lower.contains(it) } -> "transfer"
            BILLS.any { lower.contains(it) } -> "bills"
            else -> "other"
        }
    }
}

object SpendingRepository : WidgetSpec<List<SpendingTransaction>> {
    override val id = "widget-spending-summary"
    override val title = "spending"
    override val source = "Bank Notifications"
    override val refreshPolicy = RefreshPolicy.MANUAL
    override val defaultRefreshMinutes = 0

    private const val PREFS_NAME = "meena_spending"
    private const val KEY_ENC = "spending_enc"
    private const val KEY_PLAIN = "spending_plain"
    private const val KEY_BUDGET_ENC = "budget_enc"
    private const val KEY_BUDGET_PLAIN = "budget_plain"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.US)
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val weekFormat = SimpleDateFormat("yyyy-'W'ww", Locale.US)
    private val yearFormat = SimpleDateFormat("yyyy", Locale.US)
    private val dayLabelFormat = SimpleDateFormat("EEE, d MMM", Locale.US)
    private val weekLabelFormat = SimpleDateFormat("d MMM", Locale.US)
    private val monthLabelFormat = SimpleDateFormat("MMM yyyy", Locale.US)

    // Allowed banking and payment apps (strictly allowlisted)
    val BANK_ALLOWLIST = mapOf(
        // Malaysia
        "com.maybank2u.life" to Triple("Maybank MAE", "M", "DuitNow / QR"),
        "com.v2u" to Triple("Maybank2u", "M", "Maybank Debit"),
        "my.com.tngdigital.ewallet" to Triple("TNG eWallet", "T", "TNG eWallet"),
        "com.cimb.octo" to Triple("CIMB Octo", "C", "CIMB Mastercard"),
        "com.cimb.cimbclicks" to Triple("CIMB Clicks", "C", "CIMB Clicks"),
        "com.publicbank.pbe" to Triple("Public Bank", "P", "PB Online"),
        "com.publicbank.myentp" to Triple("PB engage", "P", "PB engage"),
        "com.rhb.mobile" to Triple("RHB Mobile", "R", "RHB Pay"),
        "com.bankislam.mobile" to Triple("Bank Islam", "B", "Bank Islam"),
        "com.ambank.ambankmobile" to Triple("AmOnline", "A", "AmOnline"),
        "com.ocbc.mobile" to Triple("OCBC Malaysia", "O", "OCBC Pay"),
        "com.uob.mighty.my" to Triple("UOB TMRW", "U", "UOB TMRW"),
        // International payment apps
        "com.grabtaxi.passenger" to Triple("GrabPay", "G", "GrabPay"),
        "com.google.android.apps.walletnfcrel" to Triple("Google Wallet", "W", "Google Pay"),
        "com.paypal.android.p2pmobile" to Triple("PayPal", "PP", "PayPal"),
        "com.squareup.cash" to Triple("Cash App", "CA", "Cash App"),
        "com.venmo" to Triple("Venmo", "V", "Venmo"),
        "com.wise.android" to Triple("Wise", "WI", "Wise"),
        "com.revolut.revolut" to Triple("Revolut", "RV", "Revolut"),
        // International banks
        "com.chase.sig.android" to Triple("Chase", "CH", "Chase"),
        "com.wf.wellsfargomobile" to Triple("Wells Fargo", "WF", "Wells Fargo"),
        "com.infonow.bofa" to Triple("Bank of America", "BA", "Bank of America"),
        "com.citi.citimobile" to Triple("Citi", "CI", "Citi"),
        "com.barclays.android.barclaysmobilebanking" to Triple("Barclays", "BK", "Barclays"),
        "com.grppl.android.shell.BOS" to Triple("Bank of Scotland", "BS", "Bank of Scotland"),
        "com.grppl.android.shell.halifax" to Triple("Halifax", "HF", "Halifax"),
        "com.starlingbank.android" to Triple("Starling", "ST", "Starling"),
        "com.monzo.android" to Triple("Monzo", "MZ", "Monzo"),
        "au.com.commbank.netbank" to Triple("CommBank", "CB", "CommBank"),
        "au.com.nab.mobile" to Triple("NAB", "NB", "NAB"),
        "com.anz.android.gomoney" to Triple("ANZ", "AZ", "ANZ"),
        "sg.com.dbs.dbsmbanking" to Triple("DBS", "DB", "DBS"),
        "com.ocbc.mobile.sg" to Triple("OCBC SG", "OS", "OCBC")
    )

    var isOptedIn: Boolean = false
        set(value) {
            field = value
            if (!value) {
                _transactionsFlow.value = WidgetState.NeedsSetup
            } else if (_transactionsFlow.value is WidgetState.NeedsSetup) {
                _transactionsFlow.value = if (_allTransactions.isEmpty()) WidgetState.Empty
                    else WidgetState.Ready(_allTransactions, System.currentTimeMillis())
            }
        }

    private val _transactionsFlow = MutableStateFlow<WidgetState<List<SpendingTransaction>>>(WidgetState.NeedsSetup)
    val state: StateFlow<WidgetState<List<SpendingTransaction>>> = _transactionsFlow.asStateFlow()

    /** All transactions ever recorded, newest first. Loaded from encrypted storage on init. */
    private var _allTransactions: List<SpendingTransaction> = emptyList()

    @Volatile private var loaded = false

    override fun fetchInitialState(): WidgetState<List<SpendingTransaction>> = _transactionsFlow.value
    override suspend fun refresh(): WidgetState<List<SpendingTransaction>> = _transactionsFlow.value

    private fun store(context: Context) =
        SharedPrefsStore(context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    /** Load saved transactions from encrypted storage. Call once from the activity. */
    fun load(context: Context) {
        if (loaded) return
        scope.launch {
            when (val read = SecureFields.read(store(context), KeystoreSecretsManager.fieldCipher, KEY_ENC, KEY_PLAIN)) {
                is SecureRead.Value -> {
                    val list = read.text?.let { decode(it) }.orEmpty()
                    _allTransactions = list
                    if (isOptedIn && list.isNotEmpty()) {
                        _transactionsFlow.value = WidgetState.Ready(list, System.currentTimeMillis())
                    }
                }
                SecureRead.Unreadable -> { /* can't decrypt; start fresh */ }
            }
            loaded = true
        }
    }

    private fun save(context: Context) {
        scope.launch {
            SecureFields.write(
                store(context), KeystoreSecretsManager.fieldCipher,
                KEY_ENC, KEY_PLAIN, encode(_allTransactions)
            )
        }
    }

    private fun encode(txs: List<SpendingTransaction>): String =
        json.encodeToString(ListSerializer(SpendingTransaction.serializer()), txs)

    private fun decode(saved: String): List<SpendingTransaction>? =
        runCatching { json.decodeFromString(ListSerializer(SpendingTransaction.serializer()), saved) }.getOrNull()

    /** Export all transactions as a JSON string for backup. */
    fun exportJson(): String = encode(_allTransactions)

    /** Import transactions from a JSON backup string, merging with existing. */
    fun importJson(context: Context, jsonString: String) {
        val imported = decode(jsonString) ?: return
        val existingIds = _allTransactions.map { it.id }.toSet()
        val newOnes = imported.filter { it.id !in existingIds }
        if (newOnes.isEmpty()) return
        _allTransactions = (_allTransactions + newOnes).sortedByDescending { it.timestamp }
        _transactionsFlow.value = WidgetState.Ready(_allTransactions, System.currentTimeMillis())
        save(context)
    }

    /** Export all transactions as CSV for spreadsheet import. */
    fun exportCsv(): String {
        val header = "date,time,bank,merchant,channel,category,amount"
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val rows = _allTransactions.map { tx ->
            val date = dateFormat.format(Date(tx.timestamp))
            val merchant = tx.merchant.replace(",", ";")
            val channel = tx.channel.replace(",", ";")
            "$date,${tx.formattedTime},${tx.bank},${merchant},${channel},${tx.category},${tx.amount}"
        }
        return (listOf(header) + rows).joinToString("\n")
    }

    fun addTransaction(
        context: Context? = null,
        bank: String,
        bankCode: String,
        merchant: String,
        channel: String,
        amount: Double
    ) {
        val now = System.currentTimeMillis()
        val newTx = SpendingTransaction(
            id = "tx-$now",
            bank = bank,
            bankCode = bankCode,
            merchant = merchant,
            channel = channel,
            amount = amount,
            timestamp = now,
            formattedTime = timeFormat.format(Date(now)),
            category = SpendingCategory.detect(merchant),
            monthKey = monthFormat.format(Date(now))
        )
        _allTransactions = listOf(newTx) + _allTransactions
        _transactionsFlow.value = WidgetState.Ready(_allTransactions, now)
        if (context != null) save(context)
    }

    /** Remove a transaction by ID. Returns true if found and removed. */
    fun deleteTransaction(context: Context? = null, id: String): Boolean {
        val before = _allTransactions.size
        _allTransactions = _allTransactions.filter { it.id != id }
        if (_allTransactions.size == before) return false
        val now = System.currentTimeMillis()
        _transactionsFlow.value = if (_allTransactions.isEmpty()) WidgetState.Empty
            else WidgetState.Ready(_allTransactions, now)
        if (context != null) save(context)
        return true
    }

    /** Update the category of a transaction. Returns true if found. */
    fun recategorise(context: Context? = null, id: String, newCategory: String): Boolean {
        val idx = _allTransactions.indexOfFirst { it.id == id }
        if (idx == -1) return false
        val tx = _allTransactions[idx]
        val updated = tx.copy(category = newCategory)
        _allTransactions = _allTransactions.toMutableList().also { it[idx] = updated }
        _transactionsFlow.value = WidgetState.Ready(_allTransactions, System.currentTimeMillis())
        if (context != null) save(context)
        return true
    }

    // --- Monthly summaries ---

    fun thisMonthKey(): String = monthFormat.format(Date())

    fun monthSummary(monthKey: String): SpendingMonth {
        val txs = _allTransactions.filter { it.monthKey == monthKey }
        val byCategory = txs.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val topMerchants = txs.groupBy { it.merchant.lowercase() }
            .mapValues { (_, v) -> v.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }
        return SpendingMonth(
            monthKey = monthKey,
            total = txs.sumOf { it.amount },
            count = txs.size,
            byCategory = byCategory,
            topMerchants = topMerchants
        )
    }

    fun recentMonths(n: Int): List<SpendingMonth> {
        val cal = Calendar.getInstance()
        return (0 until n).map { offset ->
            cal.time = Date()
            cal.add(Calendar.MONTH, -offset)
            val key = monthFormat.format(cal.time)
            monthSummary(key)
        }
    }

    fun thisMonthVsLast(): Double {
        val thisMonth = monthSummary(thisMonthKey()).total
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, -1)
        val lastMonth = monthSummary(monthFormat.format(cal.time)).total
        return if (lastMonth > 0) ((thisMonth - lastMonth) / lastMonth) * 100.0 else 0.0
    }

    // --- Multi-period summaries ---

    fun todayKey(): String = dayFormat.format(Date())

    fun thisWeekKey(): String = weekFormat.format(Date())

    fun thisYearKey(): String = yearFormat.format(Date())

    /** Get the period key for "now" given a period type. */
    fun currentKey(period: SpendingPeriod): String = when (period) {
        SpendingPeriod.DAY -> todayKey()
        SpendingPeriod.WEEK -> thisWeekKey()
        SpendingPeriod.MONTH -> thisMonthKey()
        SpendingPeriod.YEAR -> thisYearKey()
    }

    /** Navigate to prev/next period. offset = -1 for previous, +1 for next. */
    fun navigatePeriod(period: SpendingPeriod, currentKey: String, offset: Int): String {
        val cal = Calendar.getInstance()
        when (period) {
            SpendingPeriod.DAY -> {
                dayFormat.parse(currentKey)?.let { cal.time = it }
                cal.add(Calendar.DAY_OF_YEAR, offset)
                return dayFormat.format(cal.time)
            }
            SpendingPeriod.WEEK -> {
                // Parse "yyyy-Www" format
                val parts = currentKey.replace("W", "").split("-")
                if (parts.size == 2) {
                    cal.set(Calendar.YEAR, parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR))
                    cal.set(Calendar.WEEK_OF_YEAR, parts[1].toIntOrNull() ?: 1)
                    cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                }
                cal.add(Calendar.WEEK_OF_YEAR, offset)
                return weekFormat.format(cal.time)
            }
            SpendingPeriod.MONTH -> {
                monthFormat.parse(currentKey)?.let { cal.time = it }
                cal.add(Calendar.MONTH, offset)
                return monthFormat.format(cal.time)
            }
            SpendingPeriod.YEAR -> {
                cal.set(Calendar.YEAR, currentKey.toIntOrNull() ?: cal.get(Calendar.YEAR))
                cal.add(Calendar.YEAR, offset)
                return yearFormat.format(cal.time)
            }
        }
    }

    /** Human-readable label for a period key. */
    fun periodLabel(period: SpendingPeriod, key: String): String {
        return when (period) {
            SpendingPeriod.DAY -> {
                dayFormat.parse(key)?.let { dayLabelFormat.format(it) } ?: key
            }
            SpendingPeriod.WEEK -> {
                // Show "2 dec – 8 dec" style
                val cal = Calendar.getInstance()
                val parts = key.replace("W", "").split("-")
                if (parts.size == 2) {
                    cal.set(Calendar.YEAR, parts[0].toIntOrNull() ?: cal.get(Calendar.YEAR))
                    cal.set(Calendar.WEEK_OF_YEAR, parts[1].toIntOrNull() ?: 1)
                    cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
                    val start = weekLabelFormat.format(cal.time).lowercase()
                    cal.add(Calendar.DAY_OF_YEAR, 6)
                    val end = weekLabelFormat.format(cal.time).lowercase()
                    "$start – $end"
                } else key
            }
            SpendingPeriod.MONTH -> {
                monthFormat.parse(key)?.let { monthLabelFormat.format(it).lowercase() } ?: key
            }
            SpendingPeriod.YEAR -> key
        }
    }

    /** Filter transactions for a specific period key. */
    fun transactionsForPeriod(period: SpendingPeriod, key: String): List<SpendingTransaction> {
        return _allTransactions.filter { tx ->
            when (period) {
                SpendingPeriod.DAY -> dayFormat.format(Date(tx.timestamp)) == key
                SpendingPeriod.WEEK -> weekFormat.format(Date(tx.timestamp)) == key
                SpendingPeriod.MONTH -> tx.monthKey == key
                SpendingPeriod.YEAR -> yearFormat.format(Date(tx.timestamp)) == key
            }
        }
    }

    /** Build a summary for any period. */
    fun periodSummary(period: SpendingPeriod, key: String): SpendingSummary {
        val txs = transactionsForPeriod(period, key)
        val byCategory = txs.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amount } }
        val topMerchants = txs.groupBy { it.merchant.lowercase() }
            .mapValues { (_, v) -> v.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }
        return SpendingSummary(
            periodKey = key,
            periodLabel = periodLabel(period, key),
            total = txs.sumOf { it.amount },
            count = txs.size,
            byCategory = byCategory,
            topMerchants = topMerchants
        )
    }

    /** Recent summaries for a period type (e.g. last 7 days, last 6 weeks, etc.). */
    fun recentSummaries(period: SpendingPeriod, count: Int): List<SpendingSummary> {
        val currentKey = currentKey(period)
        return (0 until count).map { offset ->
            val key = navigatePeriod(period, currentKey, -offset)
            periodSummary(period, key)
        }
    }

    /** Percentage change vs previous period. */
    fun vsLastPeriod(period: SpendingPeriod, key: String): Double {
        val current = periodSummary(period, key).total
        val prevKey = navigatePeriod(period, key, -1)
        val previous = periodSummary(period, prevKey).total
        return if (previous > 0) ((current - previous) / previous) * 100.0 else 0.0
    }

    fun parseAndRecordFromNotification(context: Context? = null, packageName: String, title: String, text: String): Boolean {
        if (!isOptedIn) return false

        val matchedBank = BANK_ALLOWLIST.entries.firstOrNull { (pkg, _) ->
            packageName.equals(pkg, ignoreCase = true)
        }?.value ?: return false

        // Match common currency symbols and codes worldwide
        val regex = Regex("""(?:RM|MYR|USD|EUR|GBP|SGD|AUD|CAD|JPY|INR|IDR|THB|PHP|KRW|CNY|HKD|TWD|NZD|CHF|SEK|NOK|DKK|AED|SAR|QAR|BRL|ZAR|TRY|PLN|CZK|HUF|RON|BGN|\$|\u00a3|\u20ac|\u00a5|\u20b9|\u20a9|\u20ba|\u20b1)\s*([0-9,]+(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
        val match = regex.find("$title $text") ?: return false
        val amount = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return false

        val (bank, bankCode, channel) = matchedBank

        var merchant = "Card Transaction"
        val atIndex = text.indexOf("at ", ignoreCase = true)
        val toIndex = text.indexOf("to ", ignoreCase = true)
        if (atIndex != -1) {
            val candidate = text.substring(atIndex + 3).split(Regex("[.,\n]")).firstOrNull()?.trim()
            if (!candidate.isNullOrBlank()) merchant = candidate.take(32)
        } else if (toIndex != -1) {
            val candidate = text.substring(toIndex + 3).split(Regex("[.,\n]")).firstOrNull()?.trim()
            if (!candidate.isNullOrBlank()) merchant = candidate.take(32)
        }

        addTransaction(
            context = context,
            bank = bank,
            bankCode = bankCode,
            merchant = merchant,
            channel = channel,
            amount = amount
        )
        return true
    }

    // --- Budget ---

    /** Category budgets: category name → monthly limit. Stored encrypted. */
    private var _budgets: Map<String, Double> = emptyMap()
    @Volatile private var budgetsLoaded = false

    fun loadBudgets(context: Context) {
        if (budgetsLoaded) return
        scope.launch {
            when (val read = SecureFields.read(store(context), KeystoreSecretsManager.fieldCipher, KEY_BUDGET_ENC, KEY_BUDGET_PLAIN)) {
                is SecureRead.Value -> {
                    val text = read.text
                    if (!text.isNullOrBlank()) {
                        _budgets = runCatching {
                            json.decodeFromString(budgetSerializer, text)
                        }.getOrDefault(emptyMap())
                    }
                }
                SecureRead.Unreadable -> { /* start fresh */ }
            }
            budgetsLoaded = true
        }
    }

    internal val budgetSerializer = MapSerializer(String.serializer(), Double.serializer())

    private fun saveBudgets(context: Context) {
        scope.launch {
            SecureFields.write(
                store(context), KeystoreSecretsManager.fieldCipher,
                KEY_BUDGET_ENC, KEY_BUDGET_PLAIN,
                json.encodeToString(budgetSerializer, _budgets)
            )
        }
    }

    /** Get all budgets. */
    fun budgets(): Map<String, Double> = _budgets

    /** Import budgets from a JSON backup string, merging with existing. */
    fun importBudgets(context: Context, jsonString: String) {
        val imported = runCatching {
            json.decodeFromString(budgetSerializer, jsonString)
        }.getOrNull() ?: return
        _budgets = _budgets + imported
        budgetsLoaded = true
        saveBudgets(context)
    }

    /** Set a monthly budget for a category. 0 or negative removes it. */
    fun setBudget(context: Context, category: String, limit: Double) {
        _budgets = if (limit > 0) {
            _budgets + (category to limit)
        } else {
            _budgets - category
        }
        saveBudgets(context)
    }

    /** Get remaining budget for a category in the current month. Null if no budget set. */
    fun budgetRemaining(category: String): Double? {
        val limit = _budgets[category] ?: return null
        val monthKey = thisMonthKey()
        val spent = _allTransactions
            .filter { it.monthKey == monthKey && it.category == category }
            .sumOf { it.amount }
        return limit - spent
    }

    /** Get budget progress for a category: Pair(spent, limit). Null if no budget set. */
    fun budgetProgress(category: String): Pair<Double, Double>? {
        val limit = _budgets[category] ?: return null
        val monthKey = thisMonthKey()
        val spent = _allTransactions
            .filter { it.monthKey == monthKey && it.category == category }
            .sumOf { it.amount }
        return spent to limit
    }

    /** All categories that have ever been used. */
    fun allCategories(): List<String> {
        return _allTransactions.map { it.category }.distinct().sorted()
    }

    // --- Recurring transaction detection ---

    /**
     * A recurring transaction: same merchant appears in multiple months with similar amounts.
     * Amount tolerance: within 20% of the median.
     */
    data class RecurringTransaction(
        val merchant: String,
        val category: String,
        val medianAmount: Double,
        val frequency: Int,
        val monthsActive: Int,
        val lastSeen: Long
    )

    /** Detect recurring transactions by looking for merchants that appear across 2+ months. */
    fun detectRecurring(): List<RecurringTransaction> {
        val byMerchant = _allTransactions.groupBy { it.merchant.lowercase() }
        return byMerchant.mapNotNull { (merchant, txs) ->
            if (txs.size < 2) return@mapNotNull null
            val months = txs.map { it.monthKey }.distinct()
            if (months.size < 2) return@mapNotNull null
            val amounts = txs.map { it.amount }.sorted()
            val median = amounts[amounts.size / 2]
            // Check if amounts are consistent (within 20% of median)
            val consistent = amounts.all { kotlin.math.abs(it - median) / median < 0.20 }
            if (!consistent && amounts.size > 3) return@mapNotNull null
            RecurringTransaction(
                merchant = merchant,
                category = txs.first().category,
                medianAmount = median,
                frequency = txs.size,
                monthsActive = months.size,
                lastSeen = txs.maxOf { it.timestamp }
            )
        }.sortedByDescending { it.frequency }
    }

    /** Total monthly fixed spending (sum of median amounts of recurring transactions). */
    fun fixedMonthlySpending(): Double {
        return detectRecurring().sumOf { it.medianAmount }
    }

    /** Total monthly variable spending (this month's total minus fixed spending). */
    fun variableMonthlySpending(): Double {
        val total = monthSummary(thisMonthKey()).total
        return (total - fixedMonthlySpending()).coerceAtLeast(0.0)
    }
}

