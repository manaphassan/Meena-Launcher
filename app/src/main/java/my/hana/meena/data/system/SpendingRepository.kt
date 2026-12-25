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
import java.util.GregorianCalendar
import java.util.Locale
import java.util.UUID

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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val yearFormat = SimpleDateFormat("yyyy", Locale.US)
    private val dayLabelFormat = SimpleDateFormat("EEE, d MMM", Locale.US)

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

    private val storage = SpendingStorage(KeystoreSecretsManager.fieldCipher)
    private val _allTransactions get() = storage.transactions
    val state = storage.state
    var isOptedIn: Boolean
        get() = storage.isOptedIn
        set(value) { storage.isOptedIn = value }

    override fun fetchInitialState(): WidgetState<List<SpendingTransaction>> = state.value
    override suspend fun refresh(): WidgetState<List<SpendingTransaction>> = state.value

    private fun store(context: Context) =
        SharedPrefsStore(context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    fun load(context: Context) {
        scope.launch { storage.load(store(context)) }
    }

    internal fun hasTransactions(raw: String) = storage.hasTransactions(raw)
    fun validTransactionsJson(raw: String): Boolean = storage.validTransactionsJson(raw)
    fun validBudgetsJson(raw: String): Boolean = storage.validBudgetsJson(raw)
    fun exportJson(): String = storage.exportJson()
    internal fun jsonParts(maxBytes: Int) = storage.jsonParts(maxBytes)
    fun importJson(context: Context, jsonString: String): Boolean = storage.importJson(store(context), jsonString)
    fun exportCsv(): String = storage.exportCsv()

    fun addTransaction(
        context: Context? = null,
        bank: String,
        bankCode: String,
        merchant: String,
        channel: String,
        amount: Double,
        transactionId: String? = null
    ): Boolean = storage.add(context?.let(::store), bank, bankCode, merchant, channel, amount, transactionId)

    fun deleteTransaction(context: Context? = null, id: String): Boolean =
        storage.edit(context?.let(::store)) { rows ->
            val index = rows.indexOfFirst { it.id == id }
            if (index < 0) null else rows.toMutableList().apply { removeAt(index) }
        }

    fun recategorise(context: Context? = null, id: String, newCategory: String): Boolean =
        storage.edit(context?.let(::store)) { rows ->
            val index = rows.indexOfFirst { it.id == id }
            if (index < 0) null else rows.toMutableList().apply { this[index] = rows[index].copy(category = newCategory) }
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

    private fun weekCalendar() = GregorianCalendar(Locale.US).apply {
        firstDayOfWeek = Calendar.MONDAY
        minimalDaysInFirstWeek = 4
    }

    // ISO weeks belong to the year of their Thursday. Week one contains January 4.
    private fun Calendar.weekKey(): String {
        val daysSinceMonday = (get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
        add(Calendar.DAY_OF_MONTH, 3 - daysSinceMonday)
        return "%04d-W%02d".format(Locale.US, get(Calendar.YEAR), get(Calendar.WEEK_OF_YEAR))
    }

    private fun weekStart(key: String): Calendar? {
        val year = key.substringBefore("-W").toIntOrNull() ?: return null
        val week = key.substringAfter("-W", "").toIntOrNull() ?: return null
        if (week !in 1..53) return null
        return weekCalendar().apply {
            clear()
            set(year, Calendar.JANUARY, 4)
            val daysSinceMonday = (get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
            add(Calendar.DAY_OF_MONTH, 7 * (week - 1) - daysSinceMonday)
        }
    }

    internal fun weekRange(key: String): LongRange {
        val monday = weekStart(key) ?: return LongRange.EMPTY
        val start = monday.timeInMillis
        monday.add(Calendar.DAY_OF_MONTH, 7)
        return start until monday.timeInMillis
    }

    fun thisWeekKey(): String = weekCalendar().weekKey()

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
                val monday = weekStart(currentKey) ?: return currentKey
                monday.add(Calendar.WEEK_OF_YEAR, offset)
                return monday.weekKey()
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
                val range = weekRange(key)
                if (range.isEmpty()) return key
                val format = SimpleDateFormat("d MMM", Locale.US)
                "${format.format(Date(range.first))} – ${format.format(Date(range.last))}".lowercase()
            }
            SpendingPeriod.MONTH -> {
                monthFormat.parse(key)?.let { monthLabelFormat.format(it).lowercase() } ?: key
            }
            SpendingPeriod.YEAR -> key
        }
    }

    /** Filter transactions for a specific period key. */
    fun transactionsForPeriod(period: SpendingPeriod, key: String): List<SpendingTransaction> {
        val week = if (period == SpendingPeriod.WEEK) weekRange(key) else LongRange.EMPTY
        return _allTransactions.filter { tx ->
            when (period) {
                SpendingPeriod.DAY -> dayFormat.format(Date(tx.timestamp)) == key
                SpendingPeriod.WEEK -> tx.timestamp in week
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

    private val excluded = Regex(
        """\b(?:balance|received|credited|refund\w*|revers\w*|declin\w*|denied|failed|unsuccessful|pending|request\w*|cancel\w*|otp|due|scheduled|reminder|cashback|not|attempt\w*|expired)\b""",
        RegexOption.IGNORE_CASE
    )
    private val outgoing = Regex(
        """\b(?:you (?:have )?(?:paid|spent|sent|transferred)|debited|payment (?:successful|completed|made)|successful (?:card )?purchase|purchase successful|paid (?:at|to)|anda (?:telah )?(?:membayar|memindahkan))\b""",
        RegexOption.IGNORE_CASE
    )
    private val money = Regex(
        """(?<![\p{L}\d])([a-z]{3}|rm|rp|[£€₹₩₱฿₺])\s*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(\.[0-9]{1,2})?(?![\d\p{L}]|[.,]\d)""",
        RegexOption.IGNORE_CASE
    )
    private val currencies = mapOf("RM" to "MYR", "RP" to "IDR", "£" to "GBP", "€" to "EUR",
        "₹" to "INR", "₩" to "KRW", "₱" to "PHP", "฿" to "THB", "₺" to "TRY")
    private val merchantPattern = Regex("""\b(?:at|to)\s+([^.,\n]+)""", RegexOption.IGNORE_CASE)

    fun parseAndRecordFromNotification(
        context: Context? = null, packageName: String, title: String, text: String,
        currencyCode: String = "MYR", transactionId: String? = null
    ): Boolean {
        if (!isOptedIn) return false
        val (bank, bankCode, channel) = BANK_ALLOWLIST.entries.firstOrNull {
            it.key.equals(packageName, ignoreCase = true)
        }?.value ?: return false
        val message = "$title $text"
        if (excluded.containsMatchIn(message) || !outgoing.containsMatchIn(message)) return false
        // Never infer a currency from ambiguous dollar or yen symbols, or combine two amounts.
        if ('$' in message || '¥' in message) return false
        val match = money.findAll(message).singleOrNull() ?: return false
        val unit = match.groupValues[1].uppercase(Locale.ROOT)
        if (!currencyCode.equals(currencies[unit] ?: unit, ignoreCase = true)) return false
        val amount = (match.groupValues[2].replace(",", "") + match.groupValues[3]).toDoubleOrNull() ?: return false
        val merchant = merchantPattern.find(text)?.groupValues?.get(1)?.trim()?.take(32)
            ?.takeIf { it.isNotBlank() } ?: bank
        return addTransaction(context, bank, bankCode, merchant, channel, amount, transactionId)
    }

    internal fun restore(context: Context, transactions: String?, budgets: String?, next: () -> Boolean) =
        storage.restore(store(context), transactions, budgets, next)

    internal fun loadForBackup(context: Context): Boolean {
        val prefs = store(context)
        return storage.load(prefs) && storage.loadBudgets(prefs)
    }

    // --- Budget ---

    internal val budgetSerializer = storage.budgetSerializer
    val budgetsFlow: StateFlow<Map<String, Double>> = storage.budgetsFlow
    fun budgets(): Map<String, Double> = budgetsFlow.value

    fun loadBudgets(context: Context) {
        scope.launch { storage.loadBudgets(store(context)) }
    }

    fun importBudgets(context: Context, jsonString: String): Boolean = storage.importBudgets(store(context), jsonString)

    fun setBudget(context: Context, category: String, limit: Double): Boolean =
        storage.setBudget(store(context), category, limit)

    /** Get remaining budget for a category in the current month. Null if no budget set. */
    fun budgetRemaining(category: String): Double? {
        val limit = budgets()[category] ?: return null
        val monthKey = thisMonthKey()
        val spent = _allTransactions
            .filter { it.monthKey == monthKey && it.category == category }
            .sumOf { it.amount }
        return limit - spent
    }

    /** Get budget progress for a category: Pair(spent, limit). Null if no budget set. */
    fun budgetProgress(category: String): Pair<Double, Double>? {
        val limit = budgets()[category] ?: return null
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

/** One monitor covers the initial read, merge, encrypted commit and publication. */
internal class SpendingStorage(private val cipher: FieldCipher) {
    private companion object {
        const val KEY_ENC = "spending_enc"
        const val KEY_PLAIN = "spending_plain"
        const val KEY_BUDGET_ENC = "budget_enc"
        const val KEY_BUDGET_PLAIN = "budget_plain"
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.US)
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)
    private val txSerializer = ListSerializer(SpendingTransaction.serializer())
    val budgetSerializer = MapSerializer(String.serializer(), Double.serializer())
    private val budgetState = MutableStateFlow<Map<String, Double>>(emptyMap())
    val budgetsFlow = budgetState.asStateFlow()
    private val budgetField = SavedField(KEY_BUDGET_ENC, KEY_BUDGET_PLAIN, emptyMap<String, Double>(), ::decodeBudgets)
    private val transactionField = SavedField(KEY_ENC, KEY_PLAIN, emptyList<SpendingTransaction>(), ::decode)

    @Volatile
    var isOptedIn: Boolean = false
        @Synchronized set(value) {
            if (field == value) return
            field = value
            publish(transactions)
        }

    private val _transactionsFlow = MutableStateFlow<WidgetState<List<SpendingTransaction>>>(WidgetState.NeedsSetup)
    val state: StateFlow<WidgetState<List<SpendingTransaction>>> = _transactionsFlow.asStateFlow()

    /** All transactions ever recorded, newest first. Loaded from encrypted storage on init. */
    @Volatile var transactions: List<SpendingTransaction> = emptyList()
        private set

    // Old releases used tx-<millisecond>. Preserve different purchases made in the same
    // millisecond, but keep the same identity across re-imports and category changes.
    private fun uniqueRows(rows: List<SpendingTransaction>): List<SpendingTransaction> {
        val byId = linkedMapOf<String, SpendingTransaction>()
        for (row in rows) {
            val existing = byId[row.id]
            if (existing == null) {
                byId[row.id] = row
            } else if (row.id == "tx-${row.timestamp}" && existing.copy(category = row.category) != row) {
                val identity = json.encodeToString(SpendingTransaction.serializer(), row.copy(category = ""))
                val id = "legacy-${UUID.nameUUIDFromBytes(identity.toByteArray())}"
                byId.putIfAbsent(id, row.copy(id = id))
            }
        }
        return byId.values.toList()
    }

    private fun decode(raw: String): List<SpendingTransaction>? = runCatching {
        val rows = json.decodeFromString(txSerializer, raw)
        require(rows.all { it.id.isNotBlank() && it.amount.isFinite() && it.amount >= 0 })
        uniqueRows(rows)
    }.getOrNull()

    private fun decodeBudgets(raw: String): Map<String, Double>? = runCatching {
        json.decodeFromString(budgetSerializer, raw)
    }.getOrNull()?.takeIf { limits -> limits.all { (key, value) -> key.isNotBlank() && value.isFinite() && value > 0 } }

    fun hasTransactions(raw: String) = decode(raw)?.isNotEmpty() == true
    fun validTransactionsJson(raw: String): Boolean = decode(raw) != null
    fun validBudgetsJson(raw: String): Boolean = decodeBudgets(raw) != null
    fun exportJson(): String = json.encodeToString(txSerializer, transactions)

    // Capture one immutable history so new notifications cannot shift part boundaries.
    fun jsonParts(maxBytes: Int): Sequence<String> {
        val rows = transactions
        return sequence {
            var part = StringBuilder("[")
            var bytes = 2 // brackets
            for (row in rows) {
                val encoded = json.encodeToString(SpendingTransaction.serializer(), row)
                val size = encoded.toByteArray().size
                if (size + 2 > maxBytes) throw FileTooLarge()
                if (bytes > 2 && bytes + 1 + size > maxBytes) {
                    yield(part.append(']').toString())
                    part = StringBuilder("[")
                    bytes = 2
                }
                if (bytes > 2) {
                    part.append(',')
                    bytes++
                }
                part.append(encoded)
                bytes += size
            }
            yield(part.append(']').toString())
        }
    }

    private inner class SavedField<T : Any>(
        private val enc: String,
        private val plain: String,
        private val empty: T,
        private val decode: (String) -> T?
    ) {
        private var lastEncrypted: String? = null

        fun read(store: PlainStore, current: T): T? {
            return try {
                val encrypted = store.get(enc)
                if (encrypted != null) {
                    if (encrypted == lastEncrypted) return current
                    val saved = cipher.decryptOrNull(encrypted)?.let(decode) ?: return null
                    lastEncrypted = encrypted
                    return saved
                }
                // Validate before SecureFields.read can migrate and erase the plain copy.
                val legacy = store.get(plain) ?: return if (lastEncrypted == null) empty else null
                val saved = decode(legacy) ?: return null
                SecureFields.read(store, cipher, enc, plain)
                lastEncrypted = store.get(enc)
                saved
            } catch (_: Exception) {
                null
            }
        }

        fun write(store: PlainStore, encoded: String): Boolean {
            if (!SecureFields.write(store, cipher, enc, plain, encoded)) return false
            lastEncrypted = store.get(enc)
            return true
        }
    }

    @Synchronized fun load(store: PlainStore): Boolean {
        val saved = transactionField.read(store, transactions) ?: return false
        if (saved != transactions) publish(saved)
        return true
    }

    private fun publish(rows: List<SpendingTransaction>) {
        transactions = rows
        _transactionsFlow.value = when {
            !isOptedIn -> WidgetState.NeedsSetup
            rows.isEmpty() -> WidgetState.Empty
            else -> WidgetState.Ready(rows, System.currentTimeMillis())
        }
    }

    @Synchronized fun edit(
        store: PlainStore?,
        change: (List<SpendingTransaction>) -> List<SpendingTransaction>?
    ): Boolean {
        if (store != null && !load(store)) return false
        val next = change(transactions) ?: return false
        if (next == transactions) return true
        if (store != null && !transactionField.write(store, json.encodeToString(txSerializer, next))) return false
        publish(next)
        return true
    }

    private fun merge(rows: List<SpendingTransaction>, imported: List<SpendingTransaction>): List<SpendingTransaction> {
        val merged = uniqueRows(rows + imported)
        return if (merged.size == rows.size) rows else merged.sortedByDescending { it.timestamp }
    }

    fun importJson(store: PlainStore, raw: String): Boolean {
        val imported = decode(raw) ?: return false
        return edit(store) { merge(it, imported) }
    }

    // Hold the same lock as notification writes until finance succeeds or the old fields are back.
    @Synchronized fun restore(store: BatchStore, raw: String?, budgets: String?, next: () -> Boolean): Boolean {
        if (raw == null && budgets == null) return next()
        if (!load(store) || !loadBudgets(store)) return false
        val rows = if (raw == null) transactions else merge(transactions, decode(raw) ?: return false)
        val limits = if (budgets == null) budgetState.value else budgetState.value + (decodeBudgets(budgets) ?: return false)
        val changes = buildMap<String, String?> {
            if (rows != transactions) {
                put(KEY_ENC, cipher.encrypt(json.encodeToString(txSerializer, rows)))
                put(KEY_PLAIN, null)
            }
            if (limits != budgetState.value) {
                put(KEY_BUDGET_ENC, cipher.encrypt(json.encodeToString(budgetSerializer, limits)))
                put(KEY_BUDGET_PLAIN, null)
            }
        }
        if (changes.isEmpty()) return next()
        if (!commitFields(store, changes, next)) return false
        if (rows != transactions) publish(rows)
        budgetState.value = limits
        return true
    }

    fun add(
        store: PlainStore?, bank: String, bankCode: String, merchant: String, channel: String,
        amount: Double, transactionId: String? = null
    ): Boolean = edit(store) { rows ->
        val id = transactionId ?: "tx-${UUID.randomUUID()}"
        if (id.isBlank() || !amount.isFinite() || amount <= 0 || rows.any { it.id == id }) return@edit null
        val now = System.currentTimeMillis()
        val newTx = SpendingTransaction(
            id = id,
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
        listOf(newTx) + rows
    }

    @Synchronized fun loadBudgets(store: PlainStore): Boolean {
        budgetState.value = budgetField.read(store, budgetState.value) ?: return false
        return true
    }

    @Synchronized private fun editBudgets(store: PlainStore, change: (Map<String, Double>) -> Map<String, Double>): Boolean {
        if (!loadBudgets(store)) return false
        val next = change(budgetState.value)
        if (next == budgetState.value) return true
        val encoded = json.encodeToString(budgetSerializer, next)
        if (!budgetField.write(store, encoded)) return false
        budgetState.value = next
        return true
    }

    fun importBudgets(store: PlainStore, raw: String): Boolean {
        val imported = decodeBudgets(raw) ?: return false
        return editBudgets(store) { it + imported }
    }

    fun setBudget(store: PlainStore, category: String, limit: Double): Boolean {
        if (category.isBlank() || !limit.isFinite()) return false
        return editBudgets(store) { if (limit > 0) it + (category to limit) else it - category }
    }

    /** Export all transactions as CSV for spreadsheet import. */
    fun exportCsv(): String {
        val header = "date,time,bank,merchant,channel,category,amount"
        val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val rows = transactions.map { tx ->
            val date = dateFormat.format(Date(tx.timestamp))
            listOf(date, tx.formattedTime, tx.bank, tx.merchant, tx.channel, tx.category, tx.amount.toString())
                .joinToString(",") { field ->
                    if (field.any { it in ",\"\r\n" }) "\"${field.replace("\"", "\"\"")}\"" else field
                }
        }
        return (listOf(header) + rows).joinToString("\r\n")
    }
}
