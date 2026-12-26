package com.mn.p2paim.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.mn.p2paim.core.Averager
import com.mn.p2paim.core.LatLon

/** The phone's own position, averaged for as long as it stays in one place. */
class LocationTracker(private val context: Context) : LocationListener {
    var fix by mutableStateOf<Averager.Fix?>(null)
        internal set
    var gpsOff by mutableStateOf(false)
        private set
    var permitted by mutableStateOf(false)
        private set

    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val averager = Averager()
    private var running = false

    fun start() {
        permitted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!permitted || running) return
        try {
            gpsOff = !manager.isProviderEnabled(LocationManager.GPS_PROVIDER)
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, this, Looper.getMainLooper())
            running = true
        } catch (_: IllegalArgumentException) {
            gpsOff = true // the phone has no GPS
        } catch (_: SecurityException) {
            permitted = false
        }
    }

    fun stop() {
        manager.removeUpdates(this)
        running = false
    }

    fun restartAverage() {
        averager.reset()
        fix = null
    }

    override fun onLocationChanged(l: Location) {
        if (!l.hasAccuracy() || l.accuracy > 60) return
        fix = averager.add(LatLon(l.latitude, l.longitude), l.accuracy.toDouble(), if (l.hasAltitude()) l.altitude else null)
    }

    override fun onProviderEnabled(provider: String) { gpsOff = false }
    override fun onProviderDisabled(provider: String) { gpsOff = true }

    @Deprecated("Still called on Android 8 and 9, where the interface has no default for it")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
}
