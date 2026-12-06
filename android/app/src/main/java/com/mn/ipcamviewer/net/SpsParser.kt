package com.mn.ipcamviewer.net

/** Reads the real video resolution from H.264 / H.265 SPS (found in the RTSP SDP). */
object SpsParser {
    private class Bits(private val d: ByteArray) {
        private var pos = 0
        fun u(n: Int): Int {
            var v = 0
            repeat(n) {
                val byte = d.getOrNull(pos shr 3)?.toInt() ?: throw IndexOutOfBoundsException()
                v = (v shl 1) or ((byte shr (7 - (pos and 7))) and 1)
                pos++
            }
            return v
        }
        fun skip(n: Int) { pos += n }
        fun ue(): Int {
            var zeros = 0
            while (u(1) == 0) { zeros++; if (zeros > 31) throw IllegalStateException() }
            return ((1 shl zeros) - 1) + (if (zeros > 0) u(zeros) else 0)
        }
        fun se(): Int { val k = ue(); return if (k and 1 == 1) (k + 1) / 2 else -(k / 2) }
    }

    /** Remove emulation-prevention bytes (00 00 03). */
    private fun rbsp(nal: ByteArray): ByteArray {
        val out = ArrayList<Byte>(nal.size)
        var zeros = 0
        for (b in nal) {
            if (zeros >= 2 && b.toInt() == 3) { zeros = 0; continue }
            out.add(b)
            zeros = if (b.toInt() == 0) zeros + 1 else 0
        }
        return out.toByteArray()
    }

    fun h264(nal: ByteArray): Pair<Int, Int>? = try {
        val b = Bits(rbsp(nal))
        b.skip(8) // NAL header
        val profile = b.u(8); b.skip(16); b.ue()
        var chroma = 1
        if (profile in setOf(100, 110, 122, 244, 44, 83, 86, 118, 128, 138, 139, 134, 135)) {
            chroma = b.ue()
            if (chroma == 3) b.skip(1)
            b.ue(); b.ue(); b.skip(1)
            if (b.u(1) == 1) {
                for (i in 0 until if (chroma != 3) 8 else 12) {
                    if (b.u(1) == 1) {
                        var last = 8; var next = 8
                        repeat(if (i < 6) 16 else 64) {
                            if (next != 0) next = (last + b.se() + 256) % 256
                            last = if (next == 0) last else next
                        }
                    }
                }
            }
        }
        b.ue()
        when (b.ue()) {
            0 -> b.ue()
            1 -> { b.skip(1); b.se(); b.se(); repeat(b.ue()) { b.se() } }
        }
        b.ue(); b.skip(1)
        val wMbs = b.ue() + 1
        val hMap = b.ue() + 1
        val frameMbsOnly = b.u(1)
        if (frameMbsOnly == 0) b.skip(1)
        b.skip(1)
        var w = wMbs * 16
        var h = (2 - frameMbsOnly) * hMap * 16
        if (b.u(1) == 1) {
            val cx = if (chroma == 0) 1 else if (chroma == 3) 1 else 2
            val cy = (2 - frameMbsOnly) * (if (chroma == 1) 2 else 1)
            val l = b.ue(); val r = b.ue(); val t = b.ue(); val bo = b.ue()
            w -= (l + r) * cx; h -= (t + bo) * cy
        }
        if (w in 16..16384 && h in 16..16384) w to h else null
    } catch (e: Exception) { null }

    fun h265(nal: ByteArray): Pair<Int, Int>? = try {
        val b = Bits(rbsp(nal))
        b.skip(16) // NAL header
        b.skip(4)
        val maxSub = b.u(3)
        b.skip(1)
        b.skip(96) // general profile_tier_level
        val profPresent = IntArray(maxSub); val lvlPresent = IntArray(maxSub)
        for (i in 0 until maxSub) { profPresent[i] = b.u(1); lvlPresent[i] = b.u(1) }
        if (maxSub > 0) for (i in maxSub until 8) b.skip(2)
        for (i in 0 until maxSub) { if (profPresent[i] == 1) b.skip(88); if (lvlPresent[i] == 1) b.skip(8) }
        b.ue()
        val chroma = b.ue()
        if (chroma == 3) b.skip(1)
        var w = b.ue(); var h = b.ue()
        if (b.u(1) == 1) {
            val sx = if (chroma == 1 || chroma == 2) 2 else 1
            val sy = if (chroma == 1) 2 else 1
            val l = b.ue(); val r = b.ue(); val t = b.ue(); val bo = b.ue()
            w -= (l + r) * sx; h -= (t + bo) * sy
        }
        if (w in 16..16384 && h in 16..16384) w to h else null
    } catch (e: Exception) { null }
}
