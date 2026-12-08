package com.mn.ipcamviewer

import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.net.Hikvision
import com.mn.ipcamviewer.net.OnvifClient
import com.mn.ipcamviewer.net.RtspProbe
import com.mn.ipcamviewer.net.StreamFinder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Talks to real test servers (an RTSP camera with Basic auth on 127.0.0.1:8554 serving a
 * 2688×1520 main stream and a 640×360 sub stream, and an ONVIF device on 127.0.0.1:8095).
 * Skipped unless IPCAM_LIVE_TEST=1.
 */
class LiveCameraTest {
    private fun live() = assumeTrue(System.getenv("IPCAM_LIVE_TEST") == "1")

    @Test fun rtspDescribeWithAuth() {
        live()
        val url = "rtsp://127.0.0.1:8554/Streaming/Channels/101"
        assertEquals(401, RtspProbe.describe(url, "", "").status)
        assertEquals(401, RtspProbe.describe(url, "admin", "wrong").status)
        val d = RtspProbe.describe(url, "admin", "12345")
        assertEquals(200, d.status)
        assertEquals(Triple(2688, 1520, "H264"), RtspProbe.parseSdp(d.sdp))
        assertEquals(404, RtspProbe.describe("rtsp://127.0.0.1:8554/nothing", "admin", "12345").status)
    }

    @Test fun probePicksMainStream() = runBlocking {
        live()
        val cam = Camera(brand = "hikvision", host = "127.0.0.1", port = 8554, username = "admin", password = "12345", onvifPort = 1)
        val r = StreamFinder.find(cam)
        assertEquals("rtsp://127.0.0.1:8554/Streaming/Channels/101", r.streams.first().url)
        assertEquals(2688, r.streams.first().width)
        // grid tiles get the 640×360 sub stream
        assertEquals("rtsp://127.0.0.1:8554/Streaming/Channels/102", r.subUrl)
    }

    @Test fun wrongPasswordReported() = runBlocking {
        live()
        val r = StreamFinder.find(Camera(brand = "hikvision", host = "127.0.0.1", port = 8554, username = "admin", password = "x", onvifPort = 1))
        assertEquals(true, r.authFailed)
        assertEquals(0, r.streams.size)
    }

    @Test fun onvifBestProfileAndPtz() = runBlocking {
        live()
        val r = StreamFinder.find(Camera(brand = "onvif", host = "127.0.0.1", onvifPort = 8095, username = "admin", password = "12345"))
        assertEquals("FakeCam", r.device?.get("Manufacturer"))
        assertEquals("rtsp://127.0.0.1:8554/Streaming/Channels/101", r.streams.first().url) // NAT address fixed
        assertEquals(2688, r.streams.first().width)
        assertEquals("H265", r.streams.first().codec)
        assertEquals("main", r.ptzProfile)
        assertEquals("rtsp://127.0.0.1:8554/Streaming/Channels/102", r.subUrl)
        val c = OnvifClient("127.0.0.1", 8095, "admin", "12345")
        c.connect()
        c.continuousMove("main", 0.5f, 0f, 0f)
        c.stop("main")
    }

    /** "Set camera to maximum quality": main profile 2688x1520 (4 MP) -> 2592x1944 (5 MP) from the H265 options. */
    @Test fun raiseToMaxQuality() {
        live()
        resetFake()
        try {
            val c = OnvifClient("127.0.0.1", 8095, "admin", "12345")
            c.connect()
            val main = c.sortedProfiles().first()
            assertEquals("vec_main", main.encoderToken)
            val opts = c.encoderOptions(main.encoderToken, main.token, main.encoding)
            assertEquals(2592 to 1944, opts.best)
            assertEquals(8192, opts.maxBitrate)
            val ch = c.raiseToMaxQuality(main)
            assertEquals(2592, ch.newW); assertEquals(1944, ch.newH)
            assertEquals(6144, ch.oldBitrate)
            assertTrue(ch.newBitrate in 6144..8192)
            val after = c.sortedProfiles().first()
            assertEquals(2592, after.width); assertEquals(1944, after.height)
            assertEquals(ch.newBitrate, after.bitrate)
            // already at the maximum: nothing is sent again
            assertFalse(c.raiseToMaxQuality(after).changed)
        } finally { resetFake() }
    }

    private fun hikCount(path: String) = RtspProbe.describe("rtsp://127.0.0.1:8556/$path", "", "").sdp.trim()

    /** Wrong password on a Hikvision-like camera: only 2 refused logins (it locks after ~5), reported as wrong password. */
    @Test fun wrongPasswordFewAttempts() = runBlocking {
        live()
        hikCount("reset")
        val r = StreamFinder.find(Camera(brand = "generic", host = "127.0.0.1", port = 8556, onvifPort = 0, username = "admin", password = "bad"))
        assertTrue(r.streams.isEmpty())
        assertTrue(r.authFailed)
        assertEquals("2", hikCount("count"))
    }

    /** Right password: generic paths find /Streaming/Channels/101 without any refused login; channel 2 = 201. */
    @Test fun hikvisionChannels() = runBlocking {
        live()
        hikCount("reset")
        val cam = Camera(brand = "generic", host = "127.0.0.1", port = 8556, onvifPort = 0, username = "admin", password = "12345")
        val r = StreamFinder.find(cam)
        assertEquals("rtsp://127.0.0.1:8556/Streaming/Channels/101", r.streams.first().url)
        assertEquals(2560, r.streams.first().width)
        assertEquals("rtsp://127.0.0.1:8556/Streaming/Channels/102", r.subUrl)
        assertFalse(r.authFailed)
        val r2 = StreamFinder.find(cam.copy(channel = 2))
        assertEquals("rtsp://127.0.0.1:8556/Streaming/Channels/201", r2.streams.first().url)
        // NVR without ONVIF: channels 2 and 4 answer, 3 is empty
        val chans = StreamFinder.findChannels(cam, r.streams.first().url)
        assertEquals(listOf(2, 4), chans.map { it.first })
        assertEquals("0", hikCount("count"))
    }

