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
import my.hana.meena.data.finance.FinanceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "meena_settings")

class SettingsRepository(private val context: Context) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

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
            // Old backups may carry gemini fields; they are not in MeenaUserSettings, so decoding drops them.
            val parsed = json.decodeFromString<MeenaUserSettings>(jsonString)
            saveSettings(parsed.migrate())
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
    suspend fun importFullBackup(jsonString: String): Boolean {
        return try {
            val root = json.parseToJsonElement(jsonString).jsonObject

            // Detect: full backup has "meena_backup_version", legacy is just settings
            if (!root.containsKey("meena_backup_version")) {
                // Legacy settings-only backup
                return importFromJson(jsonString)
            }

            // 1. Restore settings
            val settingsElement = root["settings"]
            if (settingsElement != null) {
                val parsed = json.decodeFromString<MeenaUserSettings>(settingsElement.toString())
                saveSettings(parsed.migrate())
            }

            // 2. Restore spending transactions
            val spendingJson = root["spending_transactions"]?.jsonPrimitive?.content
            if (!spendingJson.isNullOrBlank()) {
                SpendingRepository.importJson(context, spendingJson)
            }

            // 3. Restore budgets
            val budgetsJson = root["spending_budgets"]?.jsonPrimitive?.content
            if (!budgetsJson.isNullOrBlank()) {
                SpendingRepository.importBudgets(context, budgetsJson)
            }

            // 4. Restore finance holdings
            val holdingsJson = root["finance_holdings"]?.jsonPrimitive?.content
            if (!holdingsJson.isNullOrBlank()) {
                FinanceRepository.importHoldingsJson(context, holdingsJson)
            }

            // 5. Restore sheet URL
            val sheetUrl = root["finance_sheet_url"]?.jsonPrimitive?.content
            if (!sheetUrl.isNullOrBlank()) {
                FinanceRepository.setSheetUrl(context, sheetUrl)
            }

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
