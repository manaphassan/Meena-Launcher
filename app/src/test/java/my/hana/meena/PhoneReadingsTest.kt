package my.hana.meena

import my.hana.meena.data.system.DeviceTelemetryHelper
import my.hana.meena.data.system.RealDeviceTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneReadingsTest {
    @Test fun missingSensorsDoNotImplyNormalTemperatureOrThermalStatus() {
        val readings = RealDeviceTelemetry()
        assertNull(readings.batteryTemperatureC)
        assertNull(readings.thermalStatus)
        assertNull(readings.storage)
        assertNull(DeviceTelemetryHelper.temperatureC(Int.MIN_VALUE))
    }

    @Test fun temperaturePreservesTenthsAndSignedReadings() {
        assertEquals(32.7, DeviceTelemetryHelper.temperatureC(327))
        assertEquals(0.0, DeviceTelemetryHelper.temperatureC(0))
        assertEquals(-0.1, DeviceTelemetryHelper.temperatureC(-1))
    }

    @Test fun storageUsesBytesBeforeRounding() {
        val total = 128_000_000_000L
        val reading = requireNotNull(DeviceTelemetryHelper.storage(total, 32_000_000_001L))
        assertEquals(95_999_999_999L, reading.usedBytes)
        assertEquals(75, reading.usedPercent)
        assertEquals(100, DeviceTelemetryHelper.storage(total, 0)?.usedPercent)
        assertEquals(0, DeviceTelemetryHelper.storage(total, total)?.usedPercent)
    }

    @Test fun invalidStorageDoesNotLookEmptyOrFull() {
        assertNull(DeviceTelemetryHelper.storage(0, 0))
        assertNull(DeviceTelemetryHelper.storage(10, -1))
        assertNull(DeviceTelemetryHelper.storage(10, 11))
    }
}
