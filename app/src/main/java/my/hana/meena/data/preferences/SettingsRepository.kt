package my.hana.meena.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.model.validMoneyPins
import my.hana.meena.data.system.KeystoreSecretsManager
import my.hana.meena.data.system.SpendingRepository
import my.hana.meena.data.system.RollbackFailed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import my.hana.meena.data.finance.FinanceHolding
import my.hana.meena.data.finance.FinanceRepository
import my.hana.meena.data.finance.FinanceRepositoryCore
import my.hana.meena.data.system.readLimitedUtf8
import my.hana.meena.data.system.FileTooLarge
import java.io.InputStream
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import my.hana.meena.data.finance.parseHoldingsJson
import java.net.URI
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "meena_settings")

private val json = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

internal fun encodeSettings(settings: MeenaUserSettings): String =
    json.encodeToString(settings.copy(moneyTiles = validMoneyPins(settings.moneyTiles)))

internal class BackupPlan(
    val settings: MeenaUserSettings? = null,
    val transactions: String? = null,
    val budgets: String? = null,
    val holdings: List<FinanceHolding>? = null,
    val sheetUrl: String? = null,
)

private val backupKeys = setOf(
    "meena_backup_version", "settings", "spending_transactions", "spending_budgets", "finance_holdings", "finance_sheet_url",
)

private fun parseSettings(input: JsonObject): MeenaUserSettings {
    // A damaged envelope must not fall back to a legacy settings-only restore.
    require(input.keys.none { it in backupKeys })
    val settings = json.decodeFromString<MeenaUserSettings>(input.toString())
    // All fields have defaults. Ignore retired fields, but never restore defaults from unrelated JSON.
    val encoded = json.encodeToJsonElement(settings).jsonObject
    require(input.keys.any { it in encoded })
    for ((key, value) in input) {
        val field = encoded[key] ?: continue
        if (field is JsonPrimitive) require(value.jsonPrimitive.isString == field.isString)
    }
    return settings.migrate()
}

internal fun validSheetLink(link: String): Boolean = runCatching {
    val uri = URI(link)
    (uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) &&
        uri.host != null && uri.port in -1..65535 && uri.port != 0
}.getOrDefault(false)

internal fun parseBackup(raw: String, skipInvalidSheet: Boolean = false): BackupPlan? {
    return try {
        if (raw.firstOrNull { !it.isWhitespace() } == '[') {
            return if (SpendingRepository.hasTransactions(raw)) BackupPlan(transactions = raw) else null
        }
        val root = json.parseToJsonElement(raw).jsonObject
        val version = root["meena_backup_version"]
        if (version == null) return BackupPlan(settings = parseSettings(root))
        require(version == JsonPrimitive(1))

        fun stringSection(key: String): String? = root[key]?.jsonPrimitive?.let {
            require(it.isString)
            it.content
        }

        val settings = root["settings"]?.let { parseSettings(it.jsonObject) }
        val transactions = stringSection("spending_transactions")?.also {
            require(SpendingRepository.validTransactionsJson(it))
        }
        val budgets = stringSection("spending_budgets")?.also {
            require(SpendingRepository.validBudgetsJson(it))
        }
        val holdings = stringSection("finance_holdings")?.let { parseHoldingsJson(it) }
        val sheetUrl = stringSection("finance_sheet_url")?.trim()?.takeIf { it.isNotEmpty() }?.let {
            if (validSheetLink(it)) it else {
                require(skipInvalidSheet)
                null
            }
        }
        require(settings != null || transactions != null || budgets != null || holdings != null || sheetUrl != null)
        BackupPlan(settings, transactions, budgets, holdings, sheetUrl)
    } catch (_: Exception) {
        null
    }
}

internal const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
internal const val MAX_SPENDING_BYTES = 16 * 1024 * 1024

internal fun readBackup(input: InputStream): String {
    val stream = input.buffered()
    stream.mark(1)
    val spending = stream.read() == '['.code
    stream.reset()
    return readLimitedUtf8(stream, if (spending) MAX_SPENDING_BYTES else MAX_BACKUP_BYTES)
}
private val restoreMutex = Mutex()

internal suspend fun restoreSections(
    save: suspend () -> Unit,
    undo: suspend () -> Unit,
    remaining: () -> Boolean
): Boolean {
    var saved = false
    var complete = false
    try {
        save()
        saved = true
        complete = remaining()
        return complete
    } catch (e: CancellationException) {
        throw e
    } catch (e: RollbackFailed) {
        throw e
    } catch (_: Exception) {
        return false
    } finally {
        if (saved && !complete) {
            try {
                undo()
            } catch (_: Exception) {
                throw RollbackFailed()
            }
        }
    }
}

