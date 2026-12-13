package com.mn.milk

import com.mn.milk.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ReproTest {
    private val today = LocalDate.parse("2026-12-13")
    private val cow = Cow(1, "گوڵ", calvings0 = 2)

    @Test fun failedAttemptsAreCountedAndLatestIsActive() {
        val b = listOf(
            Breeding(1, 1, "2026-10-01", BreedType.INSEM, result = InsemResult.FAILED),
            Breeding(2, 1, "2026-10-25", BreedType.INSEM, result = InsemResult.FAILED),
            Breeding(3, 1, "2026-11-15", BreedType.INSEM),
        )
        val st = reproStats(cow, b, today)
        assertEquals(3, st.attempts)
        assertEquals(2, st.failed)
        assertEquals(3, st.active!!.id)
        assertEquals(3, st.pregnancyNo)      // 2 earlier calvings -> third pregnancy
        assertEquals(2, st.lactation)
        assertEquals(28L, st.daysPregnant)
        assertEquals(mapOf(1L to 1, 2L to 2, 3L to 3), attemptNumbers(1, b))
        assertEquals(LocalDate.parse("2026-11-15").plusDays(GESTATION_DAYS), st.due)
    }

    @Test fun calvingStartsNewCycleAndLactation() {
        val b = listOf(
            Breeding(1, 1, "2026-01-10", BreedType.INSEM),
            Breeding(2, 1, "2026-10-20", BreedType.CALVING),
            Breeding(3, 1, "2026-12-10", BreedType.INSEM),
        )
        val st = reproStats(cow, b, today)
        assertEquals(3, st.calvings)         // 2 before the app + 1 recorded
        assertEquals(3, st.lactation)
        assertEquals(1, st.attempts)         // the January insemination belongs to the old cycle
        assertEquals(4, st.pregnancyNo)
        assertEquals(54L, st.daysInMilk)
        assertEquals(mapOf(1L to 1, 3L to 1), attemptNumbers(1, b))
    }

    @Test fun notPregnantWhenEveryAttemptFailed() {
        val b = listOf(Breeding(1, 1, "2026-11-01", BreedType.INSEM, result = InsemResult.FAILED))
        val st = reproStats(cow, b, today)
        assertNull(st.active); assertNull(st.pregnancyNo); assertNull(expectedCalving(1, b))
    }

    @Test fun pregnancyCheckAlertOnlyWhilePending() {
        val pending = listOf(Breeding(1, 1, today.minusDays(62).toString(), BreedType.INSEM))
        assertTrue(buildAlerts(today, listOf(cow), emptyList(), pending, emptyList()).any { it.kind == AlertKind.PREG_CHECK && it.urgent })
        val done = listOf(pending[0].copy(result = InsemResult.PREGNANT))
        assertTrue(buildAlerts(today, listOf(cow), emptyList(), done, emptyList()).none { it.kind == AlertKind.PREG_CHECK })
    }
}
