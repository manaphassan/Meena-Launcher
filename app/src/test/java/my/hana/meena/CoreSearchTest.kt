package my.hana.meena

import my.hana.meena.data.finance.Markets
import my.hana.meena.ui.hubs.CoreTool
import my.hana.meena.ui.hubs.matchTools
import my.hana.meena.ui.hubs.quickMath
import org.junit.Assert.*
import org.junit.Test

class CoreSearchTest {
    @Test fun searchesAreLocalAndSeparateFromAppResults() {
        assertTrue(matchTools("  ").isEmpty())
        assertEquals(CoreTool.PHONE, matchTools(" BATTERY ").first())
        assertEquals(CoreTool.STORAGE, matchTools("storage").first())
        assertEquals(CoreTool.THEME, matchTools("theme").first())
        assertEquals(CoreTool.CALCULATOR, matchTools("convert").first())
        assertEquals(CoreTool.REVIEW, matchTools("unused").first())
        assertTrue(matchTools("unrelated app").isEmpty())
    }

    @Test fun baseMismatchNeverBecomesAConversion() {
        val rows = """[{"base":"USD","quote":"EUR","date":"2026-01-01","rate":0.9}]"""
        assertTrue(Markets.parse(rows, expectedBase = "MYR").isEmpty())
        assertEquals(1, Markets.parse(rows, expectedBase = "USD").size)
        assertTrue(Markets.parse(rows.replace("base", "missing"), expectedBase = "USD").isEmpty())
    }

    @Test fun naturalUnitsAreRecognised() {
        assertEquals("1 mi", quickMath("1.609344 km to miles", null))
        assertEquals("1 kg", quickMath("1000 grams to kilograms", null))
        assertEquals("32 f", quickMath("0 celsius to fahrenheit", null))
    }
}
