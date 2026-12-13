package com.mn.milk.data

import java.time.LocalDate

const val NO_COW_NAME = "بێ جیاکردنەوە"

data class CowRow(
    val cowId: Long?,
    val name: String,
    val am: Double,
    val pm: Double,
    val avg: Double,
    val percent: Double,
) {
    val total get() = am + pm
}

data class Report(
    val from: LocalDate,
    val to: LocalDate,
    val days: List<DayRecord>,
    val rows: List<CowRow>,
) {
    val am get() = days.sumOf { it.total(Session.AM) }
    val pm get() = days.sumOf { it.total(Session.PM) }
    val total get() = am + pm
    val dayCount get() = days.size
    val dailyAvg get() = if (dayCount == 0) 0.0 else total / dayCount
}

fun buildReport(from: LocalDate, to: LocalDate, all: List<DayRecord>, cows: List<Cow>): Report {
    val days = all.filter { it.date >= from.toString() && it.date <= to.toString() }.sortedBy { it.date }
    val am = HashMap<Long, Double>()
    val pm = HashMap<Long, Double>()
    for (d in days) {
        d.am.forEach { (k, v) -> am[k] = (am[k] ?: 0.0) + v }
        d.pm.forEach { (k, v) -> pm[k] = (pm[k] ?: 0.0) + v }
    }
    val grand = days.sumOf { it.total }
    val n = days.size
    val names = cows.associate { it.id to it.name }
    fun row(id: Long?, name: String, a: Double, p: Double) = CowRow(
        id, name, a, p,
        avg = if (n == 0) 0.0 else (a + p) / n,
        percent = if (grand == 0.0) 0.0 else (a + p) / grand * 100,
    )
    val rows = (am.keys + pm.keys).map { id ->
        row(id, names[id] ?: "؟", am[id] ?: 0.0, pm[id] ?: 0.0)
    }.sortedByDescending { it.total }.toMutableList()
    val bAm = days.sumOf { it.amAll }
    val bPm = days.sumOf { it.pmAll }
    if (bAm + bPm > 0) rows += row(null, NO_COW_NAME, bAm, bPm)
    return Report(from, to, days, rows)
}
