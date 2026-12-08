package com.mn.ipcamviewer.ai

/** Main colour of a vehicle from its pixels (pure Kotlin, unit tested). */
object Colors {
    val NAMES = listOf("white", "black", "gray", "silver", "red", "orange", "yellow", "green", "blue", "brown", "beige", "purple")

    /** pixels as 0xRRGGBB ints, e.g. from Bitmap.getPixels of the vehicle's body */
    fun dominant(px: IntArray): String? {
        if (px.isEmpty()) return null
        val counts = HashMap<String, Int>()
        for (c in px) {
            val n = name((c shr 16) and 0xff, (c shr 8) and 0xff, c and 0xff)
            counts[n] = (counts[n] ?: 0) + 1
        }
        // windows, tyres and shadows are dark: only call a car black if black really dominates
        val black = counts["black"] ?: 0
        val best = counts.filterKeys { it != "black" }.maxByOrNull { it.value }
        return if (best == null || black > px.size * 0.55) "black" else best.key
    }

    fun name(r: Int, g: Int, b: Int): String {
        val max = maxOf(r, g, b) / 255f
        val min = minOf(r, g, b) / 255f
        val d = max - min
        val s = if (max == 0f) 0f else d / max
        val v = max
        var h = when {
            d == 0f -> 0f
            max == r / 255f -> 60 * (((g - b) / 255f / d) % 6)
            max == g / 255f -> 60 * (((b - r) / 255f / d) + 2)
            else -> 60 * (((r - g) / 255f / d) + 4)
        }
        if (h < 0) h += 360
        return when {
            v < 0.2f -> "black"
            s < 0.15f && v > 0.8f -> "white"
            s < 0.15f && v > 0.55f -> "silver"
            s < 0.18f -> if (v < 0.3f) "black" else "gray"
            h < 15 || h >= 340 -> if (v < 0.45f) "brown" else "red"
            h < 40 -> when { v < 0.55f -> "brown"; s < 0.4f -> "beige"; else -> "orange" }
            h < 70 -> if (s < 0.4f) "beige" else "yellow"
            h < 170 -> "green"
            h < 260 -> "blue"
            h < 290 -> "purple"
            else -> if (v < 0.45f) "brown" else "red"
        }
    }
}
