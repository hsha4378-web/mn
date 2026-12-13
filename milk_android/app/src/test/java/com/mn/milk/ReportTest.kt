package com.mn.milk

import com.mn.milk.data.*
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ReportTest {
    private val cows = listOf(Cow(1, "گوڵ", true), Cow(2, "ڕەش", true))

    @Test fun parsesKurdishDigits() {
        assertEquals(5.5, parseLiters("٥٫٥"), 1e-9)
        assertEquals(5.5, parseLiters("5,5"), 1e-9)
        assertEquals(0.0, parseLiters("abc"), 1e-9)
        assertEquals(0.0, parseLiters("-3"), 1e-9)
    }

    @Test fun perCowTotalsAveragesAndPercent() {
        val days = listOf(
            DayRecord("2026-12-01", am = mapOf(1L to 6.0, 2L to 4.0), pm = mapOf(1L to 4.0, 2L to 2.0)),
            DayRecord("2026-12-02", am = mapOf(1L to 5.0), pmAll = 3.0),
            DayRecord("2026-11-30", am = mapOf(1L to 100.0)), // outside range
        )
        val r = buildReport(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-02"), days, cows)
        assertEquals(2, r.dayCount)
        assertEquals(15.0, r.am, 1e-9)
        assertEquals(9.0, r.pm, 1e-9)
        val gul = r.rows.first { it.cowId == 1L }
        assertEquals(15.0, gul.total, 1e-9)
        assertEquals(7.5, gul.avg, 1e-9)
        assertEquals(62.5, gul.percent, 1e-9)
        val bulk = r.rows.first { it.cowId == null }
        assertEquals(3.0, bulk.total, 1e-9)
        assertEquals(100.0, r.rows.sumOf { it.percent }, 1e-9)
        assertEquals(1L, r.rows.first().cowId)
    }
}
