package com.mn.kurdcast.common

import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.Locale

/**
 * Takes a fragmented MP4 while it is being made and passes it on so that it can be played before it is finished:
 * every fragment gets its start time (Media3's muxer leaves it out) and becomes one part of an HLS playlist.
 * Pure: unit tested.
 */
class LiveMp4(private val out: OutputStream) : OutputStream() {
    private class Track(val scale: Int, val video: Boolean) { val times = ArrayDeque<Long>() }
    private class Part(val at: Long, val size: Long, val us: Long)

    private val tracks = ArrayList<Track>()
    private val parts = ArrayList<Part>()
    private var init = 0L
    private var ended = false

    private var pos = 0L                  // bytes passed on
    private val head = ByteBuffer.allocate(8)
    private var box: ByteBuffer? = null   // a moof being collected
    private var rest = 0L                 // of a box that is passed on as it comes
    private var type = ""
    private var partAt = 0L
    private var partUs = 0L

    /** When the picture after the fragment that is written next begins; -1 at the end of the film. */
    var nextVideoUs = -1L
    /** How much can be played already. */
    @Volatile var readyMs = 0L; private set

    fun addTrack(scale: Int, video: Boolean) { tracks.add(Track(scale, video)) }
    /** Call after the muxer took the sample: a fragment holds only the samples before it. */
    fun sample(track: Int, us: Long) { tracks[track].times.addLast(us) }
    @Synchronized fun end() { ended = true }

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        var i = off; val to = off + len
        while (i < to) {
            val m = box
            if (m != null) {
                val n = minOf(m.remaining(), to - i); m.put(b, i, n); i += n
                if (!m.hasRemaining()) { box = null; partAt = pos; emit(stamp(m.array())) }
            } else if (rest > 0) {
                val n = minOf(rest, (to - i).toLong()).toInt()
                out.write(b, i, n); pos += n; i += n; rest -= n
                if (rest == 0L) closeBox()
            } else {
                head.put(b[i++])
                if (head.hasRemaining()) continue
                val size = head.getInt(0).toLong() and 0xffffffffL
                type = String(head.array(), 4, 4, Charsets.ISO_8859_1)
                if (type == "moof") box = ByteBuffer.allocate(size.toInt()).put(head.array())
                else { emit(head.array()); rest = size - 8; if (rest == 0L) closeBox() }
                head.clear()
            }
        }
    }

    private fun emit(b: ByteArray) { out.write(b); pos += b.size }

    @Synchronized private fun closeBox() {
        if (type == "moov") init = pos
        if (type == "mdat") { parts.add(Part(partAt, pos - partAt, partUs)); readyMs += partUs / 1000 }
    }

    /** Adds the start time to every track of the fragment; positions count from the fragment, not from the file. */
    private fun stamp(moof: ByteArray): ByteArray {
        val s = ByteBuffer.wrap(moof)
        val trafs = boxes(s, 8, moof.size).filter { it.first == "traf" }.map { it.second }
        val grow = 12 * trafs.size // tfhd loses its 8 byte position, tfdt brings 20
        val d = ByteBuffer.allocate(moof.size + grow)
        d.put(moof, 0, 8); d.putInt(0, d.capacity())
        partUs = 0
        for ((name, r) in boxes(s, 8, moof.size)) {
            if (name != "traf") { d.put(moof, r.first, r.last - r.first + 1); continue }
            val traf = d.position()
            d.put(moof, r.first, 8); d.putInt(traf, r.last - r.first + 1 + 12)
            var t: Track? = null
            for ((n, c) in boxes(s, r.first + 8, r.last + 1)) when (n) {
                "tfhd" -> {
                    val id = s.getInt(c.first + 12)
                    t = tracks[id - 1]
                    d.putInt(16).put("tfhd".toByteArray()).putInt(0x020000).putInt(id)
                    d.putInt(20).put("tfdt".toByteArray()).putInt(1 shl 24).putLong(t.times.first().coerceAtLeast(0) * t.scale / 1_000_000)
                }
                "trun" -> {
                    val at = d.position()
                    d.put(moof, c.first, c.last - c.first + 1)
                    d.putInt(at + 16, s.getInt(c.first + 16) + grow)
                    val track = t!!
                    val count = s.getInt(c.first + 12)
                    val first = track.times.first()
                    repeat(count) { track.times.removeFirst() }
                    if (track.video) partUs = if (nextVideoUs > first) nextVideoUs - first else {
                        val step = if (s.getInt(c.first + 8) and 0x800 != 0) 16 else 12
                        (0 until count).sumOf { s.getInt(c.first + 20 + it * step).toLong() } * 1_000_000 / track.scale
                    }
                }
                else -> d.put(moof, c.first, c.last - c.first + 1)
            }
        }
        return d.array()
    }

    private fun boxes(b: ByteBuffer, from: Int, to: Int): List<Pair<String, IntRange>> {
        val l = ArrayList<Pair<String, IntRange>>(); var i = from
        while (i + 8 <= to) {
            val n = b.getInt(i); if (n < 8) break
            l.add(String(b.array(), i + 4, 4, Charsets.ISO_8859_1) to (i until i + n)); i += n
        }
        return l
    }

    /** What can be played now; the TV asks again until the end is in it. */
    @Synchronized fun playlist(): String {
        val s = StringBuilder("#EXTM3U\n#EXT-X-VERSION:7\n")
        // the TV gives up when nothing new came for 3.5 times this
        s.append("#EXT-X-TARGETDURATION:").append(maxOf(10L, parts.maxOfOrNull { it.us / 1_000_000 + 1 } ?: 0)).append('\n')
        s.append("#EXT-X-MEDIA-SEQUENCE:0\n#EXT-X-PLAYLIST-TYPE:").append(if (ended) "VOD" else "EVENT").append('\n')
        s.append("#EXT-X-INDEPENDENT-SEGMENTS\n#EXT-X-START:TIME-OFFSET=0,PRECISE=YES\n")
        s.append("#EXT-X-MAP:URI=\"$FILE\",BYTERANGE=\"$init@0\"\n")
        for (p in parts) s.append(String.format(Locale.US, "#EXTINF:%.6f,\n#EXT-X-BYTERANGE:%d@%d\n%s\n", p.us / 1e6, p.size, p.at, FILE))
        if (ended) s.append("#EXT-X-ENDLIST\n")
        return s.toString()
    }

    override fun flush() = out.flush()
    override fun close() = out.close()

    companion object { const val FILE = "video.mp4" }
}
