package com.mn.ipcamviewer.net

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import kotlin.random.Random

/** Tiny HTTP client with automatic Basic / Digest authentication (cameras use both). */
object Http {
    class Result(val code: Int, val contentType: String, val body: ByteArray?)

    private const val MAX_BODY = 30 * 1024 * 1024

    fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun parseChallenge(header: String): Map<String, String> =
        Regex("""(\w+)=("([^"]*)"|[^,\s]+)""").findAll(header.substringAfter(' ', ""))
            .associate { it.groupValues[1].lowercase() to (it.groupValues[3].ifEmpty { it.groupValues[2] }) }

    /** Build an Authorization header for a 401 challenge. */
    fun authHeader(challenges: List<String>, method: String, uri: String, user: String, pass: String): String? {
        val digest = challenges.firstOrNull { it.trim().startsWith("Digest", true) }
        if (digest != null) {
            val p = parseChallenge(digest.trim())
            val realm = p["realm"] ?: ""
            val nonce = p["nonce"] ?: ""
            val qop = p["qop"]?.split(',')?.map { it.trim() }?.firstOrNull { it == "auth" }
            val ha1 = md5("$user:$realm:$pass")
            val ha2 = md5("$method:$uri")
            val sb = StringBuilder("Digest username=\"$user\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$uri\"")
            if (qop != null) {
                val cnonce = Random.nextBytes(8).joinToString("") { "%02x".format(it) }
                val nc = "00000001"
                sb.append(", qop=$qop, nc=$nc, cnonce=\"$cnonce\", response=\"${md5("$ha1:$nonce:$nc:$cnonce:$qop:$ha2")}\"")
            } else {
                sb.append(", response=\"${md5("$ha1:$nonce:$ha2")}\"")
            }
            p["opaque"]?.let { sb.append(", opaque=\"$it\"") }
            p["algorithm"]?.let { sb.append(", algorithm=$it") }
            return sb.toString()
        }
        if (challenges.any { it.trim().startsWith("Basic", true) } || challenges.isEmpty()) {
            return "Basic " + Base64.getEncoder().encodeToString("$user:$pass".toByteArray())
        }
        return null
    }

    fun request(
        url: String, user: String = "", pass: String = "", method: String = "GET",
        body: ByteArray? = null, contentType: String? = null, readBody: Boolean = true, timeoutMs: Int = 8000,
    ): Result {
        var auth: String? = null
        for (attempt in 0..1) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = timeoutMs
                c.readTimeout = timeoutMs
                c.requestMethod = method
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "IPCamViewer/1.0")
                auth?.let { c.setRequestProperty("Authorization", it) }
                if (body != null) {
                    c.doOutput = true
                    contentType?.let { c.setRequestProperty("Content-Type", it) }
                    c.outputStream.use { it.write(body) }
                }
                val code = c.responseCode
                if (code == 401 && attempt == 0 && user.isNotEmpty()) {
                    val ch = c.headerFields.entries.filter { it.key.equals("WWW-Authenticate", true) }.flatMap { it.value }
                    val u = URL(url)
                    auth = authHeader(ch, method, u.path.ifEmpty { "/" } + (u.query?.let { "?$it" } ?: ""), user, pass)
                        ?: return Result(code, "", null)
                    continue
                }
                val ct = c.contentType ?: ""
                val data = if (readBody) {
                    val stream = if (code < 400) c.inputStream else c.errorStream
                    stream?.use { s ->
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(16384)
                        while (true) {
                            val n = s.read(buf)
                            if (n < 0 || out.size() > MAX_BODY) break
                            out.write(buf, 0, n)
                        }
                        out.toByteArray()
                    }
                } else null
                return Result(code, ct, data)
            } finally {
                c.disconnect()
            }
        }
        return Result(401, "", null)
    }
}
