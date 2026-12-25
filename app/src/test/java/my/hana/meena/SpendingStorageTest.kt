package my.hana.meena

import my.hana.meena.data.system.FieldCipher
import my.hana.meena.data.system.PlainStore
import my.hana.meena.data.system.BatchStore
import my.hana.meena.data.system.commitFields
import my.hana.meena.data.preferences.MAX_BACKUP_BYTES
import my.hana.meena.data.preferences.MAX_SPENDING_BYTES
import my.hana.meena.data.preferences.parseBackup
import my.hana.meena.data.preferences.readBackup
import my.hana.meena.data.preferences.restoreSections
import my.hana.meena.data.system.SpendingTransaction
import kotlinx.coroutines.runBlocking
import my.hana.meena.data.system.SpendingRepository
import my.hana.meena.data.system.SpendingStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors

class SpendingStorageTest {
    private val fields = mutableMapOf<String, String>()
    private var writable = true
    private val store = object : PlainStore {
        override fun get(key: String) = fields[key]
        override fun put(key: String, value: String): Boolean {
            if (writable) fields[key] = value
            return writable
        }
        override fun remove(key: String) = fields.remove(key) != null
    }
    private val cipher = object : FieldCipher {
        override fun encrypt(plain: String) = "enc:$plain"
        override fun decryptOrNull(encoded: String) = encoded.takeIf { it.startsWith("enc:") }?.drop(4)
    }
    private val storage = SpendingStorage(cipher)
    private val row = """{"id":"old","bank":"b","bankCode":"b","merchant":"m","channel":"c","amount":2.0,"timestamp":1,"formattedTime":"t"}"""

    private var failNext = false
    private val batch = object : BatchStore, PlainStore by store {
        override fun commit(values: Map<String, String?>): Boolean {
            values.forEach { (key, value) -> if (value == null) fields.remove(key) else fields[key] = value }
            // SharedPreferences may change its memory cache even when disk persistence fails.
            if (failNext) { failNext = false; return false }
            return true
        }
    }

    @Test fun failedPortfolioBatchKeepsBothOldFieldsAndSkipsPublication() {
        fields["holdings"] = "old"
        fields["sheet"] = "link"
        failNext = true
        val changes = mapOf("holdings" to "new", "sheet" to null)
        assertFalse(commitFields(batch, changes) { error("must not advance") })
        assertEquals(mapOf("holdings" to "old", "sheet" to "link"), fields)
    }

    @Test fun failedFinalCommitRestoresAllEarlierSections() = runBlocking {
        var settings = "original"
        assertTrue(storage.importJson(store, "[$row]"))
        val original = fields.toMap()
        val incoming = row.replace("old", "new")
        val restored = restoreSections({ settings = "imported" }, { settings = "original" }) {
            storage.restore(batch, "[$incoming]", """{"food":45}""") {
                failNext = true
                commitFields(batch, mapOf("sheet" to "new")) { true }
            }
        }
        assertFalse(restored)
        assertEquals("original", settings)
        assertEquals(original, fields)
        assertEquals("old", storage.transactions.single().id)
        assertTrue(storage.budgetsFlow.value.isEmpty())
    }

    @Test fun failedFinanceStepUndoesSpendingAndBudgetsIncludingNewKeys() {
        assertTrue(storage.setBudget(store, "food", 12.0))
        val before = fields.toMap()
        val budgets = """{"food":45}"""
        assertFalse(storage.restore(batch, "[$row]", budgets) { false })
        assertEquals(before, fields)
        assertTrue(storage.transactions.isEmpty())
        assertEquals(12.0, storage.budgetsFlow.value["food"])
        assertTrue(storage.restore(batch, "[$row]", budgets) { true })
        val fresh = SpendingStorage(cipher)
        assertTrue(fresh.load(store) && fresh.loadBudgets(store))
        assertEquals("old", fresh.transactions.single().id)
        assertEquals(45.0, fresh.budgetsFlow.value["food"])
    }

