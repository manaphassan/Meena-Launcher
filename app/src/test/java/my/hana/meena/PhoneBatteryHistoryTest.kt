package my.hana.meena

import my.hana.meena.data.system.BatteryRules
import my.hana.meena.data.system.BatterySample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneBatteryHistoryTest {
    private val now = 10 * BatteryRules.WINDOW_MS
    private val first = BatterySample(now - 600_000, 42, true, -1)
    private val latest = BatterySample(now, 47, true, 0)

    @Test fun legacyRowsHaveNoTemperatureAndSignedTenthsSurvive() {
        val samples = listOf(first, latest)
        assertEquals(samples, BatteryRules.decode(BatteryRules.encode(samples)))
        assertEquals(listOf(BatterySample(1, 50, false)), BatteryRules.decode("1,50,0;2,50,x"))
    }

    @Test fun temperatureChangesCountButDuplicateBroadcastsDoNot() {
        val warmer = latest.copy(level = first.level)
        val history = BatteryRules.append(listOf(first), warmer)
        assertEquals(listOf(first, warmer), history)
        assertEquals(history, BatteryRules.append(history, warmer.copy(atMillis = now + 1)))
    }

    @Test fun historyDropsExpiredAndFutureRowsAndCapsTheNewestReadings() {
        val old = latest.copy(atMillis = now - 2 * BatteryRules.WINDOW_MS - 1)
        assertEquals(listOf(latest), BatteryRules.append(listOf(old, latest.copy(atMillis = now + 1)), latest))
        val many = (201 downTo 1).map { first.copy(atMillis = now - it) }
        assertEquals(many.takeLast(199) + latest, BatteryRules.append(many, latest))
    }

    @Test fun temperatureCanCrossPlugChangesButChargeComparisonCannot() {
        val unplugged = first.copy(atMillis = now - 300_000, charging = false, temperatureTenths = null)
        val trend = BatteryRules.trend(listOf(first, unplugged, latest), now)
        assertEquals(first, trend.temperatureStart)
        assertNull(trend.chargeStart)
        assertEquals(first, BatteryRules.trend(listOf(first, latest), now).chargeStart)
    }

    @Test fun temperatureUpdatesDoNotMoveTheLastLevelChangeForExistingEstimates() {
        val start = first.copy(atMillis = now - 1_800_000)
        val changed = latest.copy(atMillis = now - 300_000, temperatureTenths = -1)
        val levels = listOf(start, changed)
        assertEquals(BatteryRules.minutesTo(levels, now, true, 100),
            BatteryRules.minutesTo(levels + latest, now, true, 100))
    }

    @Test fun noComparisonForSingleMissingOrOutOfWindowReadings() {
        val trend = BatteryRules.trend(listOf(first.copy(atMillis = now - BatteryRules.WINDOW_MS - 1), latest, first.copy(atMillis = now + 1)), now)
        assertNull(trend.temperatureStart)
        assertNull(trend.chargeStart)
        val missing = BatteryRules.trend(listOf(first, latest.copy(charging = false, temperatureTenths = null)), now)
        assertNull(missing.temperatureStart)
        assertNull(missing.chargeStart)
    }
}
