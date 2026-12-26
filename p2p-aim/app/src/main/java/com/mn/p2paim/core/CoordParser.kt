package com.mn.p2paim.core

import kotlin.math.abs

/** Finds coordinates in whatever people send: map links, "35.1, 45.2", or degrees-minutes-seconds. */
object CoordParser {
    private const val N = """(-?\d{1,3}(?:\.\d+)?)"""
    private const val SEP = """\s*[,،;]\s*"""
    private val patterns = listOf(
        Regex("""!3d$N!4d$N"""), // the pin itself in a Google Maps link
        Regex("""[?&](?:q|query|ll|daddr|destination|mlat)=(?:loc:)?\s*$N(?:$SEP|&mlon=)$N"""),
        Regex("""/(?:search|place|dir)/(?:[^/@]*/)?$N$SEP$N"""),
        Regex("""@$N,$N"""), // only the centre of the map view
        Regex("""geo:$N,$N"""),
        Regex("""(?:center|markers)=$N$SEP$N"""),
        Regex("""(?<![\d.])(-?\d{1,3}\.\d+)$SEP(-?\d{1,3}\.\d+)"""),
        Regex("""(?<![\d.])(-?\d{1,3}\.\d{3,})\s+(-?\d{1,3}\.\d{3,})"""),
    )
    private val dms = Regex(
        """(\d{1,3})\s*°\s*(\d{1,2})\s*['′’]\s*(\d{1,2}(?:\.\d+)?)\s*(?:["″”]|'')\s*([NSEW])""",
        RegexOption.IGNORE_CASE,
    )
    private val link = Regex("""https?://[^\s"'<>]+""")

    fun parse(raw: String): LatLon? {
        val s = latinDigits(raw).replace("%2C", ",", true).replace("%20", " ").replace("+", " ")
        for (p in patterns) for (m in p.findAll(s)) {
            valid(m.groupValues[1].toDouble(), m.groupValues[2].toDouble())?.let { return it }
        }
        val parts = dms.findAll(s).map {
            val (d, m, sec, h) = it.destructured
            val v = d.toDouble() + m.toDouble() / 60 + sec.toDouble() / 3600
            h.uppercase() to if (h.uppercase() in "SW") -v else v
        }.toList()
        val la = parts.firstOrNull { it.first in "NS" }
        val lo = parts.firstOrNull { it.first in "EW" }
        return if (la != null && lo != null) valid(la.second, lo.second) else null
    }

    fun firstLink(s: String) = link.find(s)?.value

    /** Text in front of a link or coordinate, usually the name of the place. */
    fun nameIn(s: String): String? = s.lineSequence().map { it.substringBefore("http").trim(' ', ':', '-') }
        .firstOrNull { it.isNotEmpty() && it.length <= 60 && parse(it) == null && !it.startsWith("geo") }

    private fun valid(lat: Double, lon: Double) =
        if (abs(lat) <= 85 && abs(lon) <= 180 && (abs(lat) > 1e-6 || abs(lon) > 1e-6)) LatLon(lat, lon) else null

    private fun latinDigits(s: String) = buildString {
        for (c in s) append(
            when (c) {
                in '٠'..'٩' -> '0' + (c - '٠')
                in '۰'..'۹' -> '0' + (c - '۰')
                '٫' -> '.'
                else -> c
            }
        )
    }
}