    @Test fun legacyZeroDoesNotBlockHistoryOrEnableNewZeroPayments() {
        val zero = row.replace("2.0", "0.0")
        fields["spending_enc"] = cipher.encrypt("[$zero]")
        assertTrue(storage.load(store))
        assertFalse(storage.add(store, "bank", "b", "merchant", "c", 0.0))
        assertTrue(storage.add(store, "bank", "b", "merchant", "c", 4.0))
        val restored = SpendingStorage(cipher)
        assertTrue(restored.load(store))
        assertEquals(listOf(4.0, 0.0), restored.transactions.map { it.amount })
    }

    @Test fun legacyTimestampCollisionsSurviveLoadAndRepeatedMerge() {
        val first = row.replace("old", "tx-1")
        val second = first.replace("2.0", "3.0")
        val both = "[$first,$second]"
        fields["spending_enc"] = cipher.encrypt(both)
        assertTrue(storage.load(store))
        assertEquals(2, storage.transactions.map { it.id }.distinct().size)
        val original = storage.transactions
        fields["spending_enc"] = cipher.encrypt("[$first]")
        val fresh = SpendingStorage(cipher)
        repeat(2) { assertTrue(fresh.importJson(store, both)) }
        assertEquals(original, fresh.transactions)
    }

    @Test fun invalidSavedFieldsBlockEditsAndImportsWithoutErasingEitherCopy() {
        for (bad in listOf("unreadable", "enc:", "enc:broken")) {
            fields["spending_enc"] = bad
            fields["budget_enc"] = bad
            fields["spending_plain"] = "[$row]"
            fields["budget_plain"] = """{"food":12}"""
            val before = fields.toMap()
            assertFalse(storage.importJson(store, "[$row]"))
            assertFalse(storage.setBudget(store, "food", 50.0))
            assertFalse(storage.importBudgets(store, """{"food":45}"""))
            assertEquals(before, fields)
        }
    }

    @Test fun cachedValuesCannotOverwriteNewlyCorruptStorage() {
        assertTrue(storage.importJson(store, "[$row]"))
        assertTrue(storage.setBudget(store, "food", 12.0))
        fields["spending_enc"] = "unreadable"
        fields["budget_enc"] = "enc:broken"
        val before = fields.toMap()
        assertFalse(storage.add(store, "b", "b", "m", "c", 1.0))
        assertFalse(storage.setBudget(store, "food", 0.0))
        assertEquals(before, fields)
        assertEquals("old", storage.transactions.single().id)
        assertEquals(mapOf("food" to 12.0), storage.budgetsFlow.value)
    }

    @Test fun coldImportKeepsLocalRowsAndDeduplicatesWithinAndAcrossBackups() {
        fields["spending_enc"] = cipher.encrypt("[$row]")
        val next = row.replace("old", "new").replace("timestamp\":1", "timestamp\":2")
        val backup = "[$next,$next,${row.replace("2.0", "3.0")}]"
        repeat(2) { assertTrue(storage.importJson(store, backup)) }
        val fresh = SpendingStorage(cipher)
        assertTrue(fresh.load(store))
        assertEquals(listOf("new", "old"), fresh.transactions.map { it.id })
        assertEquals(2.0, fresh.transactions.last().amount, 0.0)
    }

    @Test fun budgetFlowTracksLoadMergeAndRemovalButNotFailedWrites() {
        fields["budget_enc"] = cipher.encrypt("""{"food":12}""")
        val flow = storage.budgetsFlow
        assertTrue(storage.loadBudgets(store))
        assertEquals(mapOf("food" to 12.0), flow.value)
        assertTrue(storage.importBudgets(store, """{"other":5}"""))
        assertEquals(mapOf("food" to 12.0, "other" to 5.0), flow.value)
        assertTrue(storage.setBudget(store, "food", 0.0))
        writable = false
        assertFalse(storage.setBudget(store, "other", 100.0))
        assertEquals(mapOf("other" to 5.0), flow.value)
        assertFalse(storage.importJson(store, "[$row]"))
        assertTrue(storage.transactions.isEmpty())
    }

