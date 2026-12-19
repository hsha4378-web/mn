package com.fawj3.cardreader.core

import java.time.LocalDate
import java.time.format.DateTimeParseException

/** All dates inside the app are ISO strings `YYYY-MM-DD` (empty string = unknown). */
object Dates {
    fun iso(y: Int, m: Int, d: Int): String = "%04d-%02d-%02d".format(y, m, d)

    fun parse(s: String?): LocalDate? = try {
        if (s.isNullOrBlank()) null else LocalDate.parse(s)
    } catch (_: DateTimeParseException) { null }

    fun valid(y: Int, m: Int, d: Int): Boolean = try {
        LocalDate.of(y, m, d); true
    } catch (_: Exception) { false }

    /** Adds years; 29 Feb becomes 28 Feb in a non-leap year (same as the prototype). */
    fun addYears(s: String, n: Int): String = parse(s)?.plusYears(n.toLong())?.toString() ?: ""
    fun addDays(s: String, n: Int): String = parse(s)?.plusDays(n.toLong())?.toString() ?: ""

    fun ageOn(birth: String, on: LocalDate = LocalDate.now()): Int? {
        val b = parse(birth) ?: return null
        var a = on.year - b.year
        if (on.dayOfYear < b.withYear(on.year).dayOfYear) a--
        return a
    }

    /** "2008-03-07" -> Triple("07","03","2008") */
    fun dmy(s: String?): Triple<String, String, String> {
        val d = parse(s) ?: return Triple("", "", "")
        return Triple("%02d".format(d.dayOfMonth), "%02d".format(d.monthValue), "%04d".format(d.year))
    }

    /** Expected expiry from an issue date: adults 10 years, children 6 years, minus one day. */
    fun expiryFrom(issue: String, years: Int): String = addDays(addYears(issue, years), -1)
    fun issueFrom(expiry: String, years: Int): String = addDays(addYears(expiry, -years), 1)
    /** Children's cards are capped at age 12: expiry = birth + 12y − 1 day. */
    fun age12Cap(birth: String): String = addDays(addYears(birth, 12), -1)
}
