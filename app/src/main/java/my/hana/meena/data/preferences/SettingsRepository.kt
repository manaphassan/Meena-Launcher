package my.hana.meena.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.system.KeystoreSecretsManager
import my.hana.meena.data.system.SpendingRepository
import my.hana.meena.data.finance.FinanceHolding
import my.hana.meena.data.finance.FinanceRepository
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

class SettingsRepository(private val context: Context) {

    private val KEY_SETTINGS_JSON = stringPreferencesKey("key_user_settings_json")

    val userSettingsFlow: Flow<MeenaUserSettings> = context.dataStore.data.map { preferences ->
        val rawJson = preferences[KEY_SETTINGS_JSON]
        if (rawJson != null) {
            try {
                json.decodeFromString<MeenaUserSettings>(rawJson).migrate()
            } catch (e: Exception) {
                MeenaUserSettings()
            }
        } else {
            MeenaUserSettings()
        }
    }

    suspend fun saveSettings(settings: MeenaUserSettings) {
        val serialized = json.encodeToString(settings)
        context.dataStore.edit { preferences ->
            preferences[KEY_SETTINGS_JSON] = serialized
        }
    }

    fun exportToJson(settings: MeenaUserSettings): String {
        return json.encodeToString(settings)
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
    fun exportFullBackup(settings: MeenaUserSettings): String {
        FinanceRepository.ensureLoaded(context)
        check(!FinanceRepository.isStorageLocked && SpendingRepository.loadForBackup(context))
        val backup = buildJsonObject {
            put("meena_backup_version", JsonPrimitive(1))
            put("settings", json.parseToJsonElement(json.encodeToString(settings)))
            put("spending_transactions", JsonPrimitive(SpendingRepository.exportJson()))
            put("spending_budgets", JsonPrimitive(
                json.encodeToString(SpendingRepository.budgetSerializer, SpendingRepository.budgets())
            ))
            put("finance_holdings", JsonPrimitive(FinanceRepository.exportHoldingsJson()))
            put("finance_sheet_url", JsonPrimitive(FinanceRepository.getSheetUrl()))
        }
        return json.encodeToString(JsonObject.serializer(), backup)
    }

    /**
     * Import a full backup. Detects whether the JSON is a full backup (has
     * "meena_backup_version") or a legacy settings-only backup, and handles both.
     */
    internal suspend fun applyBackup(plan: BackupPlan): Boolean {
        return try {
            if ((plan.transactions != null || plan.budgets != null) && !SpendingRepository.loadForBackup(context)) return false
            if (plan.holdings != null || plan.sheetUrl != null) {
                if (!FinanceRepository.restoreFinance(context, plan.holdings, plan.sheetUrl)) return false
            }
            plan.settings?.let { saveSettings(it) }
            if (plan.transactions != null && !SpendingRepository.importJson(context, plan.transactions)) return false
            if (plan.budgets != null && !SpendingRepository.importBudgets(context, plan.budgets)) return false
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun removeGeminiLeftovers() {
        KeystoreSecretsManager.deleteLegacyGeminiKey(context)
        context.dataStore.edit { preferences ->
            val rawJson = preferences[KEY_SETTINGS_JSON] ?: return@edit
            if (!rawJson.contains("\"gemini") && !rawJson.contains("widget-today-summary")) return@edit
            val parsed = runCatching { json.decodeFromString<MeenaUserSettings>(rawJson) }.getOrNull() ?: return@edit
            preferences[KEY_SETTINGS_JSON] = json.encodeToString(parsed.migrate())
        }
    }

    suspend fun resetToFactoryDefaults() {
        saveSettings(MeenaUserSettings())
    }
}
