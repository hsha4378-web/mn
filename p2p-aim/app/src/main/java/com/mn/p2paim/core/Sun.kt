package com.mn.p2paim.core

import kotlin.math.*

/** Position of the sun (low-precision almanac formula, about 0.01 degree). */
object Sun {
    fun position(millis: Long, at: LatLon): Look {
        val d = millis / 86_400_000.0 + 2440587.5 - 2451545.0
        val g = Math.toRadians(357.529 + 0.98560028 * d)
        val q = 280.459 + 0.98564736 * d
        val l = Math.toRadians(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        val ra = atan2(cos(e) * sin(l), cos(l))
        val dec = asin(sin(e) * sin(l))
        val gmst = 280.46061837 + 360.98564736629 * d
        val ha = Math.toRadians(gmst + at.lon) - ra
        val la = Math.toRadians(at.lat)
        val el = asin(sin(la) * sin(dec) + cos(la) * cos(dec) * cos(ha))
        val az = atan2(-sin(ha) * cos(dec), cos(la) * sin(dec) - sin(la) * cos(dec) * cos(ha))
        return Look(Geo.norm360(Math.toDegrees(az)), Math.toDegrees(el), 1.496e11)
    }
}