class SettingsRepository internal constructor(
    private val context: Context,
    private val store: DataStore<Preferences>
) {
    constructor(context: Context) : this(context, context.dataStore)

    private val KEY_SETTINGS_JSON = stringPreferencesKey("key_user_settings_json")

    // A queued emission can contain settings that were rolled back. Read the final
    // value under the restore lock before any observer can act on shortcut changes.
    val userSettingsFlow: Flow<MeenaUserSettings> = store.data.map {
        restoreMutex.withLock { store.data.first() }
    }.distinctUntilChanged().map { preferences ->
        val rawJson = preferences[KEY_SETTINGS_JSON]
        if (rawJson != null) {
            try {
                json.decodeFromString<MeenaUserSettings>(rawJson).migrate()
            } catch (e: Exception) {
                // Accounts survive unreadable settings; don't assume the user allowed a reveal.
                MeenaUserSettings(showFinanceAmounts = false)
            }
        } else {
            MeenaUserSettings()
        }
    }

    internal suspend fun saveMoneyTiles(pins: Map<String, String>) {
        store.edit { preferences ->
            val current = preferences[KEY_SETTINGS_JSON]?.let { json.decodeFromString<MeenaUserSettings>(it) }
                ?: MeenaUserSettings()
            preferences[KEY_SETTINGS_JSON] = encodeSettings(current.copy(moneyTiles = pins))
        }
    }

    suspend fun saveSettings(settings: MeenaUserSettings) {
        val serialized = encodeSettings(settings)
        store.edit { preferences ->
            preferences[KEY_SETTINGS_JSON] = serialized
        }
    }

    fun exportToJson(settings: MeenaUserSettings): String {
        return encodeSettings(settings)
    }

    suspend fun importFromJson(jsonString: String): Boolean {
        return try {
            saveSettings(parseSettings(json.parseToJsonElement(jsonString).jsonObject))
            true
        } catch (e: Exception) {
            false
        }
    }

    // --- Full backup: settings + spending + budgets + holdings ---

    /**
     * Export a full backup containing settings, spending transactions, budgets,
     * and finance holdings. The format is a JSON object with named sections
     * so each can be restored independently.
     */
    fun exportFullBackup(settings: MeenaUserSettings, includeTransactions: Boolean = true): String {
        FinanceRepository.ensureLoaded(context)
        check(!FinanceRepository.isStorageLocked && SpendingRepository.loadForBackup(context))
        val backup = buildJsonObject {
            put("meena_backup_version", JsonPrimitive(1))
            put("settings", json.parseToJsonElement(encodeSettings(settings)))
            if (includeTransactions) {
                val history = SpendingRepository.jsonParts(MAX_BACKUP_BYTES).singleOrNull() ?: throw FileTooLarge()
                put("spending_transactions", JsonPrimitive(history))
            }
            put("spending_budgets", JsonPrimitive(
                json.encodeToString(SpendingRepository.budgetSerializer, SpendingRepository.budgets())
            ))
            put("finance_holdings", JsonPrimitive(FinanceRepository.exportHoldingsJson()))
            put("finance_sheet_url", JsonPrimitive(FinanceRepository.getSheetUrl()))
        }
        val encoded = json.encodeToString(JsonObject.serializer(), backup)
        if (encoded.toByteArray().size > MAX_BACKUP_BYTES) throw FileTooLarge()
        return encoded
    }

    internal suspend fun applyBackup(
        plan: BackupPlan,
        finance: FinanceRepositoryCore = FinanceRepository,
        restoreSpending: (String?, String?, () -> Boolean) -> Boolean = { rows, budgets, next ->
            SpendingRepository.restore(context, rows, budgets, next)
        }
    ): Boolean = restoreMutex.withLock {
        // Once the first write starts, finish recovery even if the activity goes away.
        withContext(NonCancellable) {
            var previous: String? = null
            var replacement: String? = null
            restoreSections(save = {
                plan.settings?.let { settings ->
                    val encoded = encodeSettings(settings)
                    store.edit {
                        previous = it[KEY_SETTINGS_JSON]
                        it[KEY_SETTINGS_JSON] = encoded
                    }
                    replacement = encoded
                }
            }, undo = {
                if (replacement != null) store.edit {
                    // Never overwrite a newer edit from another screen.
                    check(it[KEY_SETTINGS_JSON] == replacement)
                    val original = previous
                    if (original == null) it.remove(KEY_SETTINGS_JSON) else it[KEY_SETTINGS_JSON] = original
                }
            }) {
                restoreSpending(plan.transactions, plan.budgets) {
                    (plan.holdings == null && plan.sheetUrl == null) ||
                        finance.restoreFinance(context, plan.holdings, plan.sheetUrl)
                }
            }
        }
    }

    suspend fun removeGeminiLeftovers() {
        KeystoreSecretsManager.deleteLegacyGeminiKey(context)
        store.edit { preferences ->
            val rawJson = preferences[KEY_SETTINGS_JSON] ?: return@edit
            if (!rawJson.contains("\"gemini") && !rawJson.contains("widget-today-summary")) return@edit
            val parsed = runCatching { json.decodeFromString<MeenaUserSettings>(rawJson) }.getOrNull() ?: return@edit
            preferences[KEY_SETTINGS_JSON] = encodeSettings(parsed.migrate())
        }
    }

    suspend fun resetToFactoryDefaults(amountsVisible: Boolean) {
        restoreMutex.withLock {
            store.edit { preferences ->
                // Accounts survive reset. Neither a temporary reveal nor unreadable settings may expose them.
                val savedVisible = preferences[KEY_SETTINGS_JSON]?.let { raw ->
                    runCatching { json.decodeFromString<MeenaUserSettings>(raw).showFinanceAmounts }.getOrDefault(false)
                } ?: false
                preferences[KEY_SETTINGS_JSON] = encodeSettings(
                    MeenaUserSettings(showFinanceAmounts = savedVisible && amountsVisible)
                )
            }
        }
    }
}
