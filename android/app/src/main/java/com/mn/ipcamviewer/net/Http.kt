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

    fun md5(s: String): String = hash("MD5", s)

    private fun hash(alg: String, s: String): String =
        MessageDigest.getInstance(alg).digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun parseChallenge(header: String): Map<String, String> =
        Regex("""(\w+)=("([^"]*)"|[^,\s]+)""").findAll(header.substringAfter(' ', ""))
            .associate { it.groupValues[1].lowercase() to (it.groupValues[3].ifEmpty { it.groupValues[2] }) }

    /** one WWW-Authenticate header may hold several challenges ("Digest ..., Basic realm=...") */
    fun splitChallenges(headers: List<String>): List<String> = headers.flatMap { h ->
        h.split(Regex("""(?i),\s*(?=(Digest|Basic|Bearer|Negotiate|NTLM)\s)""")).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /** what [authHeader] sent last (for the technical log) */
    @Volatile var lastAuthUsed = ""

    /**
     * Build an Authorization header for a 401 challenge. Digest with MD5, MD5-sess or SHA-256 (newer
     * Hikvision / Dahua firmware offers SHA-256 first: answering it with an MD5 hash looks like a wrong password).
     */
    fun authHeader(challenges: List<String>, method: String, uri: String, user: String, pass: String): String? {
        val all = splitChallenges(challenges)
        val digests = all.filter { it.startsWith("Digest", true) }.map { it to parseChallenge(it) }
        fun alg(p: Map<String, String>) = (p["algorithm"] ?: "MD5").uppercase()
        val supported = setOf("MD5", "MD5-SESS", "SHA-256", "SHA-256-SESS")
        // MD5 is understood by every device; SHA-256 when it is the only one offered
        val pick = digests.firstOrNull { alg(it.second) == "MD5" }
            ?: digests.firstOrNull { alg(it.second) in supported }
        if (pick != null) {
            val p = pick.second
            val algorithm = alg(p)
            val h: (String) -> String = { s -> hash(if (algorithm.startsWith("SHA-256")) "SHA-256" else "MD5", s) }
            val realm = p["realm"] ?: ""
            val nonce = p["nonce"] ?: ""
            val qops = p["qop"]?.split(',')?.map { it.trim().lowercase() } ?: emptyList()
            val qop = when { "auth" in qops -> "auth"; "auth-int" in qops -> "auth-int"; else -> null }
            val cnonce = Random.nextBytes(8).joinToString("") { "%02x".format(it) }
            val nc = "00000001"
            var ha1 = h("$user:$realm:$pass")
            if (algorithm.endsWith("-SESS")) ha1 = h("$ha1:$nonce:$cnonce")
            val ha2 = if (qop == "auth-int") h("$method:$uri:${h("")}") else h("$method:$uri")
            val sb = StringBuilder("Digest username=\"$user\", realm=\"$realm\", nonce=\"$nonce\", uri=\"$uri\"")
            if (qop != null) {
                sb.append(", qop=$qop, nc=$nc, cnonce=\"$cnonce\", response=\"${h("$ha1:$nonce:$nc:$cnonce:$qop:$ha2")}\"")
            } else {
                sb.append(", response=\"${h("$ha1:$nonce:$ha2")}\"")
            }
            p["opaque"]?.let { sb.append(", opaque=\"$it\"") }
            if (p.containsKey("algorithm")) sb.append(", algorithm=${p["algorithm"]}")
            lastAuthUsed = "Digest $algorithm" + (qop?.let { " qop=$it" } ?: "")
            return sb.toString()
        }
        if (all.any { it.startsWith("Basic", true) } || all.isEmpty()) {
            lastAuthUsed = "Basic"
            return "Basic " + Base64.getEncoder().encodeToString("$user:$pass".toByteArray())
        }
        lastAuthUsed = "none (unsupported: ${all.joinToString { it.substringBefore(' ') }})"
        return null
    }

    fun request(
        url: String, user: String = "", pass: String = "", method: String = "GET",
        body: ByteArray? = null, contentType: String? = null, readBody: Boolean = true, timeoutMs: Int = 8000,
    ): Result {
        var auth: String? = null
        val host = runCatching { URL(url).host }.getOrNull()
        val log = NetLog.active(host)
        var sent = ""
        for (attempt in 0..1) {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = timeoutMs
                c.readTimeout = timeoutMs
                c.requestMethod = method
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "IPCamViewer/1.0")
                // cheap cameras serve one connection at a time: a kept-open connection blocks the next request
                c.setRequestProperty("Connection", "close")
                auth?.let { c.setRequestProperty("Authorization", it) }
                if (body != null) {
                    c.doOutput = true
                    contentType?.let { c.setRequestProperty("Content-Type", it) }
                    c.outputStream.use { it.write(body) }
                }
                val code = try { c.responseCode } catch (e: Exception) {
                    if (log) NetLog.add(host, "HTTP $method $url → ${e.javaClass.simpleName}: ${e.message}", "HTTP ${e.javaClass.simpleName}")
                    throw e
                }
                val ch = c.headerFields.entries.filter { it.key != null && it.key.equals("WWW-Authenticate", true) }.flatMap { it.value }
                if (log) NetLog.add(host, "HTTP $method $url$sent → $code ${c.responseMessage ?: ""}" +
                    (if (code == 401) "  [offered: ${NetLog.describeChallenges(Http.splitChallenges(ch))}]" else "") +
                    (c.getHeaderField("Server")?.let { "  server=$it" } ?: ""), "HTTP $code")
                if (code == 401 && attempt == 0 && user.isNotEmpty()) {
                    val u = URL(url)
                    auth = authHeader(ch, method, u.path.ifEmpty { "/" } + (u.query?.let { "?$it" } ?: ""), user, pass)
                        ?: return Result(code, "", null)
                    sent = "  (sent $lastAuthUsed)"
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
