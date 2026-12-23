package my.hana.meena

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.encodeToString
import my.hana.meena.data.model.MeenaUserSettings
import my.hana.meena.data.preferences.parseBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BackupValidationTest {
    private val backupJson = Json { encodeDefaults = true }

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