    /** NVR over ONVIF: 3 video sources = 3 channels, each channel gets its own best profile. */
    @Test fun onvifNvrChannels() = runBlocking {
        live()
        val cam = Camera(brand = "onvif", host = "127.0.0.1", onvifPort = 8096, username = "admin", password = "12345")
        val r1 = StreamFinder.find(cam)
        assertEquals(3, r1.channels)
        assertEquals("rtsp://127.0.0.1:554/c1main", r1.streams.first().url)
        assertEquals("rtsp://127.0.0.1:554/c1sub", r1.subUrl)
        val r2 = StreamFinder.find(cam.copy(channel = 2))
        assertEquals("rtsp://127.0.0.1:554/c2main", r2.streams.first().url)
        assertEquals(2560, r2.streams.first().width)
        assertEquals("rtsp://127.0.0.1:554/c3main", StreamFinder.find(cam.copy(channel = 3)).streams.first().url)
    }

    private fun isapi(path: String, post: Boolean = false): String {
        val con = java.net.URL("http://127.0.0.1:8097/$path").openConnection() as java.net.HttpURLConnection
        if (post) { con.requestMethod = "POST"; con.doOutput = true; con.outputStream.use { it.write(byteArrayOf()) } }
        return con.inputStream.bufferedReader().readText().also { con.disconnect() }
    }

    /** Hikvision over ISAPI: right password -> channels, real resolutions, RTSP port from the camera, 0 refused logins. */
    @Test fun hikvisionIsapi() = runBlocking {
        live()
        isapi("reset", post = true)
        // typed on a Kurdish keyboard: Arabic-Indic digits and an invisible direction mark
        val cam = Camera(brand = "hikvision", host = "127.0.0.1", onvifPort = 8097, username = "admin", password = "\u200F١٢٣٤٥ ")
        val r = StreamFinder.find(cam)
        assertEquals(Hikvision.Login.OK, r.hik?.login)
        assertEquals("DS-7608NI-K2", r.device?.get("Model"))
        assertEquals(2, r.channels)
        assertEquals("rtsp://127.0.0.1:8556/Streaming/Channels/101", r.streams.first().url)
        assertEquals(2592, r.streams.first().width)
        assertEquals("H265", r.streams.first().codec)
        assertEquals("rtsp://127.0.0.1:8556/Streaming/Channels/102", r.subUrl)
        val r2 = StreamFinder.find(cam.copy(channel = 2))
        assertEquals("rtsp://127.0.0.1:8556/Streaming/Channels/201", r2.streams.first().url)
        assertEquals("0", isapi("count"))
    }

    /** Wrong password: one refused login, the camera's own answer (tries left), then the lock with its time. */
    @Test fun hikvisionWrongThenLocked() = runBlocking {
        live()
        isapi("reset", post = true)
        val cam = Camera(brand = "hikvision", host = "127.0.0.1", onvifPort = 8097, port = 8556, username = "admin", password = "wrong")
        val r = StreamFinder.find(cam)
        assertTrue(r.authFailed)
        assertEquals(Hikvision.Login.WRONG, r.hik?.login)
        assertEquals(2, r.hik?.triesLeft)
        assertEquals("1", isapi("count")) // no RTSP probing after the camera said "wrong"
        StreamFinder.find(cam); StreamFinder.find(cam)
        val locked = StreamFinder.find(cam.copy(password = "12345")) // even the right one is refused while locked
        assertEquals(Hikvision.Login.LOCKED, locked.hik?.login)
        assertEquals(25, locked.hik?.unlockMinutes)
        isapi("reset", post = true)
        Unit
    }

    private fun resetFake() {
        val con = java.net.URL("http://127.0.0.1:8095/").openConnection() as java.net.HttpURLConnection
        con.requestMethod = "POST"; con.doOutput = true
        con.outputStream.use { it.write("ResetFake".toByteArray()) }
        con.responseCode
        con.disconnect()
    }

    /** What auto-setup does: only IP + username/password known, ONVIF on a port found by the scan. */
    @Test fun autoSetupOnvifOnScannedPort() = runBlocking {
        live()
        val cam = Camera(brand = "generic", host = "127.0.0.1", onvifPort = 1, username = "admin", password = "12345")
        val r = StreamFinder.find(cam, onvifPorts = listOf(8095))
        assertEquals("FakeCam", r.device?.get("Manufacturer"))
        assertEquals(2688, r.streams.first().width)
    }

    /** Auto-setup for a camera without ONVIF: brand unknown, RTSP on 8554. */
    @Test fun autoSetupGenericRtsp() = runBlocking {
        live()
        val cam = Camera(brand = "generic", host = "127.0.0.1", port = 8554, onvifPort = 1, username = "admin", password = "12345")
        val r = StreamFinder.find(cam)
        assertEquals("rtsp://127.0.0.1:8554/Streaming/Channels/101", r.streams.first().url)
        assertEquals(2688, r.streams.first().width)
    }

    @Test fun scanDetectsCameraHost() = runBlocking {
        live()
        val d = com.mn.ipcamviewer.net.NetScan.probeHost("127.0.0.1")!!
        assertEquals(8554, d.port)
        assertEquals(true, 8554 in d.ports)
    }
}
