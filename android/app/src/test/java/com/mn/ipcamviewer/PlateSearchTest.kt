package com.mn.ipcamviewer

import com.mn.ipcamviewer.ai.AiEvent
import com.mn.ipcamviewer.ai.Kind
import com.mn.ipcamviewer.ai.PlateReport
import com.mn.ipcamviewer.ai.PlateSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlateSearchTest {
    @Test fun exactAndPartial() {
        assertTrue(PlateSearch.matches("22 A 12345", "12345"))
        assertTrue(PlateSearch.matches("22 A 12345", "22a123"))
        assertTrue(PlateSearch.matches("22 A 12345", "٢٢ A ١٢٣٤٥"))
    }

    @Test fun lookAlikeCharacters() {
        assertTrue(PlateSearch.matches("22 B 10050", "22 8 1OO5O"))
        assertTrue(PlateSearch.matches("S 4521", "54521"))
    }

    @Test fun oneMistakeOnlyForLongQueries() {
        assertTrue(PlateSearch.matches("22 A 12345", "12346"))   // one wrong digit
        assertFalse(PlateSearch.matches("22 A 12345", "1246"))   // short query, wrong digit
        assertFalse(PlateSearch.matches("22 A 12345", "98765"))
        assertFalse(PlateSearch.matches("", "123"))
    }

    @Test fun distance() {
        assertEquals(0, PlateSearch.distance("abc", "abc"))
        assertEquals(1, PlateSearch.distance("abc", "abd"))
        assertEquals(1, PlateSearch.distance("abc", "ab"))
        assertEquals(3, PlateSearch.distance("", "abc"))
    }

    @Test fun report() {
        val day = 24 * 3600_000L
        val t0 = 1_700_000_000_000L
        val ev = listOf(
            AiEvent(time = t0, cameraName = "Gate", kind = Kind.VEHICLE, plate = "22 A 12345"),
            AiEvent(time = t0 + day, cameraName = "Gate", kind = Kind.VEHICLE, plate = "22A12345"),
            AiEvent(time = t0 + 3 * day, cameraName = "Street", kind = Kind.VEHICLE, plate = "22 A 1234S"),
            AiEvent(time = t0, cameraName = "Gate", kind = Kind.VEHICLE, plate = "99 B 11111"),
        )
        val r = PlateReport.of("22 A 12345", ev)!!
        assertEquals(3, r.times)
        assertEquals(3, r.days)
        assertEquals(t0, r.first)
        assertEquals(t0 + 3 * day, r.last)
        assertEquals(listOf("Gate" to 2, "Street" to 1), r.cameras)
        assertNull(PlateReport.of("11 C 00000", ev))
    }
}
