package com.mn.milk.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class AlertKind { WITHDRAW, SICK, VACCINE, CALVING, MILK_DROP, STOCK }

data class Alert(val kind: AlertKind, val cowId: Long?, val title: String, val detail: String, val urgent: Boolean)

/** Expected calving date if the last insemination came after the last calving. */
fun expectedCalving(cowId: Long, breeding: List<Breeding>): LocalDate? {
    val mine = breeding.filter { it.cowId == cowId }.sortedBy { it.date }
    val insem = mine.lastOrNull { it.type == BreedType.INSEM } ?: return null
    val after = mine.any { it.date > insem.date && it.type == BreedType.CALVING }
    return if (after) null else insem.date.toDateOrNull()?.plusDays(GESTATION_DAYS)
}

/** Last day the cow's milk must not be sold, if a medicine withdrawal is still running. */
fun withdrawUntil(cowId: Long, health: List<Health>, today: LocalDate): LocalDate? =
    health.filter { it.cowId == cowId }.mapNotNull { it.withdrawUntil.toDateOrNull() }
        .filter { it >= today }.maxOrNull()

fun isSick(cowId: Long, health: List<Health>) = health.any { it.cowId == cowId && it.type == HealthType.SICK && !it.healed }

/** (average of last 3 days, average of the 7 days before) when the cow's milk fell by a quarter or more. */
fun milkDrop(cowId: Long, days: List<DayRecord>, today: LocalDate): Pair<Double, Double>? {
    val r1 = today.minusDays(2).toString()
    val b0 = today.minusDays(9).toString()
    val recent = days.filter { it.date >= r1 && it.date <= today.toString() }.mapNotNull { it.cow(cowId) }
    val base = days.filter { it.date >= b0 && it.date < r1 }.mapNotNull { it.cow(cowId) }
    if (recent.isEmpty() || base.size < 3) return null
    val ra = recent.average()
    val ba = base.average()
    return if (ba >= 2 && ra < ba * 0.75) ra to ba else null
}

fun buildAlerts(today: LocalDate, cows: List<Cow>, health: List<Health>, breeding: List<Breeding>, days: List<DayRecord>, stock: List<StockInfo> = emptyList()): List<Alert> {
    val out = ArrayList<Alert>()
    val names = cows.associate { it.id to it.name }
    for (c in cows.filter { it.active }) {
        withdrawUntil(c.id, health, today)?.let {
            out += Alert(AlertKind.WITHDRAW, c.id, "شیری ${c.name} مەفرۆشە", "ماوەی دەرمان تا ${it.kuShort()}", true)
        }
        health.filter { it.cowId == c.id && it.type == HealthType.SICK && !it.healed }.forEach {
            out += Alert(AlertKind.SICK, c.id, "${c.name} نەخۆشە", "${it.title} · لە ${it.date.toDateOrNull()?.kuShort() ?: it.date}", false)
        }
        expectedCalving(c.id, breeding)?.let { d ->
            val left = ChronoUnit.DAYS.between(today, d)
            if (left in -14..14) out += Alert(
                AlertKind.CALVING, c.id, "زانی ${c.name} نزیکە",
                if (left >= 0) "${d.kuShort()} · $left ڕۆژی ماوە" else "${-left} ڕۆژ دواکەوتووە", left <= 3,
            )
        }
        milkDrop(c.id, days, today)?.let { (r, b) ->
            out += Alert(AlertKind.MILK_DROP, c.id, "شیری ${c.name} کەم بووەتەوە", "لە ${lit(b)} بۆ ${lit(r)} لیتر لە ڕۆژێکدا", false)
        }
    }
    // the newest record of each vaccine/check decides when it is due next
    health.filter { it.nextDue.isNotBlank() }.groupBy { it.cowId to it.title.trim() }.values.forEach { g ->
        val last = g.maxBy { it.date }
        val due = last.nextDue.toDateOrNull() ?: return@forEach
        val left = ChronoUnit.DAYS.between(today, due)
        if (left in -60..7 && cows.any { it.id == last.cowId && it.active }) out += Alert(
            AlertKind.VACCINE, last.cowId, "${last.title} بۆ ${names[last.cowId] ?: "؟"}",
            if (left >= 0) "${due.kuShort()} · $left ڕۆژی ماوە" else "${-left} ڕۆژ دواکەوتووە", left <= 1,
        )
    }
    for (st in stock) {
        val left = st.daysLeft
        if (st.used > 0 && st.balance <= 0.0001) out += Alert(AlertKind.STOCK, null, "${st.item.name} لە کۆگا تەواو بووە", "کڕینی نوێ پێویستە", true)
        else if (left != null && left <= 3) out += Alert(
            AlertKind.STOCK, null, "${st.item.name} کەم ماوە",
            "${lit(st.balance)} ${st.item.unit} · نزیکەی ${Math.max(1, Math.ceil(left).toInt())} ڕۆژی ماوە", left <= 1,
        )
    }
    return out.sortedByDescending { it.urgent }
}

