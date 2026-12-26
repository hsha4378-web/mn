package com.mn.p2paim

import android.app.Application
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import com.mn.p2paim.core.LatLon
import com.mn.p2paim.device.OrientationTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OrientationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val sensors = shadowOf(context.getSystemService(SensorManager::class.java))
    private val compass = ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR)
    private val gyro = ShadowSensor.newInstance(Sensor.TYPE_GAME_ROTATION_VECTOR)

    /** An upright phone with its camera at [az] in the sensor's own frame; repeated until the smoothing settles. */
    private fun send(sensor: Sensor, az: Double) = repeat(60) {
        val h = Math.toRadians(-az) / 2
        val k = sqrt(0.5)
        val q = floatArrayOf((cos(h) * k).toFloat(), (sin(h) * k).toFloat(), (sin(h) * k).toFloat(), (cos(h) * k).toFloat())
        sensors.sendSensorEventToListeners(SensorEventBuilder.newBuilder().setSensor(sensor).setValues(q).build())
    }

    @Test fun compassThenCalibratedGyroscope() {
        sensors.addSensor(compass)
        sensors.addSensor(gyro)
        val t = OrientationTracker(context)
        t.start()
        t.setPlace(LatLon(35.5613, 45.4304), 800.0)
        send(compass, 90.0)
        send(gyro, 217.0) // the gyroscope starts at any angle
        val declination = t.pose!!.azimuth - 90
        assertEquals("east in Kurdistan", 5.5, declination, 1.0)

        t.calibrate("sun", 101.0) // the truth: the compass was wrong
        assertEquals(101.0, t.pose!!.azimuth, 0.05)
        send(compass, 40.0) // a steel tower disturbs the compass
        assertEquals(101.0, t.pose!!.azimuth, 0.05)
        send(gyro, 237.0) // the phone turns 20 degrees to the right
        assertEquals(121.0, t.pose!!.azimuth, 0.05)

        t.stop()
        assertNull("the gyroscope's zero is lost", t.calibration)
    }
}
