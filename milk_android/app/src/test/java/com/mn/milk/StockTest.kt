package com.mn.milk

import com.mn.milk.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class StockTest {
    private val today = LocalDate.parse("2026-12-13")
    private val jo = StockItem(1, "جۆ", "کیلۆ", ExpenseCat.FEED)

    private fun feedDays(q: Double, n: Int) = (0 until n).map { DayRecord(today.minusDays(it.toLong()).toString(), feed = mapOf(1L to q)) }

    @Test fun balancePriceAndDaysLeft() {
        val moves = listOf(
            StockMove(1, 1, "2026-12-01", 500.0, 250000.0),
            StockMove(2, 1, "2026-12-05", 500.0, 300000.0),
            StockMove(3, 1, "2026-12-10", -20.0, 0.0, MoveKind.ADJUST),
        )
        val st = buildStock(listOf(jo), moves, mapOf(1L to 300.0), feedDays(20.0, 7), today).single()
        assertEquals(680.0, st.balance, 1e-9)
        assertEquals(550.0, st.avgPrice, 1e-9)
        assertEquals(20.0, st.avgDaily, 1e-9)
        assertEquals(34.0, st.daysLeft!!, 1e-9)
    }

    @Test fun lowStockRaisesAlert() {
        val st = buildStock(listOf(jo), listOf(StockMove(1, 1, "2026-12-01", 50.0, 25000.0)), mapOf(1L to 20.0), feedDays(15.0, 3), today)
        val a = buildAlerts(today, emptyList(), emptyList(), emptyList(), emptyList(), st).single { it.kind == AlertKind.STOCK }
        assertTrue(a.title.contains("جۆ"))
        assertTrue(a.urgent.not() || st.single().daysLeft!! <= 1)
    }

    @Test fun emptyStockIsUrgent() {
        val st = buildStock(listOf(jo), listOf(StockMove(1, 1, "2026-12-01", 10.0, 5000.0)), mapOf(1L to 10.0), feedDays(5.0, 2), today)
        assertTrue(buildAlerts(today, emptyList(), emptyList(), emptyList(), emptyList(), st).any { it.kind == AlertKind.STOCK && it.urgent })
    }

    @Test fun stockPurchasesCountAsExpense() {
        val f = buildFinance(emptyList(), emptyList(), emptyList(), 0.0, mapOf(ExpenseCat.FEED to 250000.0))
        assertEquals(250000.0, f.totalExpense, 1e-9)
    }
}