data class StockInfo(
    val item: StockItem,
    val bought: Double,
    val spent: Double,
    val adjust: Double,
    val used: Double,
    val avgDaily: Double,
) {
    val balance get() = bought + adjust - used
    val avgPrice get() = if (bought > 0) spent / bought else 0.0
    val daysLeft: Double? get() = if (avgDaily > 0) balance / avgDaily else null
    val value get() = balance.coerceAtLeast(0.0) * avgPrice
}

/** [recent] are the last days of records, used to estimate daily consumption. */
fun buildStock(items: List<StockItem>, moves: List<StockMove>, feedTotals: Map<Long, Double>, recent: List<DayRecord>, today: LocalDate): List<StockInfo> {
    val from = today.minusDays(13).toString()
    return items.map { it0 ->
        val m = moves.filter { it.itemId == it0.id }
        val buys = m.filter { it.kind == MoveKind.BUY }
        val perDay = recent.filter { it.date >= from }.mapNotNull { it.feed[it0.id] }.filter { it > 0 }
        StockInfo(
            it0, buys.sumOf { it.qty }, buys.sumOf { it.cost },
            m.filter { it.kind == MoveKind.ADJUST }.sumOf { it.qty },
            feedTotals[it0.id] ?: 0.0, if (perDay.isEmpty()) 0.0 else perDay.average(),
        )
    }
}

data class FinanceSummary(
    val income: Double,
    val collected: Double,
    val expenses: Map<ExpenseCat, Double>,
    val liters: Double,
    val soldLiters: Double,
) {
    val totalExpense get() = expenses.values.sum()
    val profit get() = income - totalExpense
    val debt get() = (income - collected).coerceAtLeast(0.0)
    val costPerLiter get() = if (liters > 0) totalExpense / liters else 0.0
}

/** Medicine costs entered in health records count as the "دەرمان و دکتۆر" expense. */
fun buildFinance(sales: List<Sale>, expenses: List<Expense>, health: List<Health>, liters: Double, stockCosts: Map<ExpenseCat, Double> = emptyMap()): FinanceSummary {
    val byCat = LinkedHashMap<ExpenseCat, Double>()
    expenses.forEach { byCat[it.cat] = (byCat[it.cat] ?: 0.0) + it.amount }
    stockCosts.forEach { (k, v) -> byCat[k] = (byCat[k] ?: 0.0) + v }
    val vet = health.sumOf { it.cost }
    if (vet > 0) byCat[ExpenseCat.VET] = (byCat[ExpenseCat.VET] ?: 0.0) + vet
    return FinanceSummary(
        sales.sumOf { it.amount }, sales.sumOf { minOf(it.paid, it.amount) },
        byCat.entries.sortedByDescending { it.value }.associate { it.key to it.value },
        liters, sales.sumOf { it.liters },
    )
}

/** Unpaid amount per buyer across all sales. */
fun debts(sales: List<Sale>): List<Pair<String, Double>> =
    sales.groupBy { it.buyer.trim() }.map { (b, l) -> b to l.sumOf { it.debt } }
        .filter { it.second > 0.5 }.sortedByDescending { it.second }

fun monthlyTotals(days: List<DayRecord>, last: YearMonth, count: Int = 12): List<Pair<YearMonth, Double>> {
    val sums = HashMap<String, Double>()
    days.forEach { val k = it.date.take(7); sums[k] = (sums[k] ?: 0.0) + it.total }
    return (count - 1 downTo 0).map { last.minusMonths(it.toLong()) }.map { it to (sums[it.toString()] ?: 0.0) }
}
