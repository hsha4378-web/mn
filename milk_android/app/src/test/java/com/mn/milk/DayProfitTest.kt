package com.mn.milk

import com.mn.milk.data.*
import org.junit.Assert.*
import org.junit.Test

class DayProfitTest {
    private val jo = StockItem(1, "جۆ", "کیلۆ")
    private val stock = listOf(StockInfo(jo, bought = 100.0, spent = 100000.0, adjust = 0.0, used = 0.0, avgDaily = 0.0)) // 1000 per kg

    @Test fun twentyLitresFourThousandOfFeed() {
        val d = dayProfit("2026-12-13", 20.0, mapOf(1L to 4.0), stock, emptyList(), emptyList(), emptyList(), 750.0)
        assertEquals(4000.0, d.cost, 1e-9)
        assertEquals(15000.0, d.income, 1e-9)
        assertEquals(11000.0, d.profit, 1e-9)
    }

    @Test fun medicineAndOtherCostsOfTheDayCount_cowPurchaseDoesNot() {
        val exp = listOf(
            Expense(1, "2026-12-13", ExpenseCat.LABOR, 3000.0),
            Expense(2, "2026-12-13", ExpenseCat.COW, 900000.0),
            Expense(3, "2026-12-12", ExpenseCat.LABOR, 5000.0),
        )
        val h = listOf(Health(1, 1, "2026-12-13", HealthType.SICK, "تا", cost = 2000.0))
        val d = dayProfit("2026-12-13", 10.0, mapOf(1L to 2.0), stock, exp, h, emptyList(), 500.0)
        assertEquals(2000.0 + 2000.0 + 3000.0, d.cost, 1e-9)
        assertEquals(-2000.0, d.profit, 1e-9)
    }

    @Test fun soldTodayAndPriceFallback() {
        val sales = listOf(Sale(1, "2026-12-13", "ئەحمەد", 8.0, 800.0, 0.0), Sale(2, "2026-12-01", "کاروان", 5.0, 700.0, 0.0))
        val d = dayProfit("2026-12-13", 20.0, emptyMap(), stock, emptyList(), emptyList(), sales, 0.0)
        assertEquals(8.0, d.soldLiters, 1e-9)
        assertEquals(6400.0, d.soldAmount, 1e-9)
        assertEquals(800.0, defaultMilkPrice(0.0, sales), 1e-9)
        assertEquals(650.0, defaultMilkPrice(650.0, sales), 1e-9)
    }

    @Test fun unknownFeedPriceIsFlagged() {
        val st = listOf(StockInfo(jo, 0.0, 0.0, 0.0, 0.0, 0.0))
        assertTrue(dayProfit("2026-12-13", 1.0, mapOf(1L to 3.0), st, emptyList(), emptyList(), emptyList(), 100.0).missingFeedPrice)
    }
}
