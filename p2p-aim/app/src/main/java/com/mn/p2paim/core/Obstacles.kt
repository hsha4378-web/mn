package com.mn.p2paim.core

import kotlin.math.*

/** Something standing on the ground: an outline, or a single point. [height] is null when nobody recorded it. */
data class Building(val name: String?, val outline: List<LatLon>, val height: Double?, val byHand: Boolean = false)

/** A building on the way. [room] is how tall it may be before it disturbs the link. */
data class Crossing(val building: Building, val distance: Double, val room: Double, val blockedAbove: Double) {
    val verdict = when {
        building.height == null -> null
        building.height > blockedAbove -> Verdict.BLOCKED
        building.height > room -> Verdict.FRESNEL
        else -> Verdict.CLEAR
    }
    val missing get() = (building.height ?: 0.0) - room
}

/** Ground and buildings under a link taken together. */
class Analysis(val from: LatLon, val to: LatLon, val profile: Profile, buildings: List<Building>) {
    val crossings = buildings.mapNotNull(::crossing).sortedBy { it.distance }

    /** Buildings that disturb the link, the worst first. */
    val inTheWay = crossings.filter { it.verdict == Verdict.BLOCKED || it.verdict == Verdict.FRESNEL }.sortedByDescending { it.missing }

    /** Mapped buildings of unknown height where the link runs so low that an ordinary one could reach it. */
    val unsure = crossings.filter { it.verdict == null && it.room < ORDINARY }

    val verdict = maxOf(profile.verdict, inTheWay.maxOfOrNull { it.verdict!! } ?: Verdict.CLEAR)

    /** Stretches, in metres from the start, where a building of ordinary height would disturb the link, mapped or not. */
    val low: List<ClosedFloatingPointRange<Double>> = buildList {
        val step = profile.distance / (profile.ground.size - 1)
        var start = -1
        for (i in 0..profile.ground.size) {
            val isLow = i < profile.ground.size && profile.room(i) < ORDINARY
            if (isLow && start < 0) start = i
            if (!isLow && start >= 0) {
                if (i - 1 > start) add(start * step..(i - 1) * step)
                start = -1
            }
        }
    }

    fun at(distance: Double) = Geo.between(from, to, distance / profile.distance)

    /** Metres along and beside the line. */
    private fun place(p: LatLon): Pair<Double, Double> {
        val k = cos(Math.toRadians((from.lat + to.lat) / 2))
        val bx = (to.lon - from.lon) * k
        val by = to.lat - from.lat
        val px = (p.lon - from.lon) * k
        val py = p.lat - from.lat
        val len = hypot(bx, by)
        val scale = profile.distance / len
        return (px * bx + py * by) / len * scale to (px * by - py * bx) / len * scale
    }

    fun distanceOf(p: LatLon) = place(p).first

    private fun crossing(b: Building): Crossing? {
        val pts = b.outline.map(::place)
        val beside = if (pts.size == 1) POINT_REACH else EDGE_REACH
        val hits = pts.filter { abs(it.second) <= beside }.map { it.first }.toMutableList()
        for ((u, v) in pts.zipWithNext()) if (u.second * v.second < 0)
            hits += u.first + (v.first - u.first) * u.second / (u.second - v.second)
        if (hits.isEmpty()) return null
        // The buildings that the antennas themselves stand on or beside are not in the way.
        val margin = if (b.byHand) 0.0 else END_MARGIN
        val d = hits.average()
        if (hits.min() < margin || hits.max() > profile.distance - margin) return null
        return Crossing(b, d, profile.roomAt(d), profile.lineAt(d) - profile.groundAt(d))
    }

    companion object {
        /** About three storeys and a roof. */
        const val ORDINARY = 12.0
        private const val EDGE_REACH = 3.0
        private const val POINT_REACH = 15.0
        private const val END_MARGIN = 15.0
    }
}

object BuildingTags {
    private val number = Regex("""^\s*(\d+(?:[.,]\d+)?)\s*(m|meters?|metres?)?\s*$""", RegexOption.IGNORE_CASE)

    /** Height in metres from OpenStreetMap tags; a storey counts as 3.2 m. */
    fun height(tag: (String) -> String?): Double? {
        fun read(k: String) = tag(k)?.let { number.find(it) }?.groupValues?.get(1)?.replace(',', '.')?.toDouble()?.takeIf { it > 0 }
        return read("height") ?: read("building:levels")?.let { it * 3.2 }
    }
}
