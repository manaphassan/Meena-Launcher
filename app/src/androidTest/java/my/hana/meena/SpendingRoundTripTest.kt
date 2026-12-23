package my.hana.meena

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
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
