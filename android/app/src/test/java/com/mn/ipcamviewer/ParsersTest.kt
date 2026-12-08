package com.mn.ipcamviewer

import com.mn.ipcamviewer.data.Brands
import com.mn.ipcamviewer.net.Http
import com.mn.ipcamviewer.net.RtspProbe
import com.mn.ipcamviewer.net.SpsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class ParsersTest {
    private fun b64(s: String) = Base64.getDecoder().decode(s)

    @Test fun h264HighProfile2688x1520() =
        assertEquals(2688 to 1520, SpsParser.h264(b64("Z2QAMqzZQCoAv7ARAAADAAEAAAMAMg8YMZY=")))

    @Test fun h264BaselineWithCropping1080p() =
        assertEquals(1920 to 1080, SpsParser.h264(b64("Z0LAKNkAeAIn5cBEAAADAAQAAAMAyDxgySA=")))

    @Test fun h265_4k() =
        assertEquals(3840 to 2160, SpsParser.h265(b64("QgEBAWAAAAMAkAAAAwAAAwCWoAHgIAIcWWVmkkyvAWgIAAADAAgAAAMAyEA=")))

    @Test fun sdpH264() {
        val sdp = """
            v=0
            o=- 1 1 IN IP4 127.0.0.1
            s=Session
            m=video 0 RTP/AVP 96
            a=rtpmap:96 H264/90000
            a=fmtp:96 packetization-mode=1;profile-level-id=640032;sprop-parameter-sets=Z2QAMqzZQCoAv7ARAAADAAEAAAMAMg8YMZY=,aOvjyyLA
            a=control:stream=0
        """.trimIndent()
        assertEquals(Triple(2688, 1520, "H264"), RtspProbe.parseSdp(sdp))
    }

    @Test fun sdpH265() {
        val sdp = "m=video 0 RTP/AVP 96\r\na=rtpmap:96 H265/90000\r\n" +
            "a=fmtp:96 sprop-vps=QAEMAf//AWAAAAMAkAAAAwAAAwCWlZgJ; sprop-sps=QgEBAWAAAAMAkAAAAwAAAwCWoAHgIAIcWWVmkkyvAWgIAAADAAgAAAMAyEA=; sprop-pps=RAHBcrRiQA==\r\n"
        assertEquals(Triple(3840, 2160, "H265"), RtspProbe.parseSdp(sdp))
    }

    @Test fun sdpAudioIgnored() {
        val sdp = "m=audio 0 RTP/AVP 0\r\na=rtpmap:0 PCMU/8000\r\nm=video 0 RTP/AVP 96\r\na=rtpmap:96 H264/90000\r\na=x-dimensions:1280,720\r\n"
        assertEquals(Triple(1280, 720, "H264"), RtspProbe.parseSdp(sdp))
    }

    @Test fun digestWithoutQop() {
        val h = Http.authHeader(listOf("Digest realm=\"cam\", nonce=\"abc123\""), "DESCRIBE", "rtsp://1.2.3.4/live", "admin", "12 34")!!
        assertTrue(h, h.contains("response=\"e8d42fd291da9f3af1be23a3ec3d5c12\""))
    }

    @Test fun basicAuth() =
        assertEquals("Basic YWRtaW46MTIzNDU=", Http.authHeader(listOf("Basic realm=\"x\""), "GET", "/", "admin", "12345"))

    @Test fun brandMainStreamFirst() {
        assertEquals("rtsp://10.0.0.5:554/Streaming/Channels/201", Brands.defaultUrl("hikvision", "10.0.0.5", 0, 2))
        assertEquals("rtsp://10.0.0.5:554/cam/realmonitor?channel=1&subtype=0", Brands.defaultUrl("dahua", "10.0.0.5", 0, 1))
        assertEquals("rtsp://h:88/videoMain", Brands.defaultUrl("foscam", "h", 0, 1))
        assertEquals("rtsp://h:554/Preview_03_main", Brands.defaultUrl("reolink", "h", 0, 3))
    }

    @Test fun subStreamGuess() {
        assertEquals("rtsp://h:554/Streaming/Channels/102", Brands.guessSubUrl("rtsp://h:554/Streaming/Channels/101"))
        assertEquals("rtsp://h:554/Streaming/Channels/202?transportmode=unicast", Brands.guessSubUrl("rtsp://h:554/Streaming/Channels/201?transportmode=unicast"))
        assertEquals("rtsp://h:554/cam/realmonitor?channel=1&subtype=1", Brands.guessSubUrl("rtsp://h:554/cam/realmonitor?channel=1&subtype=0"))
        assertEquals("rtsp://h:554/Preview_01_sub", Brands.guessSubUrl("rtsp://h:554/Preview_01_main"))
        assertEquals("rtsp://h:554/stream2", Brands.guessSubUrl("rtsp://h:554/stream1"))
        assertEquals(null, Brands.guessSubUrl("rtsp://h:554/live"))
    }

    @Test fun channelUrls() {
        assertEquals("rtsp://h:554/Streaming/Channels/301", Brands.channelUrl("rtsp://h:554/Streaming/Channels/101", 3))
        assertEquals("rtsp://h:554/Streaming/Channels/1201", Brands.channelUrl("rtsp://h:554/Streaming/Channels/101", 12))
        assertEquals("rtsp://h:554/Streaming/Channels/202", Brands.channelUrl("rtsp://h:554/Streaming/Channels/102", 2))
        assertEquals("rtsp://h/cam/realmonitor?channel=5&subtype=0", Brands.channelUrl("rtsp://h/cam/realmonitor?channel=1&subtype=0", 5))
        assertEquals("rtsp://h/h264/ch4/main/av_stream", Brands.channelUrl("rtsp://h/h264/ch1/main/av_stream", 4))
        assertEquals("rtsp://h/h264Preview_07_main", Brands.channelUrl("rtsp://h/h264Preview_01_main", 7))
        assertEquals(null, Brands.channelUrl("rtsp://h/stream1", 2))
        // generic paths follow the channel too
        assertTrue("rtsp://h:554/Streaming/Channels/301" in Brands.candidateUrls("generic", "h", 554, 3))
    }

    @Test fun credentialsFromKurdishKeyboard() {
        assertEquals("12345", com.mn.ipcamviewer.net.Creds.clean("١٢٣٤٥"))
        assertEquals("Abc123", com.mn.ipcamviewer.net.Creds.clean("\u200FAbc۱۲۳ "))
        assertEquals("pa ss@1", com.mn.ipcamviewer.net.Creds.clean(" pa ss@1\u200E"))
    }
}
