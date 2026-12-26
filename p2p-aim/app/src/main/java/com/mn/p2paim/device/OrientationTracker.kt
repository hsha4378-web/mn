package com.mn.p2paim.device

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mn.p2paim.core.Geo
import com.mn.p2paim.core.LatLon
import com.mn.p2paim.core.Pose
import kotlin.math.sqrt

/**
 * Which way the phone points. Until calibrated it uses the magnetic compass, which steel towers and dishes
 * disturb. After calibration against something in a known direction it uses the gyroscope alone, which they do not.
 */
class OrientationTracker(context: Context) : SensorEventListener {
    data class Calibration(val label: String, val offset: Double, val at: Long)

    var pose by mutableStateOf<Pose?>(null)
        internal set
    var calibration by mutableStateOf<Calibration?>(null)
        internal set

    /** Strength of the magnetic field in microtesla; the earth's own is 25 to 65. */
    var field by mutableStateOf<Float?>(null)
        private set

    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val compass: Sensor? = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gyro: Sensor? = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val magnet: Sensor? = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    val available get() = compass != null

    private var compassR: FloatArray? = null
    private var gyroR: FloatArray? = null
    private var declination = 0.0

    val fieldIsOdd get() = field?.let { it < 22 || it > 70 } ?: false

    fun start() {
        compass?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyro?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magnet?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    /** The gyroscope's zero direction is lost once it stops, and the calibration with it. */
    fun stop() {
        manager.unregisterListener(this)
        calibration = null
        compassR = null
        gyroR = null
        pose = null
    }

    fun setPlace(p: LatLon, altitude: Double) {
        declination = GeomagneticField(p.lat.toFloat(), p.lon.toFloat(), altitude.toFloat(), System.currentTimeMillis())
            .declination.toDouble()
    }

    /** Call while the camera's cross is on something whose true azimuth is known. */
    fun calibrate(label: String, trueAzimuth: Double) {
        val r = (if (gyro != null) gyroR else compassR) ?: return
        calibration = Calibration(label, Geo.norm180(trueAzimuth - Pose(r, 0.0).rawAzimuth), SystemClock.elapsedRealtime())
        update()
    }

    fun clearCalibration() {
        calibration = null
        update()
    }

    override fun onSensorChanged(e: SensorEvent) {
        when (e.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> compassR = blend(compassR, e)
            Sensor.TYPE_GAME_ROTATION_VECTOR -> gyroR = blend(gyroR, e)
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val m = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
                field = field?.let { it + (m - it) * 0.1f } ?: m
                return
            }
        }
        val active = if (calibration != null && gyro != null) Sensor.TYPE_GAME_ROTATION_VECTOR else Sensor.TYPE_ROTATION_VECTOR
        if (e.sensor.type == active) update()
    }

    private fun update() {
        val c = calibration
        val r = if (c != null && gyro != null) gyroR else compassR
        pose = r?.let { Pose(it, c?.offset ?: declination) }
    }

    /** A new array each time, lightly smoothed against hand shake. */
    private fun blend(old: FloatArray?, e: SensorEvent): FloatArray {
        val r = FloatArray(9)
        SensorManager.getRotationMatrixFromVector(r, e.values)
        if (old != null) for (i in r.indices) r[i] = old[i] + (r[i] - old[i]) * 0.3f
        return r
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
