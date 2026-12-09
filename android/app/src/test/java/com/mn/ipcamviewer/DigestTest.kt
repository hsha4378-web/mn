package com.mn.ipcamviewer

import com.mn.ipcamviewer.net.Http
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class DigestTest {
    private fun h(alg: String, s: String) = MessageDigest.getInstance(alg).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** a device that offers SHA-256 first and MD5 second: MD5 is answered, with the MD5 challenge's realm */
    @Test fun picksMd5AmongSeveral() {
        val a = Http.authHeader(listOf(
            "Digest realm=\"r256\", nonce=\"n1\", qop=\"auth\", algorithm=SHA-256",
            "Digest realm=\"rmd5\", nonce=\"n2\", qop=\"auth\", algorithm=MD5",
        ), "GET", "/x", "admin", "pw")!!
        assertTrue(a, a.contains("realm=\"rmd5\"") && a.contains("algorithm=MD5"))
    }

    /** "Digest ..., Basic realm=..." in one header: the realm must come from the Digest part */
    @Test fun combinedHeader() {
        val a = Http.authHeader(listOf("Digest realm=\"cam\", nonce=\"abc\", qop=\"auth\", Basic realm=\"other\""), "GET", "/", "u", "p")!!
        assertTrue(a, a.contains("realm=\"cam\""))
    }

    /** real round trip against a server that only accepts SHA-256 Digest */
    @Test fun sha256OnlyServer() {
        val realm = "IP Camera"; val nonce = "xyz123"
        val server = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            while (!server.isClosed) {
                val sock = runCatching { server.accept() }.getOrNull() ?: break
                sock.use { so ->
                    val rd = so.getInputStream().bufferedReader()
                    val head = generateSequence { rd.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                    val auth = head.firstOrNull { it.startsWith("Authorization:", true) }?.substringAfter(':')?.trim() ?: ""
                    val p = Regex("""(\w+)=("([^"]*)"|[^,\s]+)""").findAll(auth.removePrefix("Digest ")).associate { it.groupValues[1] to it.groupValues[3].ifEmpty { it.groupValues[2] } }
                    val ha1 = h("SHA-256", "admin:$realm:secret")
                    val ha2 = h("SHA-256", "GET:${p["uri"]}")
                    val ok = p["response"] == h("SHA-256", "$ha1:$nonce:${p["nc"]}:${p["cnonce"]}:${p["qop"]}:$ha2")
                    val resp = if (ok) "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
                    else "HTTP/1.1 401 Unauthorized\r\nWWW-Authenticate: Digest realm=\"$realm\", nonce=\"$nonce\", qop=\"auth\", algorithm=SHA-256\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    so.getOutputStream().write(resp.toByteArray()); so.getOutputStream().flush()
                }
            }
        }
        t.isDaemon = true; t.start()
        try {
            assertEquals(200, Http.request("http://127.0.0.1:${server.localPort}/ISAPI/x", "admin", "secret").code)
            assertEquals(401, Http.request("http://127.0.0.1:${server.localPort}/ISAPI/x", "admin", "wrong").code)
        } finally { server.close() }
    }

    /** RTSP camera that ties the Digest nonce to the TCP connection (no qop), like many cheap cameras */
    @Test fun rtspNoncePerConnection() {
        val realm = "67aa8fde11f7b61b"
        val server = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            while (!server.isClosed) {
                val so = runCatching { server.accept() }.getOrNull() ?: break
                Thread {
                    so.use {
                        val nonce = java.util.UUID.randomUUID().toString().replace("-", "")
                        val rd = so.getInputStream().bufferedReader()
                        while (true) {
                            val head = generateSequence { rd.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                            if (head.isEmpty()) break
                            val uri = head[0].split(" ")[1]
                            val cseq = head.first { it.startsWith("CSeq") }.substringAfter(':').trim()
                            val auth = head.firstOrNull { it.startsWith("Authorization:", true) }?.substringAfter(':')?.trim() ?: ""
                            val p = Regex("""(\w+)=("([^"]*)"|[^,\s]+)""").findAll(auth.removePrefix("Digest ")).associate { it.groupValues[1] to it.groupValues[3].ifEmpty { it.groupValues[2] } }
                            val ok = p["response"] == h("MD5", "${h("MD5", "admin:$realm:pass1234")}:$nonce:${h("MD5", "DESCRIBE:$uri")}")
                            val sdp = "v=0\r\nm=video 0 RTP/AVP 96\r\na=rtpmap:96 H264/90000\r\n"
                            val resp = if (ok) "RTSP/1.0 200 OK\r\nCSeq: $cseq\r\nContent-Type: application/sdp\r\nContent-Length: ${sdp.length}\r\n\r\n$sdp"
                            else "RTSP/1.0 401 Unauthorized\r\nCSeq: $cseq\r\nWWW-Authenticate: Digest realm=\"$realm\", nonce=\"$nonce\"\r\n\r\n"
                            so.getOutputStream().write(resp.toByteArray()); so.getOutputStream().flush()
                        }
                    }
                }.start()
            }
        }
        t.isDaemon = true; t.start()
        try {
            val url = "rtsp://127.0.0.1:${server.localPort}/Streaming/Channels/101"
            assertEquals(200, com.mn.ipcamviewer.net.RtspProbe.describe(url, "admin", "pass1234").status)
            assertEquals(401, com.mn.ipcamviewer.net.RtspProbe.describe(url, "admin", "nope").status)
        } finally { server.close() }
    }

    /** iCSee / XMEye camera: Digest always refused; the address with user/password inside works */
    @Test fun xiongmaiAddress() {
        val server = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val seen = java.util.Collections.synchronizedList(mutableListOf<String>())
        val t = Thread {
            while (!server.isClosed) {
                val so = runCatching { server.accept() }.getOrNull() ?: break
                Thread {
                    so.use {
                        val rd = so.getInputStream().bufferedReader()
                        while (true) {
                            val head = generateSequence { rd.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                            if (head.isEmpty()) break
                            val uri = head[0].split(" ")[1]
                            seen += head[0]
                            val cseq = head.first { it.startsWith("CSeq") }.substringAfter(':').trim()
                            val ok = uri.contains("user=admin&password=pw12345678&channel=1&stream=0.sdp")
                            val sdp = "v=0\r\nm=video 0 RTP/AVP 96\r\na=rtpmap:96 H265/90000\r\n"
                            val resp = if (ok) "RTSP/1.0 200 OK\r\nCSeq: $cseq\r\nContent-Type: application/sdp\r\nContent-Length: ${sdp.length}\r\n\r\n$sdp"
                            else "RTSP/1.0 401 Unauthorized\r\nCSeq: $cseq\r\nWWW-Authenticate: Digest realm=\"67aa8fde11f7b61b\", nonce=\"n\"\r\n\r\n"
                            so.getOutputStream().write(resp.toByteArray()); so.getOutputStream().flush()
                        }
                    }
                }.start()
            }
        }
        t.isDaemon = true; t.start()
        try {
            val cam = com.mn.ipcamviewer.data.Camera(host = "127.0.0.1", port = server.localPort, brand = "onvif", username = "admin", password = "pw12345678", onvifPort = 1)
            val r = kotlinx.coroutines.runBlocking { com.mn.ipcamviewer.net.StreamFinder.find(cam) }
            assertTrue(r.trace.joinToString("\n"), r.streams.firstOrNull()?.url?.contains("user=admin&password=pw12345678") == true)
            assertEquals("H265", r.streams.first().codec)
            // the password never appears in the technical log
            assertTrue(r.trace.none { it.contains("pw12345678") && !it.startsWith("host=") })
        } finally { server.close() }
    }

    /** camera that answers 401 for every wrong path, even with the right password; only /onvif1 exists */
    @Test fun wrongPathsAnswer401() {
        val realm = "67aa8fde11f7b61b"
        val server = java.net.ServerSocket(0, 50, java.net.InetAddress.getByName("127.0.0.1"))
        val t = Thread {
            while (!server.isClosed) {
                val so = runCatching { server.accept() }.getOrNull() ?: break
                Thread {
                    so.use {
                        val nonce = java.util.UUID.randomUUID().toString().replace("-", "")
                        val rd = so.getInputStream().bufferedReader()
                        while (true) {
                            val head = generateSequence { rd.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                            if (head.isEmpty()) break
                            val uri = head[0].split(" ")[1]
                            val cseq = head.first { it.startsWith("CSeq") }.substringAfter(':').trim()
                            val auth = head.firstOrNull { it.startsWith("Authorization:", true) }?.substringAfter(':')?.trim() ?: ""
                            val p = Regex("""(\w+)=("([^"]*)"|[^,\s]+)""").findAll(auth.removePrefix("Digest ")).associate { it.groupValues[1] to it.groupValues[3].ifEmpty { it.groupValues[2] } }
                            val ok = uri.endsWith("/onvif1") && p["response"] == h("MD5", "${h("MD5", "admin:$realm:secret88")}:$nonce:${h("MD5", "DESCRIBE:$uri")}")
                            val sdp = "v=0\r\nm=video 0 RTP/AVP 96\r\na=rtpmap:96 H264/90000\r\n"
                            val resp = if (ok) "RTSP/1.0 200 OK\r\nCSeq: $cseq\r\nContent-Type: application/sdp\r\nContent-Length: ${sdp.length}\r\n\r\n$sdp"
                            else "RTSP/1.0 401 Unauthorized\r\nCSeq: $cseq\r\nWWW-Authenticate: Digest realm=\"$realm\", nonce=\"$nonce\"\r\n\r\n"
                            so.getOutputStream().write(resp.toByteArray()); so.getOutputStream().flush()
                        }
                    }
                }.start()
            }
        }
        t.isDaemon = true; t.start()
        try {
            val cam = com.mn.ipcamviewer.data.Camera(host = "127.0.0.1", port = server.localPort, brand = "onvif", username = "admin", password = "secret88", onvifPort = 1)
            val r = kotlinx.coroutines.runBlocking { com.mn.ipcamviewer.net.StreamFinder.find(cam) }
            assertTrue(r.trace.joinToString("\n"), r.streams.firstOrNull()?.url?.endsWith("/onvif1") == true)
        } finally { server.close() }
    }
}
