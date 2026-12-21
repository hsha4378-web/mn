package com.mn.milk.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

private val DAYS = mapOf(
    DayOfWeek.SATURDAY to "شەممە", DayOfWeek.SUNDAY to "یەکشەممە", DayOfWeek.MONDAY to "دووشەممە",
    DayOfWeek.TUESDAY to "سێشەممە", DayOfWeek.WEDNESDAY to "چوارشەممە", DayOfWeek.THURSDAY to "پێنجشەممە",
    DayOfWeek.FRIDAY to "هەینی",
)
private val MONTHS = listOf(
    "کانوونی دووەم", "شوبات", "ئازار", "نیسان", "ئایار", "حوزەیران",
    "تەممووز", "ئاب", "ئەیلوول", "تشرینی یەکەم", "تشرینی دووەم", "کانوونی یەکەم",
)

fun LocalDate.weekday() = DAYS.getValue(dayOfWeek)
fun LocalDate.ku() = "$dayOfMonth ${MONTHS[monthValue - 1]} $year"
fun LocalDate.kuShort() = "$dayOfMonth ${MONTHS[monthValue - 1]}"
fun YearMonth.ku() = "${MONTHS[monthValue - 1]} $year"

fun lit(v: Double): String {
    val r = Math.round(v * 10) / 10.0
    return if (r % 1.0 == 0.0) r.toLong().toString() else r.toString()
}

fun pct(v: Double) = String.format(Locale.US, "%.1f", v) + "%"

/** Value shown in an input box: empty for zero, no trailing ".0". */
fun field(v: Double?): String = if (v == null || v == 0.0) "" else lit(v)

fun money(v: Double): String = String.format(Locale.US, "%,d", Math.round(v)) + " د.ع"

fun String.toDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

/** "3 ساڵ و 2 مانگ" style age. */
fun ageText(birth: LocalDate, today: LocalDate = LocalDate.now()): String {
    val p = java.time.Period.between(birth, today)
    return when {
        p.years > 0 && p.months > 0 -> "${p.years} ساڵ و ${p.months} مانگ"
        p.years > 0 -> "${p.years} ساڵ"
        p.months > 0 -> "${p.months} مانگ"
        else -> "${p.days} ڕۆژ"
    }
}
