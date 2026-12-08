package my.hana.meena.data.system

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

/** What the compass check found. [compassAccuracy] is a SensorManager.SENSOR_STATUS_* value, null until Android says. */
data class SensorReport(
    val hasCompass: Boolean,
    val hasGyro: Boolean,
    val compassAccuracy: Int? = null,
    val fieldMicroTesla: Float? = null,
    val gyroMoved: Boolean = false
)

/** The check's rules, free of Android so they can be unit-tested. */
object SensorRules {
    enum class Field { WEAK, NORMAL, STRONG }
    enum class Calibration { CHECKING, GOOD, OKAY, NEEDS_CALIBRATING }

    /**
     * Earth's field is about 25 to 65 µT at the surface (NOAA, World Magnetic Model). Readings
     * well outside that mean metal, a magnet or a charger is pulling the compass off.
     */
    fun field(microTesla: Float): Field = when {
        microTesla < 20f -> Field.WEAK
        microTesla > 70f -> Field.STRONG
        else -> Field.NORMAL
    }

    fun calibration(accuracy: Int?): Calibration = when (accuracy) {
        null -> Calibration.CHECKING
        SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> Calibration.GOOD
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> Calibration.OKAY
        else -> Calibration.NEEDS_CALIBRATING
    }

    /** Turning faster than this (rad/s) counts as the gyroscope reacting. */
    const val GYRO_MOVED = 0.1f

    fun magnitude(x: Float, y: Float, z: Float): Float = sqrt(x * x + y * y + z * z)
}

/**
 * Reads the magnetometer and gyroscope for the compass check. No permission needed. Call [stop]
 * when the check closes so the sensors never run in the background.
 * https://developer.android.com/reference/android/hardware/SensorEvent#accuracy
 */
class SensorCheck(context: Context, private val onReport: (SensorReport) -> Unit) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val magnet: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val gyro: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private var report = SensorReport(hasCompass = magnet != null, hasGyro = gyro != null)
    private var lastFieldSent = 0L

    fun start() {
        report = SensorReport(hasCompass = magnet != null, hasGyro = gyro != null)
        onReport(report)
        magnet?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        gyro?.let { sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val v = event.values
        when (event.sensor.type) {
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val accuracyChanged = event.accuracy != report.compassAccuracy
                report = report.copy(compassAccuracy = event.accuracy, fieldMicroTesla = SensorRules.magnitude(v[0], v[1], v[2]))
                // The field number moves constantly; a few updates a second is plenty to read.
                val now = SystemClock.uptimeMillis()
                if (accuracyChanged || now - lastFieldSent >= 300L) {
                    lastFieldSent = now
                    onReport(report)
                }
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (!report.gyroMoved && SensorRules.magnitude(v[0], v[1], v[2]) > SensorRules.GYRO_MOVED) {
                    report = report.copy(gyroMoved = true)
                    onReport(report)
                }
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD && accuracy != report.compassAccuracy) {
            report = report.copy(compassAccuracy = accuracy)
            onReport(report)
        }
    }
}
