package com.mn.ipcamviewer.player

import android.content.Context
import com.mn.ipcamviewer.R
import java.net.URI

/**
 * libVLC writes its errors to the app's own log (an app may always read its own log). The lines of the
 * player thread that opened a camera's URL tell the real reason when a stream fails (refused port,
 * wrong password, wrong path, too many connections, unsupported codec ...).
 */
object VlcLog {
    private val lineRe = Regex("""^\S+\s+\S+\s+\d+\s+(\d+)\s+([VDIWEF])\s+(\S+)\s*:\s?(.*)$""")
    private val credsRe = Regex("""(\w+://)[^:/@\s]+:[^@\s]*@""")

    data class Line(val tid: String, val level: Char, val text: String)

    fun read(max: Int = 800): List<Line> = runCatching {
        val p = ProcessBuilder("logcat", "-d", "-t", "$max", "-v", "threadtime", "VLC:V", "VLC/*:V", "LibVLC/*:V", "*:S")
            .redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readLines()
        p.waitFor()
        out.mapNotNull { l ->
            val m = lineRe.find(l) ?: return@mapNotNull null
            val time = l.substring(6, minOf(18, l.length)).trim()
            Line(m.groupValues[1], m.groupValues[2][0], "$time ${m.groupValues[2]} ${mask(m.groupValues[4])}")
        }
    }.getOrDefault(emptyList())

    fun mask(s: String) = com.mn.ipcamviewer.net.NetLog.mask(s.replace(credsRe, "$1***@"))

    /** warning/error lines of the newest player thread that worked on this URL */
    fun linesFor(url: String, all: List<Line> = read()): List<String> {
        val u = runCatching { URI(url.trim()) }.getOrNull() ?: return emptyList()
        val host = u.host ?: return emptyList()
        val path = u.rawPath ?: ""
        val tid = all.lastOrNull { it.text.contains(host) && (path.length <= 1 || it.text.contains(path)) }?.tid ?: return emptyList()
        return all.filter { it.tid == tid && it.level in "WEF" }.map { it.text }.takeLast(15)
    }

    /** a plain explanation for the most telling line, or null when nothing is recognised */
    fun explain(context: Context, lines: List<String>, url: String): String? {
        val port = runCatching { URI(url.trim()).let { if (it.port > 0) it.port else if (it.scheme.equals("rtsp", true)) 554 else 80 } }.getOrDefault(554)
        val text = lines.joinToString("\n").lowercase()
        fun has(vararg k: String) = k.any { text.contains(it) }
        val res = when {
            has(" 401", "unauthorized", "authentication failed", "authorization failed") -> R.string.vlc_auth
            has("connection refused") -> return context.getString(R.string.vlc_refused, port.toString())
            has("timed out", "timeout", "no route to host", "unreachable") -> R.string.vlc_timeout
            has(" 453", "not enough bandwidth", " 503", "service unavailable") -> R.string.vlc_too_many
            has(" 404", "not found", " 454") -> R.string.vlc_not_found
            has(" 461", "unsupported transport") -> R.string.vlc_transport
            has("codec not supported", "no suitable decoder", "could not find decoder", "decoder not found", "unsupported codec") -> R.string.vlc_codec
            has("mediacodec") && has("error", "failed") -> R.string.vlc_hw
            has("failed to setup rtsp session", "setup failed") -> R.string.vlc_setup
            else -> return null
        }
        return context.getString(res)
    }
}
