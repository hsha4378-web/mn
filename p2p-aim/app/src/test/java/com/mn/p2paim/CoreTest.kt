package com.mn.p2paim

import com.mn.p2paim.core.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class CoreTest {
    private val a = LatLon(35.5613, 45.4304)
    private val b = LatLon(35.6500, 45.3000)

    /** Expected values from PROJ's geodesic. */
    @Test fun azimuthAndDistance() {
        val l = Geo.look(a, 0.0, b, 0.0)
        assertEquals(360 - 50.1706, l.azimuth, 0.005)
        assertEquals(15377.3, l.distance, 1.0)
        val s = Geo.look(LatLon(36.19, 44.01), 0.0, LatLon(36.20, 44.02), 0.0)
        assertEquals(39.0237, s.azimuth, 0.005)
        assertEquals(1428.36, s.distance, 0.5)
    }

    @Test fun elevationIncludesHeightAndCurvature() {
        val d = Geo.distance(a, b)
        assertEquals(Math.toDegrees(100 / d - d / (2 * Geo.K * Geo.EARTH_R)), Geo.look(a, 0.0, b, 100.0).elevation, 0.003)
        assertTrue(Geo.look(a, 100.0, b, 0.0).elevation < 0)
    }

    /** Expected values from the astral library (NOAA formulas). */
    @Test fun sun() {
        val winter = Sun.position(1798268400000, a)
        assertEquals(149.970, winter.azimuth, 0.05)
        assertEquals(24.722, winter.elevation, 0.05)
        val summer = Sun.position(1782046800000, a)
        assertEquals(274.072, summer.azimuth, 0.05)
        assertEquals(37.216, summer.elevation, 0.05)
    }

    /** Camera at azimuth [az], raised by [el], phone upright. */
    private fun pose(az: Double, el: Double, correction: Double = 0.0): Pose {
        val s = sin(Math.toRadians(az)); val c = cos(Math.toRadians(az))
        val se = sin(Math.toRadians(el)); val ce = cos(Math.toRadians(el))
        return Pose(
            floatArrayOf(
                c.toFloat(), (-se * s).toFloat(), (-ce * s).toFloat(),
                (-s).toFloat(), (-se * c).toFloat(), (-ce * c).toFloat(),
                0f, ce.toFloat(), (-se).toFloat(),
            ), correction,
        )
    }

    @Test fun poseReadsBackAndProjects() {
        val p = pose(100.0, 10.0)
        assertEquals(100.0, p.azimuth, 1e-3)
        assertEquals(10.0, p.elevation, 1e-3)
        assertEquals(0.0, p.offAxis(100.0, 10.0), 0.05)
        assertTrue("right of centre", p.toDevice(110.0, 10.0)[0] > 0.1)
        assertTrue("above centre", p.toDevice(100.0, 20.0)[1] > 0.1)
        assertTrue("behind", p.toDevice(280.0, 0.0)[2] > 0)
    }

    @Test fun correctionTurnsTheWorld() {
        val p = pose(100.0, 0.0, correction = 12.0) // the compass reads 12 degrees too low
        assertEquals(112.0, p.azimuth, 1e-3)
        assertEquals(0.0, p.offAxis(112.0, 0.0), 0.05)
    }

    @Test fun coordinates() {
        fun ok(s: String, lat: Double = 35.5613, lon: Double = 45.4304) {
            val p = CoordParser.parse(s)
            assertNotNull(s, p)
            assertEquals(s, lat, p!!.lat, 1e-4)
            assertEquals(s, lon, p.lon, 1e-4)
        }
        ok("35.5613, 45.4304")
        ok("35.5613 45.4304")
        ok("35.56, 45.43", 35.56, 45.43)
        ok("٣٥٫٥٦١٣، ٤٥٫٤٣٠٤")
        ok("https://maps.google.com/?q=35.5613,45.4304")
        ok("https://www.google.com/maps/search/35.5613,+45.4304?entry=tts")
        ok("https://www.google.com/maps/place/X/@35.1,45.1,17z/data=!3m1!4b1!4m4!3m3!8m2!3d35.5613!4d45.4304")
        ok("https://www.google.com/maps/@35.5613,45.4304,17z")
        ok("https://maps.google.com/maps?q=35.5613%2C45.4304&z=17")
        ok("geo:0,0?q=35.5613,45.4304(Tower)")
        ok("geo:35.5613,45.4304")
        ok("""35°33'40.7"N 45°25'49.4"E""")
        assertNull(CoordParser.parse("https://maps.app.goo.gl/AbC123xyz"))
        assertNull(CoordParser.parse("سڵاو، ساعەت 10, 11"))
        assertNull(CoordParser.parse("95.123, 45.123"))
        assertEquals("Tower", CoordParser.nameIn("Tower\nhttps://maps.app.goo.gl/x"))
        assertNull(CoordParser.nameIn("35.5613, 45.4304"))
    }

    @Test fun averageIgnoresOneJumpButFollowsAWalk() {
        val avg = Averager()
        repeat(30) { avg.add(LatLon(35.5613 + (it % 3 - 1) * 2e-5, 45.4304), 4.0, 800.0) }
        var f = avg.add(LatLon(35.5700, 45.4304), 4.0, 800.0)
        assertTrue(Geo.distance(f.pos, a) < 1)
        repeat(3) { f = avg.add(LatLon(35.5700, 45.4304), 4.0, 800.0) }
        assertTrue(Geo.distance(f.pos, LatLon(35.57, 45.4304)) < 1)
    }

    @Test fun profile() {
        val flat = DoubleArray(101) { 500.0 }
        assertEquals(Verdict.CLEAR, Profile(flat, 2000.0, 15.0, 15.0, 5.8).verdict)
        // 20 km: the earth rises 5.9 m in the middle and the zone's radius there is 16 m
        val long = Profile(flat, 20000.0, 10.0, 10.0, 5.8)
        assertEquals(5.89, long.ground[50] - 500, 0.05)
        assertEquals(16.1, long.fresnel(50), 0.1)
        assertEquals(Verdict.FRESNEL, long.verdict)
        val hill = flat.clone().also { it[30] = 540.0 }
        val p = Profile(hill, 2000.0, 15.0, 15.0, 5.8)
        assertEquals(Verdict.BLOCKED, p.verdict)
        assertEquals(600.0, p.worstDistance, 1e-6)
        assertTrue(p.lift > 25)
    }
}
