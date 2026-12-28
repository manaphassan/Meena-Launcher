package my.hana.meena

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.runBlocking
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.MoneyAccountStore
import my.hana.meena.data.finance.FinanceHolding
import my.hana.meena.data.finance.FinanceRepositoryCore
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.preferences.BackupPlan
import my.hana.meena.data.preferences.SettingsRepository
import my.hana.meena.data.system.BatchStore
import my.hana.meena.data.system.commitFields
import my.hana.meena.data.system.KeystoreSecretsManager
import my.hana.meena.data.system.SharedPrefsStore
import my.hana.meena.data.system.SpendingStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpendingRoundTripTest {
    @Test fun unreadableSettingsMaskRetainedAccountsWithoutChangingFirstInstallDefaults() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "qa-mask-${UUID.randomUUID()}"
        val file = File(context.cacheDir, "$name.preferences_pb")
        val job = SupervisorJob()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        val key = stringPreferencesKey("key_user_settings_json")
        fun accounts() = MoneyAccountStore(SharedPrefsStore(context.getSharedPreferences(name, Context.MODE_PRIVATE)),
            KeystoreSecretsManager.fieldCipher)
        try {
            val repo = SettingsRepository(context, store)
            assertTrue(repo.userSettingsFlow.first().showFinanceAmounts)
            val account = MoneyAccount("qa", "wallet", AccountKind.WALLET, "MYR", 12345, 1L, true)
            assertTrue(accounts().save(account, null))
            repo.saveSettings(MeenaUserSettings(showFinanceAmounts = false))
            store.edit { it[key] = "{" }
            assertFalse(SettingsRepository(context, store).userSettingsFlow.first().showFinanceAmounts)
            assertEquals("{", store.data.first()[key])
            assertEquals(listOf(account), accounts().load())
        } finally {
            job.cancelAndJoin()
            file.delete()
            context.deleteSharedPreferences(name)
        }
    }

    @Test fun resetKeepsMaskedAccountsPrivateAfterReopeningStorage() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "qa-reset-${UUID.randomUUID()}"
        val file = File(context.cacheDir, "$name.preferences_pb")
        fun accounts() = MoneyAccountStore(SharedPrefsStore(context.getSharedPreferences(name, Context.MODE_PRIVATE)),
            KeystoreSecretsManager.fieldCipher)
        suspend fun withSettings(block: suspend (SettingsRepository) -> Unit) {
            val job = SupervisorJob()
            try {
                val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
                block(SettingsRepository(context, store))
            } finally { job.cancelAndJoin() }
        }
        val account = MoneyAccount("qa", "wallet", AccountKind.WALLET, "MYR", 12345, 1L, true)
        try {
            assertTrue(accounts().save(account, null))
            withSettings { repo ->
                repo.saveSettings(MeenaUserSettings(showFinanceAmounts = false, moneyTiles = mapOf("account:qa" to "wide")))
                repo.resetToFactoryDefaults(amountsVisible = true)
            }
            withSettings { repo ->
                val restored = repo.userSettingsFlow.first()
                assertFalse(restored.showFinanceAmounts)
                assertTrue(restored.moneyTiles.isEmpty())
                assertEquals(listOf(account), accounts().load())
                repo.saveSettings(MeenaUserSettings(showFinanceAmounts = true))
                repo.resetToFactoryDefaults(amountsVisible = false)
                assertFalse(repo.userSettingsFlow.first().showFinanceAmounts)
                repo.saveSettings(MeenaUserSettings(showFinanceAmounts = true))
                repo.resetToFactoryDefaults(amountsVisible = true)
                assertTrue(repo.userSettingsFlow.first().showFinanceAmounts)
            }
        } finally {
            file.delete()
            context.deleteSharedPreferences(name)
        }
    }

    @Test fun lateWriteFailureRestoresEncryptedFieldsAndAllowsRetry() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "qa-rollback-${UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val store = SharedPrefsStore(prefs)
        val cipher = KeystoreSecretsManager.fieldCipher
        val file = File(context.cacheDir, "$name.preferences_pb")
        val job = SupervisorJob()
        val dataStore = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        val repository = SettingsRepository(context, dataStore)
        try {
            val storage = SpendingStorage(cipher)
            assertTrue(storage.add(store, "test bank", "t", "original", "card", 2.75))
            assertTrue(storage.setBudget(store, "food", 10.0))
            val original = storage.transactions
            val before = prefs.all.toMap()
            val incoming = SpendingStorage(cipher)
            assertTrue(incoming.add(null, "test bank", "t", "incoming", "card", 3.25))
            val budgets = """{"food":25.0}"""
            // Report failure after a real commit, so rollback must undo a visible write.
            val failing = object : BatchStore by store {
                override fun commit(values: Map<String, String?>): Boolean {
                    val written = store.commit(values)
                    return written && values["sheet"] == null
                }
            }
            val originalSettings = MeenaUserSettings(pinnedAppIds = listOf("original"))
            repository.saveSettings(originalSettings)
            val plan = BackupPlan(settings = originalSettings.copy(pinnedAppIds = listOf("imported")),
                transactions = incoming.exportJson(), budgets = budgets,
                holdings = listOf(FinanceHolding("one", "ABC", "test", 1.0, 1.0, 1.0)))
            var attempted = false
            val finance = FinanceRepositoryCore { holdings, _ ->
                attempted = holdings == plan.holdings
                assertTrue(prefs.all != before)
                // A shortcut observer starting during the last write must not see the imported pins.
                runBlocking {
                    val observer = async(start = CoroutineStart.UNDISPATCHED) { repository.userSettingsFlow.first() }
                    try {
                        assertTrue(withTimeoutOrNull(250) { observer.await() } == null)
                    } finally {
                        observer.cancel()
                    }
                }
                commitFields(failing, mapOf("sheet" to cipher.encrypt("test"))) { true }
            }
            val restored = withContext(Dispatchers.IO) {
                repository.applyBackup(plan, finance) { rows, limits, next ->
                    storage.restore(store, rows, limits, next)
                }
            }
            assertTrue(attempted)
            assertFalse(restored)
            assertEquals(originalSettings.pinnedAppIds, repository.userSettingsFlow.first().pinnedAppIds)
            assertEquals(before, prefs.all)
            val reopened = SpendingStorage(cipher)
            assertTrue(reopened.load(store) && reopened.loadBudgets(store))
            assertEquals(original, reopened.transactions)
            assertEquals(mapOf("food" to 10.0), reopened.budgetsFlow.value)
            val retry = FinanceRepositoryCore { holdings, _ -> holdings == plan.holdings }
            val success = withContext(Dispatchers.IO) {
                repository.applyBackup(plan, retry) { rows, limits, next ->
                    reopened.restore(store, rows, limits, next)
                }
            }
            assertTrue(success)
            assertEquals(listOf("imported"), repository.userSettingsFlow.first().pinnedAppIds)
            assertEquals(2, reopened.transactions.size)
            assertEquals(mapOf("food" to 25.0), reopened.budgetsFlow.value)
        } finally {
            job.cancelAndJoin()
            file.delete()
            context.deleteSharedPreferences(name)
        }
    }
    @Test fun encryptedStorageRestoresIntoAnIsolatedStore() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = "qa-source-${UUID.randomUUID()}"
        val target = "qa-target-${UUID.randomUUID()}"
        fun store(name: String) = SharedPrefsStore(context.getSharedPreferences(name, Context.MODE_PRIVATE))
        val cipher = KeystoreSecretsManager.fieldCipher
        try {
            val original = SpendingStorage(cipher)
            assertTrue(original.add(store(source), "test bank", "t", "test shop", "card", 2.75))
            assertFalse(requireNotNull(store(source).get("spending_enc")).contains("test shop"))
            val restored = SpendingStorage(cipher)
            repeat(2) { assertTrue(restored.importJson(store(target), original.exportJson())) }
            assertTrue(restored.importBudgets(store(target), """{"food":25.0}"""))
            val cold = SpendingStorage(cipher)
            assertTrue(cold.load(store(target)))
            assertTrue(cold.loadBudgets(store(target)))
            assertEquals(original.transactions, cold.transactions)
            assertEquals(mapOf("food" to 25.0), cold.budgetsFlow.value)
            assertFalse(cold.importJson(store(target), "[{}]"))
            assertEquals(original.transactions, cold.transactions)
        } finally {
            context.deleteSharedPreferences(source)
            context.deleteSharedPreferences(target)
        }
    }
}
