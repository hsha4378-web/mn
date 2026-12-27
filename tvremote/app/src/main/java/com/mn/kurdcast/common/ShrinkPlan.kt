package com.mn.kurdcast.common

/** Which lower qualities a video of the phone can be sent in, and how big they get. Pure: unit tested. */
object ShrinkPlan {
    /** [lines]: the short side of the picture, so an upright video counts the same as a lying one. */
    class Video(val width: Int, val height: Int, val durationMs: Long, val size: Long) {
        val lines get() = minOf(width, height)
        val bps get() = if (durationMs > 0 && size > 0) size * 8000 / durationMs else 0
    }
    class Option(val lines: Int, val videoBps: Int, val size: Long)

    private const val AUDIO = 128_000
    private val levels = listOf(1080 to 6_000_000, 720 to 3_000_000, 480 to 1_400_000)

    /** Only what makes the video clearly lighter, best first; the same picture size counts when the file is heavy. */
    fun options(v: Video): List<Option> {
        if (v.lines <= 0 || v.durationMs <= 0) return emptyList()
        return levels.filter { (l, bps) -> l <= v.lines && (v.bps == 0L || (bps + AUDIO) * 10L <= v.bps * 8) }
            .map { (l, bps) -> Option(l, bps, (bps + AUDIO).toLong() * v.durationMs / 8000) }
    }

    /** Home Wi-Fi and TV boxes manage about 10 Mbit/s without stopping: above that the best lighter one is suggested, else the video as it is (null). */
    fun suggested(v: Video): Option? = if (v.bps > 10_000_000) options(v).firstOrNull() else null

    /** Enough is ready to begin: at the speed so far the TV never catches up with the phone. All in ms of film, [spent] in ms of clock. */
    fun canStart(ready: Long, spent: Long, total: Long): Boolean {
        if (ready < 40_000 || spent <= 0) return false
        val speed = ready.toDouble() / spent
        return ready >= total * (1.15 - speed)
    }

    /** What is left, from the time spent on [pct] percent; -1 while it is too early to say. */
    fun left(spentMs: Long, pct: Int): Long = if (pct < 3 || spentMs < 5000) -1 else spentMs * (100 - pct) / pct
}