    @Test fun concurrentColdEditsPreserveExistingAndNewBudgetsOnDisk() {
        fields["budget_enc"] = cipher.encrypt("""{"old":1}""")
        val pool = Executors.newFixedThreadPool(4)
        try {
            val edits = (1..20).map { i -> pool.submit<Boolean> { storage.setBudget(store, "c$i", 2.0) } }
            edits.forEach { assertTrue(it.get()) }
        } finally {
            pool.shutdownNow()
        }
        val fresh = SpendingStorage(cipher)
        assertTrue(fresh.loadBudgets(store))
        assertEquals(21, fresh.budgetsFlow.value.size)
        assertEquals(storage.budgetsFlow.value, fresh.budgetsFlow.value)
    }

    @Test fun backupPreflightRejectsMalformedAndInvalidFields() {
        assertTrue(SpendingRepository.validTransactionsJson("[$row]"))
        assertTrue(SpendingRepository.validTransactionsJson("[]"))
        assertFalse(SpendingRepository.validTransactionsJson("[{}]"))
        assertFalse(SpendingRepository.validTransactionsJson("[${row.replace("old", " ")}]"))
        assertTrue(SpendingRepository.validBudgetsJson("{}"))
        assertFalse(SpendingRepository.validBudgetsJson("[]"))
        assertFalse(SpendingRepository.validBudgetsJson("""{"food":-1}"""))
    }

    @Test fun generatedIdsAreUniqueAndExplicitDuplicatesAreRejected() {
        repeat(50) { assertTrue(storage.add(null, "b", "b", "m", "c", 1.0)) }
        assertEquals(50, storage.transactions.map { it.id }.toSet().size)
        assertTrue(storage.add(null, "b", "b", "m", "c", 1.0, "same"))
        assertFalse(storage.add(null, "b", "b", "m", "c", 1.0, "same"))
    }

    @Test fun fullSizePartsRoundTripThroughTheBackupReader() {
        val merchant = "café".repeat(200)
        val rows = List(15_000) { index ->
            SpendingTransaction("id-$index", "bank", "b", merchant, "card", 1.0, 20_000L - index, "t")
        }
        assertTrue(storage.edit(null) { rows })
        val restored = SpendingStorage(cipher)
        val sizes = storage.jsonParts(MAX_SPENDING_BYTES).map { part ->
            val bytes = part.toByteArray()
            assertTrue(bytes.size <= MAX_SPENDING_BYTES)
            val plan = requireNotNull(parseBackup(readBackup(bytes.inputStream())))
            assertTrue(restored.restore(batch, plan.transactions, plan.budgets) { true })
            bytes.size
        }.toList()
        assertEquals(2, sizes.size)
        assertTrue(sizes.first() > MAX_BACKUP_BYTES)
        assertEquals(rows, restored.transactions)
    }

    @Test fun jsonPartsRespectUtf8BytesAndMergeIndependently() {
        repeat(3) { assertTrue(storage.add(null, "bank", "b", "café", "card", 1.0, "item-$it")) }
        val limit = storage.exportJson().toByteArray().size / 2
        val parts = storage.jsonParts(limit).toList()
        assertEquals(3, parts.size)
        val fresh = SpendingStorage(cipher)
        for (part in parts.reversed()) {
            assertTrue(part.toByteArray().size <= limit)
            repeat(2) { assertTrue(fresh.importJson(store, part)) }
        }
        assertEquals(storage.transactions.toSet(), fresh.transactions.toSet())
    }

    @Test fun csvPreservesCommasQuotesAndLineBreaks() {
        assertTrue(storage.add(null, "a,b", "b", "a \"shop\"", "line\r\nbreak", 1.0))
        assertTrue(storage.exportCsv().endsWith(",\"a,b\",\"a \"\"shop\"\"\",\"line\r\nbreak\",other,1.0"))
    }
}
