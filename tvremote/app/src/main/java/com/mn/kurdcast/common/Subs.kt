package com.mn.kurdcast.common

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** Subtitle files (SRT / WebVTT) read by our own renderer, so they can be moved earlier/later. */
object Subs {
    data class Cue(val start: Long, val end: Long, val text: String)

    /** Kurdish/Arabic subtitles are often Windows-1256, not UTF-8. */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
        return try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1256"))
        }
    }

    private val time = Regex("""(?:(\d+):)?(\d{1,2}):(\d{1,2})[,.](\d{1,3})""")

    private fun ms(m: MatchResult): Long {
        val h = m.groupValues[1].ifEmpty { "0" }.toLong()
        val frac = m.groupValues[4].padEnd(3, '0').take(3).toLong()
        return ((h * 60 + m.groupValues[2].toLong()) * 60 + m.groupValues[3].toLong()) * 1000 + frac
    }

    private val tags = Regex("""<[^>]+>|\{\\[^}]*\}""")

    private val assTime = Regex("""(\d+):(\d{2}):(\d{2})[.](\d{1,3})""")

    /** ASS/SSA: "Dialogue: 0,0:00:01.00,0:00:02.50,Default,,0,0,0,,Text\Nline two". */
    private fun parseAss(text: String): List<Cue> {
        val out = ArrayList<Cue>()
        var textIndex = 9; var startIndex = 1; var endIndex = 2
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("Format:", true) && textIndex == 9) {
                val f = line.substringAfter(':').split(',').map { it.trim().lowercase() }
                f.indexOf("text").takeIf { it >= 0 }?.let { textIndex = it }
                f.indexOf("start").takeIf { it >= 0 }?.let { startIndex = it }
                f.indexOf("end").takeIf { it >= 0 }?.let { endIndex = it }
            }
            if (!line.startsWith("Dialogue:", true)) continue
            val parts = line.substringAfter(':').split(',', limit = textIndex + 1)
            if (parts.size <= textIndex) continue
            val s = assTime.find(parts[startIndex].trim()) ?: continue
            val e = assTime.find(parts[endIndex].trim()) ?: continue
            val body = parts[textIndex].replace(tags, "").replace("\\N", "\n").replace("\\n", "\n").replace("\\h", " ").trim()
            if (body.isNotEmpty()) out.add(Cue(ms(s), ms(e), body))
        }
        return out.sortedBy { it.start }
    }

    fun parse(text: String): List<Cue> {
        if (text.contains("[Events]", true) || text.contains("\nDialogue:", true)) return parseAss(text)
        val out = ArrayList<Cue>()
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.contains("-->")) {
                val ts = time.findAll(line).toList()
                if (ts.size >= 2) {
                    val sb = StringBuilder()
                    i++
                    while (i < lines.size && lines[i].isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append('\n')
                        sb.append(lines[i].replace(tags, "").trim())
                        i++
                    }
                    if (sb.isNotBlank()) out.add(Cue(ms(ts[0]), ms(ts[1]), sb.toString()))
                    continue
                }
            }
            i++
        }
        return out.sortedBy { it.start }
    }

    /** Text to show at [posMs] (binary search; cues may overlap, so neighbours are joined). */
    fun at(cues: List<Cue>, posMs: Long): String {
        if (cues.isEmpty()) return ""
        var lo = 0; var hi = cues.size - 1; var idx = -1
        while (lo <= hi) { val mid = (lo + hi) / 2; if (cues[mid].start <= posMs) { idx = mid; lo = mid + 1 } else hi = mid - 1 }
        if (idx < 0) return ""
        val parts = ArrayList<String>()
        var j = idx
        while (j >= 0 && idx - j < 4) { val c = cues[j]; if (posMs < c.end) parts.add(0, c.text); j-- }
        return parts.joinToString("\n")
    }
}
