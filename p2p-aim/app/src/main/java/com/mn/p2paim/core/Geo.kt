package com.mn.p2paim.core

import kotlin.math.*

data class LatLon(val lat: Double, val lon: Double)

/** Direction from one place to another. [azimuth] is from true north, [elevation] above the horizontal. */
data class Look(val azimuth: Double, val elevation: Double, val distance: Double)

object Geo {
    const val EARTH_R = 6_371_000.0

    /** Radio waves bend slightly along the earth; the usual model is an earth 4/3 as large. */
    const val K = 4.0 / 3.0

    private const val A = 6_378_137.0
    private const val E2 = 6.69437999014e-3

    private fun ecef(p: LatLon, h: Double): DoubleArray {
        val la = Math.toRadians(p.lat)
        val lo = Math.toRadians(p.lon)
        val n = A / sqrt(1 - E2 * sin(la).pow(2))
        return doubleArrayOf((n + h) * cos(la) * cos(lo), (n + h) * cos(la) * sin(lo), (n * (1 - E2) + h) * sin(la))
    }

    /** Heights are metres above sea level, antenna included. Exact on the WGS84 ellipsoid. */
    fun look(from: LatLon, hFrom: Double, to: LatLon, hTo: Double): Look {
        val a = ecef(from, hFrom)
        val b = ecef(to, hTo)
        val x = b[0] - a[0]
        val y = b[1] - a[1]
        val z = b[2] - a[2]
        val la = Math.toRadians(from.lat)
        val lo = Math.toRadians(from.lon)
        val e = -sin(lo) * x + cos(lo) * y
        val n = -sin(la) * cos(lo) * x - sin(la) * sin(lo) * y + cos(la) * z
        val u = cos(la) * cos(lo) * x + cos(la) * sin(lo) * y + sin(la) * z
        val flat = hypot(e, n)
        val dist = sqrt(x * x + y * y + z * z)
        val bend = Math.toDegrees(dist / (2 * EARTH_R) * (1 - 1 / K))
        return Look(norm360(Math.toDegrees(atan2(e, n))), Math.toDegrees(atan2(u, flat)) + bend, dist)
    }

    fun distance(a: LatLon, b: LatLon) = look(a, 0.0, b, 0.0).distance

    /** Straight interpolation; well under a metre from the true line at point-to-point distances. */
    fun between(a: LatLon, b: LatLon, t: Double) =
        LatLon(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)

    fun norm360(d: Double) = ((d % 360) + 360) % 360
    fun norm180(d: Double): Double = norm360(d + 180) - 180
}

/**
 * Relates the phone's camera to the world. [r] is the 3x3 row-major device-to-world matrix from Android
 * (x east, y north, z up); [correction] degrees are added to its azimuths to give true ones.
 */
class Pose(private val r: FloatArray, private val correction: Double) {
    /** Where the back camera looks. */
    val azimuth: Double get() = Geo.norm360(rawAzimuth + correction)
    val rawAzimuth: Double get() = Math.toDegrees(atan2(-r[2].toDouble(), -r[5].toDouble()))
    val elevation: Double get() = Math.toDegrees(asin((-r[8].toDouble()).coerceIn(-1.0, 1.0)))

    /** Unit vector to a direction in phone axes: x right, y up, z out of the screen (towards the user). */
    fun toDevice(az: Double, el: Double): DoubleArray {
        val a = Math.toRadians(az - correction)
        val e = Math.toRadians(el)
        val w = doubleArrayOf(cos(e) * sin(a), cos(e) * cos(a), sin(e))
        return DoubleArray(3) { i -> r[i] * w[0] + r[3 + i] * w[1] + r[6 + i] * w[2] }
    }

    /** Angle between the camera axis and a direction. */
    fun offAxis(az: Double, el: Double) = Math.toDegrees(acos((-toDevice(az, el)[2]).coerceIn(-1.0, 1.0)))
}

/** Averages position fixes while the phone stays in one place; better fixes count more. */
class Averager {
    data class Fix(val pos: LatLon, val accuracy: Double, val altitude: Double?, val count: Int)

    private var w = 0.0
    private var lat = 0.0
    private var lon = 0.0
    private var altW = 0.0
    private var alt = 0.0
    private var best = Double.MAX_VALUE
    private var n = 0
    private var strays = 0

    fun reset() {
        w = 0.0; lat = 0.0; lon = 0.0; altW = 0.0; alt = 0.0; best = Double.MAX_VALUE; n = 0; strays = 0
    }

    fun add(p: LatLon, accuracy: Double, altitude: Double?): Fix {
        val acc = accuracy.coerceAtLeast(1.0)
        if (n > 0) {
            val d = Geo.distance(LatLon(lat / w, lon / w), p)
            // One jump is noise; several in a row mean that the person walked on.
            if (d > max(12.0, 2.5 * acc)) {
                if (++strays < 3) return fix()
                reset()
            } else strays = 0
            // The first fixes after switching on are poor: start again once much better ones arrive.
            if (acc < best / 3) reset()
        }
        val k = 1 / (acc * acc)
        w += k; lat += p.lat * k; lon += p.lon * k
        if (altitude != null) { altW += k; alt += altitude * k }
        best = min(best, acc)
        n++
        return fix()
    }

    private fun fix() = Fix(LatLon(lat / w, lon / w), best, if (altW > 0) alt / altW else null, n)
}
