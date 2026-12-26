package com.mn.p2paim.core

import kotlin.math.sqrt

enum class Verdict { CLEAR, FRESNEL, BLOCKED }

/**
 * The ground under a link. [ground] holds evenly spaced elevations raised by the earth's bulge, so the
 * link itself is a straight line from [startH] to [endH].
 */
class Profile(raw: DoubleArray, val distance: Double, heightA: Double, heightB: Double, val freqGhz: Double) {
    val ground = DoubleArray(raw.size) { i ->
        val d1 = distance * i / (raw.size - 1)
        raw[i] + d1 * (distance - d1) / (2 * Geo.K * Geo.EARTH_R)
    }
    val startH = raw.first() + heightA
    val endH = raw.last() + heightB

    fun line(i: Int) = startH + (endH - startH) * i / (ground.size - 1)

    /** Radius of the first Fresnel zone: the space around the line that the signal needs. */
    fun fresnel(i: Int): Double {
        val d1 = distance * i / (ground.size - 1)
        return sqrt(0.299792458 / freqGhz * d1 * (distance - d1) / distance)
    }

    /** The place that disturbs the link most, and how many metres the line has to rise there. */
    val worst: Int = (1 until ground.size - 1).maxByOrNull { need(it) } ?: 0
    val worstDistance get() = distance * worst / (ground.size - 1)
    val clearance get() = line(worst) - ground[worst]
    val lift get() = need(worst).coerceAtLeast(0.0)

    val verdict = when {
        (1 until ground.size - 1).any { line(it) < ground[it] } -> Verdict.BLOCKED
        need(worst) > 0 -> Verdict.FRESNEL
        else -> Verdict.CLEAR
    }

    /** How tall something at sample [i] may be before it disturbs the link. */
    fun room(i: Int) = -need(i)

    private inline fun at(d: Double, f: (Int) -> Double): Double {
        val x = (d / distance * (ground.size - 1)).coerceIn(0.0, ground.size - 1.0)
        val i = x.toInt().coerceAtMost(ground.size - 2)
        return f(i) + (f(i + 1) - f(i)) * (x - i)
    }
    fun groundAt(d: Double) = at(d) { ground[it] }
    fun lineAt(d: Double) = at(d) { line(it) }
    fun roomAt(d: Double) = at(d) { room(it) }

    /** 60 % of the Fresnel zone free counts as a full-strength link. */
    private fun need(i: Int) = ground[i] + 0.6 * fresnel(i) - line(i)
}
