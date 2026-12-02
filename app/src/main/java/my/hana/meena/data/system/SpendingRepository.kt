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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val timeFormat = SimpleDateFormat("hh:mm a", Locale.US)
    private val monthFormat = SimpleDateFormat("yyyy-MM", Locale.US)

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
}

