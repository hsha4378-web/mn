package com.mn.p2paim.device

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.pow

/** Air pressure: tells within about a metre how far the phone was carried up. Not every phone has the sensor. */
class Barometer(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = manager.getDefaultSensor(Sensor.TYPE_PRESSURE)
    val available get() = sensor != null

    /** Smoothed, in hPa. */
    var pressure by mutableStateOf<Double?>(null)
        private set

    fun start() { sensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) } }

    fun stop() {
        manager.unregisterListener(this)
        pressure = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        val p = e.values[0].toDouble()
        pressure = pressure?.let { it + (p - it) * 0.1 } ?: p
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    companion object {
        /** Metres climbed between two pressures (standard atmosphere, so sea level need not be known). */
        fun climb(ground: Double, now: Double) = altitude(now) - altitude(ground)
        private fun altitude(p: Double) = 44330 * (1 - (p / 1013.25).pow(1 / 5.255))
    }
}
