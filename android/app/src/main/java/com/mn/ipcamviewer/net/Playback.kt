package com.mn.ipcamviewer.net

import com.mn.ipcamviewer.data.Camera
import java.net.URI
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Recordings on the DVR / NVR's hard disk: which parts of a day were recorded, and the RTSP address that
 * plays them from a given time. Hikvision (ISAPI) and Dahua (CGI) are supported.
 */
object Playback {
    enum class Kind { HIKVISION, DAHUA, NONE }

    /** a recorded part of the day, in the device's local time */
    data class Segment(val start: Long, val end: Long)

    fun kindOf(c: Camera): Kind {
        val u = c.url.lowercase()
        return when {
            Hikvision.channelId(c.url) != null || c.brand == "hikvision" -> Kind.HIKVISION
            u.contains("cam/realmonitor") || c.brand == "dahua" -> Kind.DAHUA
            else -> Kind.NONE
        }
    }

    private fun host(c: Camera) = c.host.ifBlank { runCatching { URI(c.url.trim()).host }.getOrNull() ?: "" }
    private fun rtspPort(c: Camera) = runCatching { URI(c.url.trim()).port }.getOrNull()?.takeIf { it > 0 } ?: 554
    private fun httpPorts(c: Camera) = listOf(c.onvifPort, 80).filter { it > 0 && it != 8899 && it != 2020 && it != 8000 }.distinct()

    /** Hikvision track of the camera's main stream: channel 1 → 101, channel 12 → 1201 */
    fun hikTrack(c: Camera): Int {
        val id = Hikvision.channelId(c.url) ?: (c.channel * 100 + 1)
        return (id / 100) * 100 + 1
    }

    private fun dahuaChannel(c: Camera): Int =
        Regex("channel=(\\d+)").find(c.url)?.groupValues?.get(1)?.toIntOrNull() ?: c.channel

