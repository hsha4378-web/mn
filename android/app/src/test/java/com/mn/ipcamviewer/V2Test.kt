package com.mn.ipcamviewer

import com.mn.ipcamviewer.ai.PlateList
import com.mn.ipcamviewer.ai.PlateMatch
import com.mn.ipcamviewer.alert.AlertHours
import com.mn.ipcamviewer.data.Backup
import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.player.FrameMath
import com.mn.ipcamviewer.security.PinRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Version 2: plate lists, notification hours, PIN rules, backup file. */
class V2Test {
    @Test fun plateLists() {
        val black = listOf("21 B 34567")
        val white = listOf("12345 A", "21B34567")
        // spaces, small letters and Arabic digits don't matter
        assertEquals(PlateList.BLACK, PlateMatch.find("21b 34567", black, white)) // black wins over white
        assertEquals(PlateList.WHITE, PlateMatch.find("12345a", black, white))
        assertEquals(PlateList.WHITE, PlateMatch.find("١٢٣٤٥ A", black, white))
        assertNull(PlateMatch.find("99999", black, white))
        assertNull(PlateMatch.find("", black, white))
    }

    @Test fun alertHours() {
        assertTrue(AlertHours.inside(13, -1, -1)) // all day
        assertTrue(AlertHours.inside(13, 8, 8))
        assertTrue(AlertHours.inside(22, 20, 6)) // night, past midnight
        assertTrue(AlertHours.inside(3, 20, 6))
        assertFalse(AlertHours.inside(6, 20, 6))
        assertFalse(AlertHours.inside(12, 20, 6))
        assertTrue(AlertHours.inside(9, 8, 17)) // working hours
        assertFalse(AlertHours.inside(17, 8, 17))
    }

    @Test fun pinRules() {
        assertTrue(PinRules.valid("1234"))
        assertTrue(PinRules.valid("12345678"))
        assertFalse(PinRules.valid("123"))
        assertFalse(PinRules.valid("123456789"))
        assertFalse(PinRules.valid("12a4"))
        assertFalse(PinRules.valid("١٢٣٤")) // Arabic digits: the phone's number pad never types them
        val h = PinRules.hash("salt", "1234")
        assertEquals(64, h.length)
        assertEquals(h, PinRules.hash("salt", "1234"))
        assertNotEquals(h, PinRules.hash("salt", "1235"))
        assertNotEquals(h, PinRules.hash("other", "1234"))
        assertEquals(0, PinRules.waitSeconds(4))
        assertEquals(30, PinRules.waitSeconds(5))
        assertEquals(60, PinRules.waitSeconds(6))
        assertEquals(600, PinRules.waitSeconds(50))
    }

    @Test fun backupRoundTrip() {
        val cams = listOf(
            Camera(id = "a1", name = "Gate", url = "rtsp://192.168.1.10/ch1", username = "admin", password = "p@ss", aiEnabled = true),
            Camera(id = "b2", name = "Yard", url = "http://192.168.1.11/video.mjpg", group = "Home"),
        )
        val text = Backup.build(cams, listOf("21 B 34567"), listOf("12345 A"),
            mapOf("grid" to 2, "overlay" to false, "pin_hash" to "secret", "alert_from" to 20), now = 0L)
        assertFalse("the PIN is never in the backup", text.contains("secret"))
        val p = Backup.parse(text)
        assertEquals(cams, p.cameras)
        assertEquals(listOf("21 B 34567"), p.black)
        assertEquals(listOf("12345 A"), p.white)
        assertEquals(2, p.settings["grid"])
        assertEquals(false, p.settings["overlay"])
        assertEquals(20, p.settings["alert_from"])
        assertFalse(p.settings.containsKey("pin_hash"))
    }

    @Test fun backupMergeAndBadFiles() {
        val a = Camera(id = "a1", name = "Old", url = "rtsp://1")
        val c = Camera(id = "c3", name = "Shop", url = "rtsp://3")
        val merged = Backup.merge(listOf(a, c), listOf(a.copy(name = "New"), Camera(id = "d4", url = "rtsp://4")))
        assertEquals(listOf("New", "Shop", "Camera"), merged.map { it.name })
        // a plain list of cameras is accepted too
        assertEquals(1, Backup.parse("[" + c.toJson() + "]").cameras.size)
        for (bad in listOf("", "hello", "{}", "{\"format\":\"other\"}")) {
            try { Backup.parse(bad); throw AssertionError("accepted: $bad") } catch (_: IllegalArgumentException) {}
        }
    }

    @Test fun videoInsidePicture() {
        // a 5 MP 4:3 camera on a phone held upright (1080×2340): bars above and below
        assertEquals(listOf(0, 765, 1080, 810), FrameMath.fitRect(1080, 2340, 2560, 1920).toList())
        // the same camera full screen on a wide phone: bars left and right
        assertEquals(listOf(480, 0, 1440, 1080), FrameMath.fitRect(2400, 1080, 2560, 1920).toList())
        // same shape: nothing to cut
        assertEquals(listOf(0, 0, 1280, 960), FrameMath.fitRect(1280, 960, 2560, 1920).toList())
        val black = FrameMath.barsAreBlack(100, 200, 0, 50, 100, 100) { _, y -> if (y in 50 until 150) 0xFFFFFF else 0x000000 }
        assertTrue(black)
        // a dark picture with no bars is not cut
        assertFalse(FrameMath.barsAreBlack(100, 200, 0, 50, 100, 100) { _, _ -> 0x808080 })
    }
}
