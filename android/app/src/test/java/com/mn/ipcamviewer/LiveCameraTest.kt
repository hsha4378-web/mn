package com.mn.ipcamviewer

import com.mn.ipcamviewer.data.Camera
import com.mn.ipcamviewer.net.OnvifClient
import com.mn.ipcamviewer.net.RtspProbe
import com.mn.ipcamviewer.net.StreamFinder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
