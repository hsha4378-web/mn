package com.mn.ipcamviewer.ai

import java.util.Locale

/** AI areas of a camera: detections outside every area are ignored. Stored as "l,t,r,b;l,t,r,b" (0..1). */
object Zones {
    fun parse(s: String): List<Box> = s.split(';').mapNotNull { part ->
        val v = part.split(',').mapNotNull { it.trim().toFloatOrNull() }
        if (v.size != 4) null else Box(minOf(v[0], v[2]), minOf(v[1], v[3]), maxOf(v[0], v[2]), maxOf(v[1], v[3]))
            .takeIf { it.w > 0.01f && it.h > 0.01f }
    }

    fun format(zones: List<Box>): String = zones.joinToString(";") { b ->
        listOf(b.l, b.t, b.r, b.b).joinToString(",") { String.format(Locale.US, "%.4f", it.coerceIn(0f, 1f)) }
    }

    /**
     * Is the object inside an area? The point used is near the bottom of its box (feet of a person,
     * wheels of a car): an object standing behind the area but overlapping it in the picture does not count.
     */
    fun inside(zones: List<Box>, b: Box): Boolean {
        if (zones.isEmpty()) return true
        val x = (b.l + b.r) / 2
        val y = b.b - b.h * 0.1f
        return zones.any { z -> x in z.l..z.r && y in z.t..z.b }
    }
}