    /** RTSP address that plays the recording from [from] (local time) to the end of that day */
    fun url(c: Camera, from: Long): String {
        val end = dayStart(from) + 24 * 3600_000L - 1000
        return when (kindOf(c)) {
            Kind.HIKVISION -> {
                val f = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US)
                "rtsp://${host(c)}:${rtspPort(c)}/Streaming/tracks/${hikTrack(c)}/?starttime=${f.format(Date(from))}&endtime=${f.format(Date(end))}"
            }
            Kind.DAHUA -> {
                val f = SimpleDateFormat("yyyy_MM_dd_HH_mm_ss", Locale.US)
                "rtsp://${host(c)}:${rtspPort(c)}/cam/playback?channel=${dahuaChannel(c)}&subtype=0&starttime=${f.format(Date(from))}&endtime=${f.format(Date(end))}"
            }
            Kind.NONE -> ""
        }
    }

    fun dayStart(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Background thread. Recorded parts of the day that holds [day]; throws with a readable reason. */
    fun search(c: Camera, day: Long): List<Segment> = when (kindOf(c)) {
        Kind.HIKVISION -> searchHik(c, dayStart(day))
        Kind.DAHUA -> searchDahua(c, dayStart(day))
        Kind.NONE -> throw Exception("not supported")
    }

    private fun searchHik(c: Camera, day: Long): List<Segment> {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val parse = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
        val out = mutableListOf<Segment>()
        var lastError = "no answer"
        for (port in httpPorts(c)) {
            var pos = 0
            val sid = UUID.randomUUID().toString().uppercase()
            while (pos < 2000) {
                val body = """<?xml version="1.0" encoding="UTF-8"?>
<CMSearchDescription><searchID>$sid</searchID>
<trackList><trackID>${hikTrack(c)}</trackID></trackList>
<timeSpanList><timeSpan><startTime>${iso.format(Date(day))}</startTime><endTime>${iso.format(Date(day + 24 * 3600_000L - 1000))}</endTime></timeSpan></timeSpanList>
<maxResults>100</maxResults><searchResultPostion>$pos</searchResultPostion>
<metadataList><metadataDescriptor>//recordType.meta.std-cgi.com</metadataDescriptor></metadataList>
</CMSearchDescription>"""
                val r = try {
                    Http.request("http://${host(c)}:$port/ISAPI/ContentMgmt/search", c.username, c.password, "POST",
                        body.toByteArray(), "application/xml", timeoutMs = 10000)
                } catch (e: Exception) { lastError = e.javaClass.simpleName; break }
                if (r.code == 401) throw Exception("HTTP 401 (user / password)")
                if (r.code !in 200..299) { lastError = "HTTP ${r.code}"; break }
                val xml = String(r.body ?: ByteArray(0))
                val items = Regex("<timeSpan>\\s*<startTime>([^<]+)</startTime>\\s*<endTime>([^<]+)</endTime>").findAll(xml).toList()
                for (m in items) {
                    val s = runCatching { parse.parse(m.groupValues[1].take(19))!!.time }.getOrNull() ?: continue
                    val e = runCatching { parse.parse(m.groupValues[2].take(19))!!.time }.getOrNull() ?: continue
                    out += Segment(s, e)
                }
                val status = Regex("<responseStatusStrg>([^<]+)</responseStatusStrg>").find(xml)?.groupValues?.get(1) ?: ""
                if (status != "MORE" || items.isEmpty()) return merge(out)
                pos += items.size
            }
            if (out.isNotEmpty()) return merge(out)
        }
        throw Exception(lastError)
    }

    private fun searchDahua(c: Camera, day: Long): List<Segment> {
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8").replace("+", "%20") }
        var lastError = "no answer"
        for (port in httpPorts(c)) {
            val base = "http://${host(c)}:$port/cgi-bin/mediaFileFind.cgi?action="
            fun get(q: String): String {
                val r = Http.request(base + q, c.username, c.password, timeoutMs = 10000)
                if (r.code == 401) throw Exception("HTTP 401 (user / password)")
                if (r.code !in 200..299) throw Exception("HTTP ${r.code}")
                return String(r.body ?: ByteArray(0))
            }
            try {
                val obj = Regex("result=(\\d+)").find(get("factory.create"))?.groupValues?.get(1) ?: throw Exception("factory.create")
                val out = mutableListOf<Segment>()
                try {
                    get("findFile&object=$obj&condition.Channel=${dahuaChannel(c)}&condition.StartTime=${enc(f.format(Date(day)))}" +
                        "&condition.EndTime=${enc(f.format(Date(day + 24 * 3600_000L - 1000)))}&condition.Types[0]=dav")
                    repeat(20) {
                        val t = get("findNextFile&object=$obj&count=100")
                        val starts = Regex("items\\[(\\d+)]\\.StartTime=(.+)").findAll(t).associate { it.groupValues[1] to it.groupValues[2].trim() }
                        val ends = Regex("items\\[(\\d+)]\\.EndTime=(.+)").findAll(t).associate { it.groupValues[1] to it.groupValues[2].trim() }
                        if (starts.isEmpty()) return@repeat
                        for ((i, s) in starts) {
                            val a = runCatching { f.parse(s)!!.time }.getOrNull() ?: continue
                            val b = ends[i]?.let { runCatching { f.parse(it)!!.time }.getOrNull() } ?: continue
                            out += Segment(a, b)
                        }
                        if (starts.size < 100) return merge(out)
                    }
                } finally {
                    runCatching { get("close&object=$obj") }
                    runCatching { get("destroy&object=$obj") }
                }
                return merge(out)
            } catch (e: Exception) {
                if (e.message?.contains("401") == true) throw e
                lastError = e.message ?: e.javaClass.simpleName
            }
        }
        throw Exception(lastError)
    }

    /** joins parts that touch or overlap (a DVR saves one file every few minutes) */
    fun merge(list: List<Segment>): List<Segment> {
        val out = mutableListOf<Segment>()
        for (s in list.sortedBy { it.start }) {
            val l = out.lastOrNull()
            if (l != null && s.start <= l.end + 5000) out[out.size - 1] = Segment(l.start, maxOf(l.end, s.end)) else out += s
        }
        return out
    }
}
