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
import my.hana.meena.data.system.possibleDuplicates
import my.hana.meena.data.system.DuplicateDecision
import my.hana.meena.data.system.DuplicateReview
import my.hana.meena.data.system.EntryDecision
import my.hana.meena.data.system.monthlyLimitKey
import my.hana.meena.data.system.categoryLimits
import my.hana.meena.data.system.categoryLimitKey
import my.hana.meena.data.system.SpendingPeriod
import my.hana.meena.ui.hubs.forCurrency
import my.hana.meena.data.system.Movement
import my.hana.meena.data.system.transferMatches
import my.hana.meena.data.system.route
import my.hana.meena.data.system.undoRoute
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.ui.hubs.spendingSeries
import my.hana.meena.data.system.needsReview
import my.hana.meena.ui.widgets.WidgetState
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

    @Test fun legacyRestoreKeepsEitherLocalPaymentAndItsDecisionAcrossRepeatedImports() {
        val first = row.replace("old", "tx-1")
        val second = first.replace("2.0", "3.0")
        for ((local, other) in listOf(first to second, second to first)) {
            fields.clear()
            val ledger = SpendingStorage(cipher)
            assertTrue(ledger.importJson(store, "[$local]"))
            assertTrue(ledger.reviewEntry(store, "tx-1", EntryDecision.KEEP))
            val saved = ledger.transactions.single()
            assertTrue(ledger.restore(batch, "[$other,$local]", null) { true })
            assertEquals(listOf(2.0, 3.0), ledger.counted.map { it.amount }.sorted())
            assertEquals(saved, ledger.transactions.single { it.id == "tx-1" })
            val merged = ledger.exportJson()
            for (backup in listOf("[$local,$other]", "[$other,$local]")) {
                assertTrue(ledger.importJson(store, backup))
                assertEquals(merged, ledger.exportJson())
            }
        }
    }

    @Test fun restoringTimestampFormDoesNotRecreateAnExcludedLegacyPayment() {
        val first = row.replace("old", "tx-1")
        val second = first.replace("2.0", "3.0")
        assertTrue(storage.importJson(store, "[$first,$second]"))
        val survivor = storage.transactions.last().copy(entryDecision = EntryDecision.EXCLUDE)
        assertTrue(storage.edit(store) { listOf(survivor) })
        writable = false
        assertTrue(storage.importJson(store, "[$second]"))
        assertEquals(listOf(survivor), storage.transactions)
        assertTrue(storage.counted.isEmpty())
    }

    @Test fun normalizedLegacyBackupRetargetsOnlyImportedReferences() {
        val first = row.replace("old", "tx-1")
        val second = first.replace("2.0", "3.0")
        assertTrue(storage.importJson(store, "[$first,$second]"))
        val (a, b) = storage.transactions
        val partner = a.copy(id = "partner", review = DuplicateReview(a.id, excluded = false, keepBoth = true))
        val transfer = b.copy(id = "transfer", movement = Movement("MYR", "mae", source = "mae", destination = "tng", receiptId = b.id))
        assertTrue(storage.edit(store) { listOf(partner, transfer, a.copy(review = partner.review!!.copy(partnerId = partner.id)), b) })
        val backup = storage.exportJson()
        fields.clear()
        val local = SpendingStorage(cipher)
        val receipt = b.copy(id = "tx-1", movement = Movement("MYR", "tng", incoming = true))
        val original = transfer.copy(id = "original", movement = transfer.movement!!.copy(receiptId = receipt.id))
        assertTrue(local.edit(store) { listOf(receipt, original) })
        repeat(2) { assertTrue(local.importJson(store, backup)) }
        val rows = local.transactions.associateBy { it.id }
        assertEquals(5, rows.size)
        assertEquals(receipt, rows[receipt.id])
        assertEquals(original, rows[original.id])
        assertEquals(receipt.id, rows[transfer.id]?.movement?.receiptId)
        val imported = rows.values.single { it.review?.partnerId == partner.id }
        assertEquals(imported.id, rows[partner.id]?.review?.partnerId)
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

    @Test fun categoryCurrenciesAreIndependentAndLegacyRequiresAnExplicitSave() {
        val food = categoryLimitKey("MYR", "food")
        val usd = categoryLimitKey("USD", "food")
        assertTrue(storage.setBudget(store, "food", 50.0))
        assertTrue(categoryLimits(storage.budgetsFlow.value, "USD").isEmpty())
        writable = false
        assertFalse(storage.setBudget(store, food, 75.0))
        assertEquals(50.0, storage.budgetsFlow.value["food"])
        writable = true
        assertTrue(storage.setBudget(store, food, 75.0))
        assertTrue(storage.setBudget(store, usd, 20.0))
        val cold = SpendingStorage(cipher)
        assertTrue(cold.loadBudgets(store))
        val limits = cold.budgetsFlow.value
        assertTrue(categoryLimits(limits).isEmpty())
        assertEquals(mapOf("food" to 75.0), categoryLimits(limits, "MYR"))
        assertEquals(mapOf("food" to 20.0), categoryLimits(limits, "USD"))
        assertTrue(cold.setBudget(store, usd, 0.0))
        assertEquals(mapOf(food to 75.0), cold.budgetsFlow.value)
    }

    @Test fun historicalBreakdownUsesActualSelectedMonthAmountsAndCurrency() {
        val rent = wallet.copy(merchant = "rent", monthKey = "2026-01", amount = 100.0, movement = Movement("MYR"))
        val rows = listOf(rent, rent.copy(id = "b", monthKey = "2026-02", amount = 110.0),
            rent.copy(id = "c", merchant = "shop", amount = 50.0, movement = null),
            rent.copy(id = "d", merchant = "train", amount = 400.0, monthKey = "2026-02"),
            rent.copy(id = "e", amount = 20.0, movement = Movement("USD"))).forCurrency("MYR")
        val january = SpendingRepository.periodSummary(SpendingPeriod.MONTH, "2026-01", rows)
        assertEquals(150.0, january.total, 0.0)
        assertEquals(2, january.count)
        assertEquals(100.0, january.topMerchants.first().second, 0.0)
        val split = SpendingRepository.monthlyBreakdown(rows, "2026-01")
        assertEquals(100.0, split.fixed, 0.0)
        assertEquals(50.0, split.variable, 0.0)
        assertEquals(240.0, SpendingRepository.vsLastPeriod(SpendingPeriod.MONTH, "2026-02", rows), 0.001)
    }

    @Test fun monthlyLimitsPersistByCurrencyWithoutBecomingCategories() {
        val myr = monthlyLimitKey("MYR")
        val usd = monthlyLimitKey("USD")
        assertTrue(storage.setBudget(store, "food", 100.0))
        assertTrue(storage.setBudget(store, myr, 800.25))
        assertTrue(storage.setBudget(store, usd, 75.0))
        val cold = SpendingStorage(cipher)
        assertTrue(cold.loadBudgets(store))
        assertEquals(mapOf("food" to 100.0), categoryLimits(cold.budgetsFlow.value))
        assertEquals(800.25, cold.budgetsFlow.value[myr])
        writable = false
        assertFalse(cold.setBudget(store, myr, 0.0))
        assertEquals(800.25, cold.budgetsFlow.value[myr])
        writable = true
        assertTrue(cold.setBudget(store, myr, 0.0))
        assertEquals(mapOf("food" to 100.0, usd to 75.0), cold.budgetsFlow.value)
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

    @Test fun duplicateReviewPairsDelayedPaymentAndCardAlertsOnceWithoutChangingRows() {
        val rows = listOf(52.88 to 29, 21.80 to 25, 38.60 to 25).flatMapIndexed { index, (amount, delay) ->
            val first = SpendingTransaction("pay-$index", "wallet", "w", "your payment method", "wallet", amount,
                index * 86_400_000L, "t")
            listOf(first, first.copy(id = "card-$index", bank = "bank", merchant = "Card Transaction",
                timestamp = first.timestamp + delay * 60_000L))
        }
        val matches = possibleDuplicates(rows.reversed())
        assertEquals(6, matches.size)
        for (index in 0..2) {
            assertEquals("pay-$index", matches["card-$index"]?.id)
            assertEquals("card-$index", matches["pay-$index"]?.id)
        }
        assertEquals(226.56, rows.sumOf { it.amount }, 0.001)
        assertTrue(possibleDuplicates(rows.filterNot { it.id.startsWith("card-") }).isEmpty())
        assertTrue(storage.edit(store) { rows })
        for (index in 0..2) {
            assertTrue(storage.review(store, "pay-$index", "card-$index", DuplicateDecision.EXCLUDE))
        }
        assertEquals(6, storage.transactions.size)
        assertEquals(3, storage.counted.size)
        assertEquals(113.28, storage.counted.sumOf { it.amount }, 0.001)
        assertTrue(possibleDuplicates(storage.counted).isEmpty())
    }

    @Test fun duplicateReviewDoesNotMergeOrdinaryPurchasesOrReuseAPartner() {
        val payment = SpendingTransaction("a", "wallet", "w", "your payment method", "wallet", 52.88, 0, "t")
        val card = payment.copy(id = "b", merchant = "bank", bank = "bank", timestamp = 30 * 60_000L)
        for (other in listOf(card.copy(merchant = "cafe"), card.copy(timestamp = 31 * 60_000L),
            card.copy(amount = 52.89), payment.copy(id = "b"), card.copy(id = "a"))) {
            assertTrue(possibleDuplicates(listOf(payment, other)).isEmpty())
        }
        assertTrue(possibleDuplicates(listOf(payment.copy(merchant = "cafe"), card.copy(merchant = "cafe"))).isEmpty())
        assertEquals(2, possibleDuplicates(listOf(payment, card, card.copy(id = "c"))).size)
    }

    private val wallet = SpendingTransaction("pay", "wallet", "w", "your payment method", "w", 52.88, 1, "10:27 am")
    private val card = wallet.copy(id = "card", merchant = "card transaction", timestamp = 29 * 60_000L)

    @Test fun differentCurrenciesCannotPairOrDisplaceAnotherPendingAlert() {
        val myr = wallet.copy(movement = Movement("MYR"))
        val usd = wallet.copy(id = "usd", timestamp = 2, movement = Movement("USD"))
        val match = card.copy(movement = Movement("MYR"))
        assertTrue(possibleDuplicates(listOf(usd, match)).isEmpty())
        assertEquals(myr, possibleDuplicates(listOf(myr, usd, match))[match.id])
        assertTrue(storage.edit(store) { listOf(usd, match) })
        assertFalse(storage.review(store, usd.id, match.id, DuplicateDecision.EXCLUDE))
    }

    @Test fun crossCurrencyDuplicateInBackupCannotHideAPayment() {
        val a = wallet.copy(movement = Movement("MYR"), review = my.hana.meena.data.system.DuplicateReview(card.id, true, false))
        val b = card.copy(movement = Movement("USD"), review = my.hana.meena.data.system.DuplicateReview(wallet.id, false, false))
        assertTrue(storage.edit(store) { listOf(a, b) })
        val restored = SpendingStorage(cipher)
        assertTrue(restored.importJson(store, storage.exportJson()))
        assertEquals(listOf(a.copy(review = null), b.copy(review = null)).toSet(), restored.counted.toSet())
    }

    @Test fun confirmedDuplicateSurvivesReloadAndJsonRestoreAndCanBeUndone() {
        assertTrue(storage.edit(store) { listOf(card, wallet) })
        assertTrue(storage.review(store, card.id, wallet.id, DuplicateDecision.EXCLUDE))
        val cold = SpendingStorage(cipher).apply { isOptedIn = true }
        assertTrue(cold.load(store))
        assertEquals(2, cold.transactions.size)
        assertEquals("pay", (cold.state.value as WidgetState.Ready).data.single().id)
        assertEquals(52.88, cold.counted.sumOf { it.amount }, 0.001)
        assertEquals(2, cold.exportCsv().lines().size)
        val backup = cold.exportJson()
        fields.clear()
        val restored = SpendingStorage(cipher)
        assertTrue(restored.importJson(store, backup))
        assertEquals("pay", restored.counted.single().id)
        assertTrue(restored.review(store, wallet.id, card.id, DuplicateDecision.UNDO))
        assertEquals(105.76, restored.counted.sumOf { it.amount }, 0.001)
        assertEquals(2, possibleDuplicates(restored.counted).size)
    }

    @Test fun keepBothPersistsAndFailedOrStaleActionsCannotChangeTheCount() {
        assertTrue(storage.edit(store) { listOf(card, wallet) })
        writable = false
        assertFalse(storage.review(store, wallet.id, card.id, DuplicateDecision.EXCLUDE))
        assertEquals(listOf(card, wallet), storage.counted)
        writable = true
        assertTrue(storage.review(store, wallet.id, card.id, DuplicateDecision.KEEP_BOTH))
        val cold = SpendingStorage(cipher)
        assertTrue(cold.load(store))
        assertEquals(2, cold.counted.size)
        assertTrue(possibleDuplicates(cold.counted).isEmpty())
        assertFalse(cold.review(store, card.id, wallet.id, DuplicateDecision.EXCLUDE))
        assertTrue(cold.review(store, card.id, wallet.id, DuplicateDecision.UNDO))
        assertTrue(cold.review(store, wallet.id, card.id, DuplicateDecision.EXCLUDE))
        assertEquals("card", cold.counted.single().id)
        assertTrue(cold.edit(store) { rows -> rows.filterNot { it.id == card.id } })
        assertEquals(listOf(wallet), cold.counted)
    }

    @Test fun splitBackupCountsUnpairedRowsUntilBothPartsArrive() {
        assertTrue(storage.edit(store) { listOf(wallet, card) })
        assertTrue(storage.review(store, wallet.id, card.id, DuplicateDecision.EXCLUDE))
        val parts = storage.jsonParts(storage.exportJson().toByteArray().size - 1).toList()
        assertEquals(2, parts.size)
        fields.clear()
        val restored = SpendingStorage(cipher)
        assertTrue(restored.importJson(store, parts.first()))
        assertEquals(listOf(wallet), restored.counted)
        assertTrue(restored.importJson(store, parts.last()))
        assertEquals(card.id, restored.counted.single().id)
        assertTrue(restored.review(store, card.id, wallet.id, DuplicateDecision.UNDO))
        assertEquals(2, restored.counted.size)
    }

    @Test fun individualReviewSurvivesBackupEvenWhenNothingIsCounted() {
        storage.isOptedIn = true
        val promo = wallet.copy(merchant = "kepada ganjaran", amount = 6000.0)
        assertTrue(storage.edit(store) { listOf(promo) })
        assertTrue(promo.needsReview())
        assertTrue(storage.reviewEntry(store, promo.id, EntryDecision.KEEP))
        assertFalse(storage.counted.single().needsReview())
        assertTrue(storage.reviewEntry(store, promo.id, EntryDecision.EXCLUDE))
        assertTrue(storage.counted.isEmpty())
        assertEquals(1, storage.exportCsv().lines().size)
        val backup = storage.exportJson()
        fields.clear()
        val cold = SpendingStorage(cipher).apply { isOptedIn = true }
        assertTrue(cold.importJson(store, backup))
        assertEquals(promo.merchant, cold.excludedEntries.value.single().merchant)
        assertTrue(cold.counted.isEmpty())
        writable = false
        assertFalse(cold.reviewEntry(store, promo.id, null))
        assertTrue(cold.counted.isEmpty())
        writable = true
        assertTrue(cold.reviewEntry(store, promo.id, null))
        assertEquals(listOf(promo), cold.counted)
        assertTrue(cold.excludedEntries.value.isEmpty())
    }

    @Test fun singleReviewCannotInvalidateAConfirmedDuplicate() {
        assertTrue(storage.edit(store) { listOf(wallet, card) })
        assertTrue(storage.review(store, card.id, wallet.id, DuplicateDecision.EXCLUDE))
        assertFalse(storage.reviewEntry(store, wallet.id, EntryDecision.EXCLUDE))
        assertEquals(1, storage.counted.size)
        assertTrue(storage.review(store, wallet.id, card.id, DuplicateDecision.UNDO))
        assertTrue(storage.reviewEntry(store, wallet.id, EntryDecision.EXCLUDE))
        assertFalse(storage.review(store, card.id, wallet.id, DuplicateDecision.EXCLUDE))
        assertEquals(listOf(card), storage.counted)
    }

    @Test fun glanceUsesOnlyCountedPaymentsAfterReviewAndRestore() {
        val now = java.util.GregorianCalendar(2026, 0, 2, 12, 0)
        val first = wallet.copy(timestamp = now.timeInMillis, monthKey = "2026-01", category = "food")
        val second = card.copy(timestamp = now.timeInMillis + 60_000L, monthKey = "2026-01", category = "food")
        val promo = first.copy(id = "promo", amount = 6000.0, merchant = "kepada ganjaran", category = "other")
        assertTrue(storage.edit(store) { listOf(second, first, promo) })
        assertTrue(storage.review(store, second.id, first.id, DuplicateDecision.EXCLUDE))
        assertTrue(storage.reviewEntry(store, promo.id, EntryDecision.EXCLUDE))
        val glance = spendingSeries(storage.counted, now)
        assertEquals(52.88, glance.days.last().total, 0.001)
        assertEquals(1, glance.months.last().count)
        assertEquals(mapOf("food" to 52.88), glance.categories)
        assertTrue(storage.reviewEntry(store, promo.id, null))
        assertEquals(6052.88, spendingSeries(storage.counted, now).months.last().total, 0.001)
    }

    private val mae = MoneyAccount("mae", "daily", AccountKind.BANK, "MYR", 100000, 1, true)
    private val tng = MoneyAccount("tng", "wallet", AccountKind.WALLET, "MYR", 2000, 1, true)
    private val accounts = listOf(mae, tng)
    private val debit = wallet.copy(merchant = "TNG eWallet", amount = 100.0, movement = Movement("MYR", "mae"))
    private val credit = card.copy(merchant = "", amount = 100.0, movement = Movement("MYR", "tng", incoming = true))

    @Test fun matchRequiresExplicitConfirmationAndCanBeUndoneAfterRestore() {
        storage.isOptedIn = true
        assertTrue(storage.edit(store) { listOf(credit, debit) })
        assertEquals(listOf(debit), storage.counted)
        assertEquals(credit, transferMatches(storage.movements.value)[debit.id])
        writable = false
        assertFalse(storage.route(store, debit, accounts, mae.id, tng.id, credit.id))
        assertEquals(listOf(debit), storage.counted)
        writable = true
        assertTrue(storage.route(store, debit, accounts, mae.id, tng.id, credit.id))
        assertTrue(storage.counted.isEmpty())
        assertEquals(1, storage.movements.value.size)
        assertEquals(2, storage.transactions.size)
        assertEquals(1, storage.exportCsv().lines().size)
        assertFalse(storage.route(store, debit, accounts, mae.id, null, null))
        val backup = storage.exportJson()
        fields.clear()
        val cold = SpendingStorage(cipher).apply { isOptedIn = true }
        assertTrue(cold.importJson(store, backup))
        val transfer = cold.movements.value.single()
        assertEquals(tng.id, transfer.movement?.destination)
        assertTrue(cold.undoRoute(store, transfer))
        assertEquals(listOf(debit), cold.counted)
        assertEquals(2, cold.movements.value.size)
    }

    @Test fun ambiguousDifferentCurrencyLateAndSameAccountAreNotPaired() {
        val other = credit.copy(id = "second")
        for (rows in listOf(listOf(debit, credit, other), listOf(debit, debit.copy(id = "again"), credit),
            listOf(debit, credit.copy(amount = 99.99)), listOf(debit, credit.copy(timestamp = 31 * 60_000L)),
            listOf(debit, credit.copy(movement = Movement("USD", "tng", true))),
            listOf(debit, credit.copy(movement = Movement("MYR", "mae", true))))) {
            assertTrue(transferMatches(rows).isEmpty())
        }
    }

    @Test fun merchantPaymentsCountButOwnTransfersDoNotAndCurrencyMustMatch() {
        val purchase = debit.copy(id = "shop", amount = 25.0, merchant = "cafe")
        assertTrue(storage.edit(store) { listOf(debit, purchase) })
        assertFalse(storage.route(store, purchase, accounts, tng.id, null, null))
        storage.isOptedIn = true
        assertFalse(storage.route(store, debit, accounts, mae.id, mae.id, null))
        assertFalse(storage.route(store, debit, listOf(mae, tng.copy(currency = "USD")), mae.id, tng.id, null))
        assertTrue(storage.route(store, purchase, accounts, tng.id, null, null))
        assertTrue(storage.route(store, debit, accounts, mae.id, tng.id, null))
        assertEquals(25.0, storage.counted.single().amount, 0.0)
        assertEquals(tng.id, storage.counted.single().movement?.source)
        assertFalse(storage.reviewEntry(store, debit.id, EntryDecision.EXCLUDE))
    }

    @Test fun historicalEntryNeedsExplicitCurrencyAndUndoRestoresOriginalJson() {
        storage.isOptedIn = true
        assertTrue(storage.importJson(store, "[$row]"))
        val before = storage.exportJson()
        val legacy = storage.counted.single()
        assertTrue(storage.route(store, legacy, accounts, mae.id, tng.id, null))
        assertTrue(storage.counted.isEmpty())
        assertTrue(storage.undoRoute(store, storage.movements.value.single()))
        assertEquals(before, storage.exportJson())
    }

    @Test fun incomingOnlyNeverAppearsInSpendingAndCanBeAssigned() {
        storage.isOptedIn = true
        assertTrue(storage.edit(store) { listOf(credit) })
        assertTrue(storage.counted.isEmpty())
        assertFalse(storage.route(store, credit, accounts, mae.id, tng.id, null))
        assertTrue(storage.route(store, credit, accounts, null, tng.id, null))
        assertEquals(tng.id, storage.movements.value.single().movement?.destination)
        assertTrue(storage.counted.isEmpty())
        storage.isOptedIn = false
        assertTrue(storage.movements.value.isEmpty())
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

    @Test fun csvSeparatesEqualAmountsByRecordedCurrencyAndMarksLegacyRows() {
        assertTrue(storage.add(null, "b", "b", "shop", "card", 100.0))
        for (code in listOf("MYR", "USD")) {
            assertTrue(storage.add(null, "b", "b", "shop", "card", 100.0, movement = Movement(code)))
        }
        val rows = storage.exportCsv().split("\r\n")
        assertEquals(listOf("100.0,USD", "100.0,MYR", "100.0,unknown"),
            rows.drop(1).map { it.split(',').takeLast(2).joinToString(",") })
    }

    @Test fun csvPreservesCommasQuotesAndLineBreaks() {
        assertTrue(storage.add(null, "a,b", "b", "a \"shop\"", "line\r\nbreak", 1.0))
        assertTrue(storage.exportCsv().endsWith(",\"a,b\",\"a \"\"shop\"\"\",\"line\r\nbreak\",other,1.0,unknown"))
    }
}
