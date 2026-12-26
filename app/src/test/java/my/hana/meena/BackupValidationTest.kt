package my.hana.meena

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.encodeToString
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.preferences.encodeSettings
import my.hana.meena.data.preferences.parseBackup
import my.hana.meena.data.preferences.readBackup
import my.hana.meena.data.preferences.MAX_BACKUP_BYTES
import my.hana.meena.data.system.FileTooLarge
import my.hana.meena.data.preferences.restoreSections
import my.hana.meena.data.system.readLimitedUtf8
import my.hana.meena.data.system.RollbackFailed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertThrows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BackupValidationTest {
    private val backupJson = Json { encodeDefaults = true }

    @Test fun moneyTilesKeepOnlyOpaquePinsWithoutChangingOtherSettings() {
        val account = "account:3cf735f0-c371-4c4a-bd43-2a8b604ca732"
        val valid = mapOf(account to "medium", "budget" to "wide")
        val settings = MeenaUserSettings(isLeftHanded = true, pinnedAppIds = listOf("app.one"),
            moneyTiles = valid + mapOf("account:daily wallet" to "small", "review" to "off",
                "spending" to "rm 42", "wallet" to "wide"))
        val raw = backupJson.encodeToString(settings)
        val clean = settings.copy(moneyTiles = valid)
        assertEquals(clean, backupJson.decodeFromString<MeenaUserSettings>(encodeSettings(settings)))
        val expected = clean.migrate()
        assertEquals(expected, parseBackup(raw)?.settings)
        assertEquals(expected, parseBackup("""{"meena_backup_version":1,"settings":$raw}""")?.settings)
    }

    @Test fun spendingFilesAboveTheEnvelopeLimitRestoreOnlyTransactions() {
        val row = """{"id":"one","bank":"test","bankCode":"t","merchant":"shop","channel":"card","amount":1.0,"timestamp":1,"formattedTime":"t"}"""
        val raw = "[$row" + " ".repeat(MAX_BACKUP_BYTES) + "]"
        val plan = requireNotNull(parseBackup(readBackup(raw.byteInputStream())))
        assertEquals(raw, plan.transactions)
        assertNull(plan.settings)
        assertNull(plan.holdings)
        assertNull(plan.budgets)
        assertNull(plan.sheetUrl)
        assertNull(parseBackup("[{}]"))
        assertThrows(FileTooLarge::class.java) { readBackup(("{" + " ".repeat(MAX_BACKUP_BYTES)).byteInputStream()) }
    }

    @Test fun streamLimitCountsBytesAndStopsAtFirstExcessByte() {
        assertEquals("é", readLimitedUtf8("é".byteInputStream(), 2))
        val input = ByteArray(10000).inputStream()
        assertThrows(IllegalArgumentException::class.java) { readLimitedUtf8(input, 2) }
        assertEquals(9997, input.available())
    }

    @Test fun failedOrThrowingSectionRestoresOriginalSettings() = runBlocking {
        var settings = "before"
        for (throws in listOf(false, true)) {
            val result = restoreSections({ settings = "after" }, { settings = "before" }) {
                if (throws) error("write failed")
                false
            }
            assertEquals(false, result)
            assertEquals("before", settings)
        }
        assertEquals(true, restoreSections({ settings = "after" }, { settings = "before" }) { true })
        assertEquals("after", settings)
    }

    @Test fun failedInitialSaveDoesNotUndoAnUncommittedChange() = runBlocking {
        assertEquals(false, restoreSections({ error("save failed") }, { throw AssertionError("unexpected undo") }) {
            throw AssertionError("unexpected next write")
        })
    }

    @Test fun cancellationAfterSaveRollsBackAndPropagates() {
        var undos = 0
        assertThrows(CancellationException::class.java) {
            runBlocking { restoreSections({}, { undos++ }) { throw CancellationException() } }
        }
        assertEquals(1, undos)
    }

    @Test fun incompleteRecoveryIsNotAnOrdinaryFailure() {
        assertThrows(RollbackFailed::class.java) {
            runBlocking { restoreSections({}, { error("disk full") }) { false } }
        }
    }

    @Test fun badLegacySheetCanBeRecoveredOnlyWithExplicitOptIn() {
        val raw = """{"meena_backup_version":1,"settings":{"isLeftHanded":true},"finance_sheet_url":"not a url"}"""
        assertNull(parseBackup(raw))
        val recovered = requireNotNull(parseBackup(raw, skipInvalidSheet = true))
        assertEquals(true, recovered.settings?.isLeftHanded)
        assertNull(recovered.sheetUrl)
        assertNull(parseBackup(raw.replace("true", "[]"), skipInvalidSheet = true))
    }

    @Test fun completeEnvelopeRetainsSettingsAndSpendingSections() {
        val settings = MeenaUserSettings(isLeftHanded = true, baseTheme = "midnight").migrate()
        val encoded = backupJson.encodeToString(settings)
        val budgets = JsonPrimitive("""{"food":12.5}""")
        val input = """{"meena_backup_version":1,"settings":$encoded,"spending_transactions":"[]","spending_budgets":$budgets,"finance_holdings":"[]","finance_sheet_url":""}"""
        val plan = requireNotNull(parseBackup(input))
        assertEquals(settings, plan.settings)
        assertEquals(budgets.content, plan.budgets)
        assertEquals("[]", plan.transactions)
        assertEquals(0, plan.holdings?.size)
    }
    @Test fun legacySettingsAllowRetiredFieldsButNotUnknownOnlyObjects() {
        assertEquals(true, parseBackup("""{"isLeftHanded":true,"geminiOld":true}""")?.settings?.isLeftHanded)
        for (raw in listOf("{}", "[]", "null", "bad", """{"other":1}""", """{"defaultHubIndex":"2"}""")) {
            assertNull(raw, parseBackup(raw))
        }
    }

    @Test fun requiresSupportedVersionAndSomethingToRestore() {
        for (version in listOf("0", "2", "1.1", "\"1\"", "null")) {
            assertNull(parseBackup("""{"meena_backup_version":$version,"settings":{"isLeftHanded":true}}"""))
        }
        assertNull(parseBackup("""{"isLeftHanded":true,"finance_holdings":null}"""))
        assertNull(parseBackup("""{"meena_backup_version":1,"other":true}"""))
        assertNull(parseBackup("""{"meena_backup_version":1,"settings":{"other":true}}"""))
        assertNull(parseBackup("""{"meena_backup_version":1,"finance_sheet_url":""}"""))
    }

    @Test fun invalidLaterSectionRejectsEntirePlan() {
        for (section in listOf(
            "\"spending_transactions\":\"[{}]\"",
            "\"spending_budgets\":\"[]\"",
            "\"finance_holdings\":[]",
            "\"finance_holdings\":\"[{}]\"",
            "\"finance_sheet_url\":null",
            "\"finance_sheet_url\":\"not a url\"",
        )) {
            assertNull(section, parseBackup("""{"meena_backup_version":1,"settings":{"isLeftHanded":true},$section}"""))
        }
    }

    @Test fun validatesEveryHoldingBeforeMerge() {
        val row = """{"symbol":"ABC","name":"ABC","shares":2,"averageCost":0,"currentPrice":0}"""
        fun backup(rows: String) = parseBackup("""{"meena_backup_version":1,"finance_holdings":${JsonPrimitive(rows)}}""")
        assertEquals("ABC", backup("[$row]")?.holdings?.single()?.symbol)
        assertNull(backup("[$row,{}]"))
        assertNull(backup("[${row.replace(":2", ":-1")}]"))
        assertNotNull(parseBackup("""{"meena_backup_version":1,"spending_transactions":"[]","spending_budgets":"{}","finance_holdings":"[]","finance_sheet_url":""}"""))
    }
}
