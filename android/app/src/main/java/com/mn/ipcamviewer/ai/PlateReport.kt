package com.mn.ipcamviewer.ai

import java.util.Calendar

/** Tolerant plate search and per-plate report (pure Kotlin, unit tested). */
object PlateSearch {
    /** characters OCR mixes up on plates are compared as one */
    private fun fold(c: Char): Char = when (c) {
        'O', 'Q', 'D' -> '0'
        'I', 'L', 'T' -> '1'
        'Z' -> '2'
        'S' -> '5'
        'G' -> '6'
        'B' -> '8'
        else -> c
    }

    fun folded(plate: String) = PlateMatch.key(plate).map { fold(it) }.joinToString("")

    /**
     * Does [plate] match the typed [query]? Exact part of the plate, or the same after folding look-alike
     * characters, or (for 5+ characters) one character different / missing / extra.
     */
    fun matches(plate: String, query: String): Boolean {
        val p = folded(plate)
        val q = folded(query)
        if (q.isEmpty() || p.isEmpty()) return false
        if (p.contains(q)) return true
        if (q.length < 5) return false
        // one edit anywhere inside the plate: compare with every window of a similar length
        for (len in (q.length - 1)..(q.length + 1)) {
            if (len <= 0 || len > p.length) continue
            for (i in 0..p.length - len) if (distance(p.substring(i, i + len), q) <= 1) return true
        }
        return false
    }

    fun distance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }
}

data class PlateReport(
    val plate: String,
    val times: Int,
    val days: Int,
    val first: Long,
    val last: Long,
    /** camera name -> times seen there, most first */
    val cameras: List<Pair<String, Int>>,
) {
    companion object {
        /** report of every event whose plate is the same plate as [plate] (look-alike characters folded) */
        fun of(plate: String, events: List<AiEvent>): PlateReport? {
            val k = PlateSearch.folded(plate)
            if (k.isEmpty()) return null
            val hits = events.filter { it.plate.isNotEmpty() && PlateSearch.folded(it.plate) == k }
            if (hits.isEmpty()) return null
            val cal = Calendar.getInstance()
            val days = hits.flatMap { listOf(it.time, it.lastSeen) }.map { t ->
                cal.timeInMillis = t
                cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
            }.toSet().size
            val cams = hits.groupingBy { it.cameraName }.eachCount().toList().sortedByDescending { it.second }
            return PlateReport(plate, hits.size, days, hits.minOf { it.time }, hits.maxOf { maxOf(it.time, it.lastSeen) }, cams)
        }
    }
}
