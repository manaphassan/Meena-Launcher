package my.hana.meena

import android.hardware.SensorManager
import my.hana.meena.data.system.SensorRules
import org.junit.Assert.assertEquals
import org.junit.Test

class SensorRulesTest {

    @Test
    fun fieldBands() {
        assertEquals(SensorRules.Field.WEAK, SensorRules.field(12f))
        assertEquals(SensorRules.Field.NORMAL, SensorRules.field(45f))
        assertEquals(SensorRules.Field.STRONG, SensorRules.field(180f))
    }

    @Test
    fun calibrationFromAccuracy() {
        assertEquals(SensorRules.Calibration.CHECKING, SensorRules.calibration(null))
        assertEquals(SensorRules.Calibration.GOOD, SensorRules.calibration(SensorManager.SENSOR_STATUS_ACCURACY_HIGH))
        assertEquals(SensorRules.Calibration.OKAY, SensorRules.calibration(SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM))
        assertEquals(SensorRules.Calibration.NEEDS_CALIBRATING, SensorRules.calibration(SensorManager.SENSOR_STATUS_ACCURACY_LOW))
        assertEquals(SensorRules.Calibration.NEEDS_CALIBRATING, SensorRules.calibration(SensorManager.SENSOR_STATUS_UNRELIABLE))
    }

    @Test
    fun magnitude() {
        assertEquals(5f, SensorRules.magnitude(3f, 4f, 0f), 0.001f)
    }
}
