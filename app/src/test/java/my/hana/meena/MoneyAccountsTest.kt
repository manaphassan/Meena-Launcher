package my.hana.meena

import java.math.BigDecimal
import java.util.concurrent.Executors
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import my.hana.meena.data.finance.AccountKind
import my.hana.meena.data.finance.BalanceConfirmation
import my.hana.meena.data.finance.MoneyAccount
import my.hana.meena.data.finance.MoneyAccountStore
import my.hana.meena.data.finance.openingTotals
import my.hana.meena.data.finance.parseOpeningMinor
import my.hana.meena.data.system.BatchStore
import my.hana.meena.data.system.FieldCipher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyAccountsTest {
    private val bank = MoneyAccount("bank-1", "Daily", AccountKind.BANK, "MYR", -125, 1, true)
    private val fields = mutableMapOf<String, String>()
    private var failNextCommit = false
    private val storage = object : BatchStore {
        override fun get(key: String) = fields[key]
        override fun put(key: String, value: String) = commit(mapOf(key to value))
        override fun remove(key: String) = commit(mapOf(key to null))
        override fun commit(values: Map<String, String?>): Boolean {
            values.forEach { (key, value) -> if (value == null) fields.remove(key) else fields[key] = value }
            val success = !failNextCommit
            failNextCommit = false
            return success
        }
    }
    private val cipher = object : FieldCipher {
        override fun encrypt(plain: String) = "sealed:" + plain.reversed()
        override fun decryptOrNull(encoded: String) = encoded.takeIf { it.startsWith("sealed:") }?.drop(7)?.reversed()
    }
    private val accounts = MoneyAccountStore(storage, cipher)

    @Test fun parsesSignedMinorUnitsExactly() {
        assertEquals(-120L, parseOpeningMinor("-1.2", "MYR"))
        assertEquals(7L, parseOpeningMinor("+7", "JPY"))
        assertEquals(1L, parseOpeningMinor("0.001", "KWD"))
        assertEquals(Long.MAX_VALUE, parseOpeningMinor("92233720368547758.07", "MYR"))
        assertEquals(Long.MIN_VALUE, parseOpeningMinor("-92233720368547758.08", "MYR"))
    }

    @Test fun rejectsAmbiguousInexactAndOutOfRangeAmounts() {
        for (input in listOf("", " 1", "1.", ".2", "1e2", "1,20", "1,000.00", "1 000", "1.000",
            "92233720368547758.08", "-92233720368547758.09")) {
            assertNull(input, parseOpeningMinor(input, "MYR"))
        }
        assertNull(parseOpeningMinor("1.0", "JPY"))
        assertNull(parseOpeningMinor("1", "ZZZ"))
        assertNull(parseOpeningMinor("1", "XXX"))
    }

    @Test fun totalsDoNotMixCurrenciesOrOverflowBeforeConversion() {
        val large = bank.copy(openingMinor = Long.MAX_VALUE)
        val totals = openingTotals(listOf(large, large.copy(id = "b"), bank.copy(currency = "JPY"),
            bank.copy(kind = AccountKind.CREDIT, openingMinor = 100), bank.copy(included = false)))
        assertEquals(mapOf("MYR" to BigDecimal("184467440737095516.14"), "JPY" to BigDecimal("-125")), totals)
    }

    @Test fun encryptedRoundTripRequiresExactPriorForEditsAndRemoval() {
        val other = MoneyAccountStore(storage, cipher)
        assertEquals(emptyList<MoneyAccount>(), accounts.load())
        assertTrue(accounts.save(bank, null))
        assertFalse(fields.toString().contains(bank.name))
        assertEquals(listOf(bank), other.load())
        val edit = bank.copy(confirmedAt = 2)
        assertFalse(other.save(edit, null))
        assertFalse(other.save(edit.copy(id = "new"), bank))
        assertTrue(other.save(edit, bank))
        assertFalse(accounts.save(bank, bank))
        assertFalse(accounts.remove(bank))
        assertEquals(listOf(edit), accounts.load())
        assertTrue(accounts.remove(edit))
        assertFalse(other.save(bank, edit))
        assertEquals(emptyList<MoneyAccount>(), other.load())
    }

    @Test fun validatesIdentityNameCurrencyAndConfirmation() {
        for (invalid in listOf(bank.copy(id = ""), bank.copy(id = "bad id"), bank.copy(name = " "),
            bank.copy(name = "a".repeat(41)), bank.copy(name = "daily\n"), bank.copy(currency = "ZZZ"),
            bank.copy(confirmedAt = 0))) {
            assertFalse(accounts.save(invalid, null))
        }
        assertTrue(accounts.save(bank, null))
        assertFalse(accounts.save(bank.copy(id = "b", name = " DAILY "), null))
        assertEquals(listOf(bank), accounts.load())
    }

    @Test fun onlyOneNonCashAccountCanClaimASupportedAppUntilUnlinked() {
        val linked = bank.copy(linkedApp = "com.maybank2u.life")
        val other = linked.copy(id = "b", name = "reserve")
        assertFalse(accounts.save(linked.copy(kind = AccountKind.CASH), null))
        assertFalse(accounts.save(linked.copy(linkedApp = "unsupported.app"), null))
        assertTrue(accounts.save(linked, null))
        assertFalse(MoneyAccountStore(storage, cipher).save(other, null))
        assertEquals(listOf(linked), accounts.load())
        assertTrue(accounts.save(bank, linked))
        assertTrue(accounts.save(other, null))
        assertFalse(accounts.save(linked, bank))
        assertEquals(listOf(bank, other), accounts.load())
    }

    @Test fun legacyAndRetiredAppRecordsRemainReadableAndEditable() {
        val legacy = """{"id":"bank-1","name":"Daily","kind":"BANK","currency":"MYR","openingMinor":-125,"confirmedAt":1,"included":true}"""
        val other = bank.copy(id = "b", name = "reserve")
        val retired = Json.encodeToString(other.copy(linkedApp = "retired.app"))
        fields["accounts_encrypted"] = cipher.encrypt("[$legacy,$retired]")
        assertEquals(listOf(bank, other), accounts.load())
        val edit = other.copy(name = "travel")
        assertTrue(accounts.save(edit, other))
        assertEquals(listOf(bank, edit), accounts.load())
    }

    @Test fun creditMustBeExcludedAndNonnegative() {
        val credit = bank.copy(kind = AccountKind.CREDIT, included = false)
        assertFalse(accounts.save(credit, null))
        assertFalse(accounts.save(credit.copy(openingMinor = 1, included = true), null))
        assertTrue(accounts.save(credit.copy(openingMinor = 1), null))
    }

    @Test fun unreadableOrInvalidDataCannotBeReplaced() {
        assertTrue(accounts.save(bank, null))
        val key = fields.keys.single()
        for (bad in listOf("broken", cipher.encrypt("["), cipher.encrypt(Json.encodeToString(listOf(bank, bank))),
            cipher.encrypt(Json.encodeToString(listOf(bank.copy(confirmedAt = 0)))))) {
            fields[key] = bad
            assertNull(accounts.load())
            assertFalse(accounts.save(bank.copy(id = "b", name = "other"), null))
            assertFalse(accounts.remove(bank))
            assertEquals(bad, fields[key])
        }
    }

    @Test fun failedCommitRestoresPreviousSnapshot() {
        assertTrue(accounts.save(bank, null))
        failNextCommit = true
        assertFalse(accounts.remove(bank))
        assertEquals(listOf(bank), accounts.load())
    }

    @Test fun confirmationsSurviveEditsReloadAndFailedWritesWithoutChangingOpening() {
        assertTrue(accounts.save(bank, null))
        val first = BalanceConfirmation(10, 10125, "98.00")
        assertTrue(accounts.confirm(bank, first))
        val updated = MoneyAccountStore(storage, cipher).load()!!.single()
        assertEquals(bank.copy(confirmations = listOf(first)), updated)
        assertFalse(accounts.confirm(bank, first.copy(at = 12)))
        assertFalse(accounts.confirm(updated, first))
        assertFalse(accounts.save(updated.copy(confirmations = emptyList()), updated))
        assertFalse(accounts.save(updated.copy(openingMinor = 0), updated))
        assertTrue(accounts.save(updated.copy(name = "main"), updated))
        val main = accounts.load()!!.single()
        failNextCommit = true
        assertFalse(accounts.confirm(main, BalanceConfirmation(20, 500, "101.25")))
        assertEquals(main, accounts.load()!!.single())
        assertTrue(accounts.confirm(main, BalanceConfirmation(20, 500, "101.25")))
        val latest = accounts.load()!!.single()
        assertEquals(2, latest.confirmations.size)
        assertTrue(accounts.undoConfirmation(latest))
        assertFalse(accounts.undoConfirmation(latest))
        val undone = accounts.load()!!.single()
        assertTrue(undone.confirmations.last().undone)
        assertEquals(first, undone.confirmations.first())
        assertEquals(BigDecimal("101.25"), my.hana.meena.data.finance.estimateBalances(listOf(undone), emptyList(), 30).single().amount)
    }

    @Test fun invalidCorrectionsCannotOverwriteTheAccount() {
        val credit = bank.copy(kind = AccountKind.CREDIT, included = false, openingMinor = 100)
        assertTrue(accounts.save(credit, null))
        for (bad in listOf(BalanceConfirmation(1, 0, "1.00"), BalanceConfirmation(10, -1, "1.00"),
            BalanceConfirmation(10, 100, "NaN"), BalanceConfirmation(10, 100, "1e1000000"))) {
            assertFalse(accounts.confirm(credit, bad))
        }
        assertEquals(credit, accounts.load()!!.single())
    }

    @Test fun independentStoresDoNotLoseConcurrentCreates() {
        val pool = Executors.newFixedThreadPool(4)
        try {
            val rows = (1..16).map { bank.copy(id = "id-$it", name = "account $it") }
            val writes = rows.map { row -> pool.submit<Boolean> { MoneyAccountStore(storage, cipher).save(row, null) } }
            writes.forEach { assertTrue(it.get()) }
            assertEquals(rows.toSet(), accounts.load()?.toSet())
        } finally {
            pool.shutdownNow()
        }
    }
}
