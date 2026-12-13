package com.mn.milk

import com.mn.milk.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class InsightsTest {
    private val today = LocalDate.parse("2026-12-13")
    private val cows = listOf(Cow(1, "گوڵ"), Cow(2, "ڕەش"))

    @Test fun pregnancyEndsWithCalving() {
        val b = listOf(Breeding(1, 1, "2026-03-01", BreedType.INSEM))
        assertEquals(LocalDate.parse("2026-03-01").plusDays(283), expectedCalving(1, b))
        assertNull(expectedCalving(1, b + Breeding(2, 1, "2026-12-01", BreedType.CALVING)))
        assertNull(expectedCalving(2, b))
    }

    @Test fun withdrawalOnlyWhileRunning() {
        val h = listOf(Health(1, 1, "2026-12-10", HealthType.SICK, "شیرە", withdrawUntil = "2026-12-15"))
        assertEquals(LocalDate.parse("2026-12-15"), withdrawUntil(1, h, today))
        assertNull(withdrawUntil(1, h, today.plusDays(3)))
    }

    @Test fun milkDropNeedsRealFall() {
        val days = (0..9).map { i ->
            val d = today.minusDays(i.toLong())
            DayRecord(d.toString(), am = mapOf(1L to if (i < 3) 5.0 else 10.0, 2L to 8.0))
        }
        assertNotNull(milkDrop(1, days, today))
        assertNull(milkDrop(2, days, today))
    }

    @Test fun alertsCoverEveryKind() {
        val h = listOf(
            Health(1, 1, "2026-12-10", HealthType.SICK, "شیرە", withdrawUntil = "2026-12-15"),
            Health(2, 2, "2026-06-14", HealthType.VACCINE, "FMD", nextDue = "2026-12-14"),
            Health(3, 2, "2026-01-01", HealthType.VACCINE, "برۆسێلا", nextDue = "2026-06-01"), // superseded below
            Health(4, 2, "2026-06-01", HealthType.VACCINE, "برۆسێلا", nextDue = "2027-06-01"),
        )
        val b = listOf(Breeding(1, 2, today.minusDays(GESTATION_DAYS - 5).toString(), BreedType.INSEM))
        val kinds = buildAlerts(today, cows, h, b, emptyList()).map { it.kind to it.cowId }
        assertTrue(AlertKind.WITHDRAW to 1L in kinds)
        assertTrue(AlertKind.SICK to 1L in kinds)
        assertTrue(AlertKind.VACCINE to 2L in kinds)
        assertTrue(AlertKind.CALVING to 2L in kinds)
        assertEquals(1, kinds.count { it.first == AlertKind.VACCINE })
    }

    @Test fun financeIncludesMedicineCosts() {
        val sales = listOf(Sale(1, "2026-12-01", "ئەحمەد", 100.0, 750.0, 50000.0), Sale(2, "2026-12-02", "کاروان", 10.0, 750.0, 7500.0))
        val exp = listOf(Expense(1, "2026-12-01", ExpenseCat.FEED, 40000.0), Expense(2, "2026-12-03", ExpenseCat.VET, 5000.0))
        val h = listOf(Health(1, 1, "2026-12-05", HealthType.SICK, "تا", cost = 10000.0))
        val f = buildFinance(sales, exp, h, 120.0)
        assertEquals(82500.0, f.income, 1e-6)
        assertEquals(57500.0, f.collected, 1e-6)
        assertEquals(25000.0, f.debt, 1e-6)
        assertEquals(15000.0, f.expenses[ExpenseCat.VET]!!, 1e-6)
        assertEquals(27500.0, f.profit, 1e-6)
        assertEquals(listOf("ئەحمەد" to 25000.0), debts(sales))
        assertEquals("82,500 د.ع", money(f.income))
    }

    @Test fun monthlyTotalsFillGaps() {
        val days = listOf(DayRecord("2026-12-01", amAll = 10.0), DayRecord("2026-10-05", pmAll = 4.0))
        val m = monthlyTotals(days, YearMonth.of(2026, 12), 3)
        assertEquals(listOf(4.0, 0.0, 10.0), m.map { it.second })
    }
}
