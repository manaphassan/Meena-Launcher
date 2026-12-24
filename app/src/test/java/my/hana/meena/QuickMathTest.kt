package my.hana.meena

import my.hana.meena.data.finance.ExchangeRateItem
import my.hana.meena.data.finance.ExchangeRatesData
import my.hana.meena.ui.hubs.isCurrencyQuery
import my.hana.meena.ui.hubs.quickMath
import my.hana.meena.ui.hubs.mathDisplay
import my.hana.meena.ui.hubs.conversionTargets
import my.hana.meena.ui.hubs.conversionParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickMathTest {
    @Test fun precedenceSignsAndDecimals() {
        assertEquals("14", quickMath("2 + 3 * 4", null))
        assertEquals("-10", quickMath("-(2 + 3) × 8 ÷ 4", null))
        assertEquals("2", quickMath("12/3/2", null))
        assertEquals("0.3", quickMath(".1 + 0.2", null))
        assertEquals("-6", quickMath("3*-2", null))
    }

    @Test fun exactCancellationRejectsZeroDivisorsBeforeRounding() {
        assertNull(quickMath("1/(1-1/3*3)", null))
        assertNull(quickMath("1/(1/3+1/6-1/2)", null))
        assertEquals("0", quickMath("1/7*7-1", null))
        assertEquals("0." + "3".repeat(34), quickMath("1/3", null))
    }

    @Test fun tinyNonzeroDivisorsRemainMeaningful() {
        val tiny = "0." + "0".repeat(39) + "1"
        assertEquals("1" + "0".repeat(40), quickMath("1/(1-1/3*3+$tiny)", null))
        assertEquals("-1", quickMath("$tiny/(1/3-$tiny-1/3)", null))
    }

    @Test fun percentagesDiscountsAndShares() {
        assertEquals("198", quickMath("200 + 10% - 10%", null))
        assertEquals("20", quickMath("200 * 10%", null))
        assertNull(quickMath("1/(1/3-100%)", null))
        assertEquals("0.15", quickMath("15%", null))
        assertEquals("30", quickMath("15% of 200", null))
        assertEquals("170", quickMath("15% off 200", null))
        assertEquals("170", quickMath("200 - 15%", null))
        assertEquals("230", quickMath("200 + 15%", null))
        assertEquals("20", quickMath("120 split 6", null))
        assertEquals("3.33", quickMath("split 10 by 3", null))
    }

    @Test fun unitsStayWithinTheirDimension() {
        assertEquals("1609.344 m", quickMath("1 mi to m", null))
        assertEquals("2.54 cm", quickMath("1 in in cm", null))
        assertEquals("2500 g", quickMath("2.5KG in g", null))
        assertEquals("16 oz", quickMath("1 lb to oz", null))
        assertEquals("32 f", quickMath("0 °C to °F", null))
        assertEquals("-40 c", quickMath("-40f to c", null))
        assertEquals("273.15 k", quickMath("0 c to k", null))
        assertNull(quickMath("1 kg to m", null))
    }

    private val rates = ExchangeRatesData("EUR", "", listOf(
        ExchangeRateItem("USD", 0.8, 1.25), ExchangeRateItem("MYR", 0.2, 5.0)
    ))

    @Test fun currencyUsesTheSuppliedBaseInBothDirections() {
        assertTrue(isCurrencyQuery("10 USD to myr"))
        assertFalse(isCurrencyQuery("1 lbs to kg"))
        assertFalse(isCurrencyQuery("usd to myr"))
        assertEquals("8 eur", quickMath("10usd to eur", rates))
        assertEquals("12.5 usd", quickMath("10 eur in usd", rates))
        assertEquals("40 myr", quickMath("10 USD to rm", rates))
        assertNull(quickMath("10 usd to myr", null))
        assertNull(quickMath("10 usd to jpy", rates))
        for (bad in listOf(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            val invalid = rates.copy(rates = listOf(ExchangeRateItem("USD", bad, bad)))
            assertNull(quickMath("10 usd to eur", invalid))
            assertNull(quickMath("10 eur to usd", invalid))
        }
    }

    @Test fun displayRoundsWithoutChangingTheUnderlyingResult() {
        val raw = requireNotNull(quickMath("10 km to miles", null))
        assertEquals("6.2137 mi", mathDisplay(raw))
        assertTrue(raw.startsWith("6.2137119"))
        assertEquals("41.74 myr", mathDisplay("41.739711161 myr"))
        assertEquals("1.00 usd", mathDisplay("1 usd"))
        assertEquals("0.000001 km", mathDisplay("0.000001 km"))
        assertEquals("0.33333333", mathDisplay(requireNotNull(quickMath("1/3", null))))
        assertEquals("-0.000002", mathDisplay("-0.000002"))
    }

    @Test fun localUnitPairsAreCompatibleAndDoNotNeedRates() {
        assertEquals("100 sen", quickMath("1 ringgit to sen", null))
        assertEquals("2.5 myr", quickMath("250 sen to rm", null))
        assertFalse(isCurrencyQuery("1 myr to sen"))
        assertEquals("10000 sqm", quickMath("1 hectare to sqm", null))
        assertEquals("4046.8564224 sqm", quickMath("1 acre to sqm", null))
        assertEquals("1000 ml", quickMath("1 litre to ml", null))
        assertEquals("0.09290304 sqm", quickMath("1 sqft to sqm", null))
        assertNull(quickMath("2 kg to l", null))
        assertTrue("mi" in conversionTargets("km", emptyList()))
        assertFalse("kg" in conversionTargets("km", emptyList()))
        assertEquals(listOf("sen"), conversionTargets("myr", emptyList()))
        assertEquals("km" to "mi", conversionParts("12 km to miles")?.second)
        assertNull(conversionParts("12 km to lb"))
    }

    @Test fun amountFirstShortcutsNeverAssumeATaxRate() {
        assertEquals("106", quickMath("100 tax 6", null))
        assertEquals("108", quickMath("100 tax 8%", null))
        assertEquals("85", quickMath("100 off 15", null))
        assertEquals("25", quickMath("100 split 4", null))
        assertNull(quickMath("100 tax", null))
        assertNull(quickMath("100 off 110", null))
    }

    @Test fun rejectsIncompleteUnsafeAndExcessiveInput() {
        for (query in listOf(
            "", "1+", "1 2", "1..2", "()", "(1+2", "2(3)", "3/0", "1/(2-2)",
            "10 split 0", "10 split 2.5", "101% off 40", "1e99", "run(1)", "1+2;3",
            "1+".repeat(100) + "1", "(".repeat(32) + "1" + ")".repeat(32)
        )) assertNull(query, quickMath(query, rates))
    }
}
