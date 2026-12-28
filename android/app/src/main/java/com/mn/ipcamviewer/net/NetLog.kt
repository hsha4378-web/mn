package com.mn.ipcamviewer.net

import java.util.concurrent.ConcurrentHashMap

/**
 * Technical log of the requests sent to one device while a camera is being set up: every HTTP / RTSP
 * answer code, the login methods the device offered and the one that was sent. Shown to the user when a
 * camera cannot be added, so the real cause is visible instead of only "wrong password".
 */
object NetLog {
    private class Log { val lines = mutableListOf<String>(); val codes = LinkedHashSet<String>() }
    private val logs = ConcurrentHashMap<String, Log>()

    fun start(host: String) { if (host.isNotEmpty()) logs[host] = Log() }

    fun active(host: String?) = host != null && (logs.containsKey(host) || logs.size == 1)

    /** hides passwords inside addresses (Xiongmai: ...&password=XXX&..., or user:pass@) */
    fun mask(s: String) = s.replace(Regex("(?i)(password=|pwd=|passwd=)[^&_\\s?]*"), "$1***").replace(Regex("""(\w+://)[^:/@\s]+:[^@\s]*@"""), "$1***@")

    fun add(host: String?, line0: String, code: String? = null) {
        val line = mask(line0)
        val l = logs[host ?: return] ?: logs.values.singleOrNull() ?: return
        synchronized(l) {
            if (l.lines.size < 300) l.lines += line
            if (code != null) l.codes += code
        }
    }

    /** ends the log and returns (lines, short codes) */
    fun stop(host: String): Pair<List<String>, List<String>> {
        val l = logs.remove(host) ?: return emptyList<String>() to emptyList()
        return synchronized(l) { l.lines.toList() to l.codes.toList() }
    }

    /** "Digest realm=.. algorithm=SHA-256" → short description of what the device offered */
    fun describeChallenges(ch: List<String>): String =
        if (ch.isEmpty()) "no login method offered" else ch.joinToString(" | ") { c ->
            val scheme = c.trim().substringBefore(' ')
            val p = Http.parseChallenge(c.trim())
            listOfNotNull(scheme, p["algorithm"]?.let { "algorithm=$it" }, p["qop"]?.let { "qop=$it" }, p["stale"]?.let { "stale=$it" }, p["realm"]?.let { "realm=\"$it\"" }).joinToString(" ")
        }
}
