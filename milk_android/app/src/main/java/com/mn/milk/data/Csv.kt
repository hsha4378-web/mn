package com.mn.milk.data

import java.util.Locale

object Csv {
    private fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    private fun n(v: Double) = if (v == 0.0) "0" else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

    /** Excel-friendly CSV: summary, per-cow table, then one line per day with a column per cow. */
    fun report(r: Report, cows: List<Cow>): String {
        val sb = StringBuilder("﻿")
        fun line(vararg c: String) = sb.append(c.joinToString(",")).append("\r\n")
        line(q("ماوە"), r.from.toString(), r.to.toString())
        line(q("ژمارەی ڕۆژ"), r.dayCount.toString())
        line(q("بەیانی"), n(r.am)); line(q("ئێوارە"), n(r.pm)); line(q("کۆی گشتی"), n(r.total))
        line()
        line(q("مانگا"), q("بەیانی"), q("ئێوارە"), q("کۆ (لیتر)"), q("تێکڕای ڕۆژانە"), q("سەدی"))
        for (x in r.rows) line(q(x.name), n(x.am), n(x.pm), n(x.total), n(x.avg), n(x.percent))
        line()
        val ids = r.rows.mapNotNull { it.cowId }
        val names = cows.associate { it.id to it.name }
        line(q("بەروار"), q("بەیانی"), q("ئێوارە"), q("کۆ"), *ids.map { q(names[it] ?: "؟") }.toTypedArray(), q("تێبینی"))
        for (d in r.days) line(
            d.date, n(d.total(Session.AM)), n(d.total(Session.PM)), n(d.total),
            *ids.map { n((d.am[it] ?: 0.0) + (d.pm[it] ?: 0.0)) }.toTypedArray(), q(d.note),
        )
        return sb.toString()
    }
}

object FinanceCsv {
    private fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    private fun n(v: Double) = Math.round(v).toString()

    fun build(
        from: String, to: String, sales: List<Sale>, expenses: List<Expense>, health: List<Health>, cows: List<Cow>, liters: Double,
        items: List<StockItem> = emptyList(), moves: List<StockMove> = emptyList(),
    ): String {
        val byItem = items.associateBy { it.id }
        val buys = moves.filter { it.kind == MoveKind.BUY && byItem.containsKey(it.itemId) }
        val stockCosts = buys.groupBy { byItem.getValue(it.itemId).cat }.mapValues { e -> e.value.sumOf { it.cost } }
        val f = buildFinance(sales, expenses, health, liters, stockCosts)
        val names = cows.associate { it.id to it.name }
        val sb = StringBuilder("﻿")
        fun line(vararg c: String) = sb.append(c.joinToString(",")).append("\r\n")
        line(q("ماوە"), from, to)
        line(q("داهات"), n(f.income)); line(q("وەرگیراو"), n(f.collected)); line(q("قەرز"), n(f.debt))
        line(q("خەرجی"), n(f.totalExpense)); line(q("قازانج"), n(f.profit))
        line(q("شیری بەرهەمهاتوو (لیتر)"), lit(f.liters)); line(q("تێچووی هەر لیترێک"), n(f.costPerLiter))
        line()
        line(q("جۆری خەرجی"), q("بڕ"))
        f.expenses.forEach { (k, v) -> line(q(k.label), n(v)) }
        line()
        line(q("خەرجییەکان")); line(q("بەروار"), q("جۆر"), q("بڕی پارە"), q("ژمارە"), q("یەکە"), q("تێبینی"))
        expenses.sortedBy { it.date }.forEach { line(it.date, q(it.cat.label), n(it.amount), lit(it.qty), q(it.unit), q(it.note)) }
        line()
        line(q("کڕینی کۆگا")); line(q("بەروار"), q("کاڵا"), q("بڕ"), q("یەکە"), q("کۆی نرخ"), q("نرخی یەکە"))
        buys.sortedBy { it.date }.forEach { m ->
            val i = byItem.getValue(m.itemId)
            line(m.date, q(i.name), lit(m.qty), q(i.unit), n(m.cost), n(if (m.qty > 0) m.cost / m.qty else 0.0))
        }
        line()
        line(q("دەرمان و نەخۆشی")); line(q("بەروار"), q("مانگا"), q("جۆر"), q("ناونیشان"), q("دەرمان"), q("تێچوو"))
        health.sortedBy { it.date }.forEach { line(it.date, q(names[it.cowId] ?: "؟"), q(it.type.label), q(it.title), q(it.medicine), n(it.cost)) }
        line()
        line(q("فرۆشتنی شیر")); line(q("بەروار"), q("کڕیار"), q("لیتر"), q("نرخ"), q("کۆ"), q("دراو"), q("قەرز"), q("تێبینی"))
        sales.sortedBy { it.date }.forEach { line(it.date, q(it.buyer), lit(it.liters), n(it.price), n(it.amount), n(it.paid), n(it.debt), q(it.note)) }
        return sb.toString()
    }
}
