package com.mn.ipcamviewer.player

/** Where the video sits inside the player's picture (pure Kotlin, unit tested). */
object FrameMath {
    /**
     * The player draws the video "best fit": as big as possible, keeping its shape, centred, with black
     * bars on the free sides. Returns the video's area [left, top, width, height] in a [tw]×[th] picture.
     */
    fun fitRect(tw: Int, th: Int, vw: Int, vh: Int): IntArray {
        if (tw <= 0 || th <= 0 || vw <= 0 || vh <= 0) return intArrayOf(0, 0, maxOf(tw, 0), maxOf(th, 0))
        return if (tw.toLong() * vh > th.toLong() * vw) {
            // picture wider than the video: bars left and right
            val w = (th.toLong() * vw / vh).toInt().coerceIn(1, tw)
            intArrayOf((tw - w) / 2, 0, w, th)
        } else {
            // picture taller than the video: bars top and bottom
            val h = (tw.toLong() * vh / vw).toInt().coerceIn(1, th)
            intArrayOf(0, (th - h) / 2, tw, h)
        }
    }

    /** true when the parts of a [bw]×[bh] picture outside the video's area are (nearly) black */
    fun barsAreBlack(bw: Int, bh: Int, x: Int, y: Int, w: Int, h: Int, pixel: (Int, Int) -> Int): Boolean {
        val points = ArrayList<Pair<Int, Int>>()
        for (k in 1..9) {
            val px = bw * k / 10
            val py = bh * k / 10
            if (y > 2) { points += px to y / 2 }
            if (y + h < bh - 2) { points += px to (y + h + bh) / 2 }
            if (x > 2) { points += x / 2 to py }
            if (x + w < bw - 2) { points += (x + w + bw) / 2 to py }
        }
        if (points.isEmpty()) return false
        return points.all { (px, py) ->
            val c = pixel(px.coerceIn(0, bw - 1), py.coerceIn(0, bh - 1))
            maxOf((c shr 16) and 255, (c shr 8) and 255, c and 255) < 28
        }
    }
}
