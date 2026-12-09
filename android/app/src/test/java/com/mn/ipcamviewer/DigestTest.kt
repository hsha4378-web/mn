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
}
