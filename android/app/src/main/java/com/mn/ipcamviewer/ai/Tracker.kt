package com.mn.ipcamviewer.ai

import kotlin.math.max
import kotlin.math.min

/** Box in 0..1 frame coordinates. */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w get() = r - l
    val h get() = b - t
    fun iou(o: Box): Float {
        val iw = max(0f, min(r, o.r) - max(l, o.l))
        val ih = max(0f, min(b, o.b) - max(t, o.t))
        val inter = iw * ih
        val union = w * h + o.w * o.h - inter
        return if (union <= 0f) 0f else inter / union
    }
}

class Track(val id: Int, val kind: Kind, var label: String, var box: Box, var lastSeen: Long) {
    var eventId = ""
    var plate = ""
    var plateTries = 0
    var seenCount = 1
    /** a phone alert was sent (or is not wanted) for this object */
    var notified = false
}

/**
 * Follows objects from frame to frame so one person / car is logged once, not every second.
 * A vehicle that stops being detected is remembered for a while (parked cars flicker), people shortly.
 */
class Tracker(
    private val forgetPersonMs: Long = 20_000,
    private val forgetVehicleMs: Long = 10 * 60_000,
) {
    private val tracks = mutableListOf<Track>()
    private var nextId = 1

    /** Updates the tracks with this frame's detections; returns them as (track, isNew). */
    fun update(found: List<Pair<Kind, Pair<String, Box>>>, now: Long): List<Pair<Track, Boolean>> {
        tracks.removeAll { now - it.lastSeen > if (it.kind == Kind.PERSON) forgetPersonMs else forgetVehicleMs }
        val used = HashSet<Track>()
        val out = mutableListOf<Pair<Track, Boolean>>()
        for ((kind, lb) in found.sortedByDescending { it.second.second.w * it.second.second.h }) {
            val (label, box) = lb
            val match = tracks.filter { it.kind == kind && it !in used }
                .map { it to it.box.iou(box) }
                .filter { (t, iou) -> iou > 0.3f || (iou > 0.1f && now - t.lastSeen < 3000) }
                .maxByOrNull { it.second }?.first
            if (match != null) {
                match.box = box; match.lastSeen = now; match.label = label; match.seenCount++
                used += match
                out += match to false
            } else {
                val t = Track(nextId++, kind, label, box, now)
                tracks += t
                used += t
                out += t to true
            }
        }
        return out
    }

    fun clear() = tracks.clear()
}
