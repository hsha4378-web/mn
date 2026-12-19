package com.fawj3.cardreader.core

import java.time.LocalDate

/** Result of reading the three TD1 MRZ lines on the back of an Iraqi national ID card. */
data class Mrz(
    val nid: String? = null,
    val docNo: String? = null,
    val birth: String? = null,
    val sex: String? = null,          // "M" | "F"
    val expiry: String? = null,
    val name: String? = null,         // Latin first name from line 3
    val okDoc: Boolean = false,
    val okBirth: Boolean = false,
    val okExpiry: Boolean = false,
    val repaired: Boolean = false,    // a single-char OCR swap was needed to pass a checksum
    val lines: List<String> = emptyList(),
)

object MrzParser {
    private val WEIGHTS = intArrayOf(7, 3, 1)

    private fun value(c: Char): Int = when {
        c.isDigit() -> c - '0'
        c == '<' -> 0
        c in 'A'..'Z' -> c - 'A' + 10
        else -> 0
    }

    /** ICAO 9303 check digit (weights 7-3-1). */
    fun check(s: String): Int {
        var sum = 0
        s.forEachIndexed { i, c -> sum += value(c) * WEIGHTS[i % 3] }
        return sum % 10
    }

    private val TO_DIGIT = mapOf('O' to '0', 'Q' to '0', 'D' to '0', 'U' to '0', 'I' to '1', 'L' to '1',
        'Z' to '2', 'S' to '5', 'B' to '8', 'G' to '6', 'T' to '7', 'A' to '4')

    fun fixDigits(s: String): String = String(CharArray(s.length) { TO_DIGIT[s[it]] ?: s[it] })

    private val ALTS = mapOf('0' to "OD", 'O' to "0", '1' to "I7", 'I' to "1", '5' to "S6", 'S' to "5",
        '8' to "B36", 'B' to "8", '2' to "Z", 'Z' to "2", '6' to "G85", 'G' to "6", '7' to "T1", '3' to "8", '4' to "A")

    /**
     * Returns [s] if its check digit already matches, otherwise tries single-character OCR
     * substitutions (O↔0, I↔1, S↔5, B↔8, Z↔2, G↔6 …) and returns the first one that passes.
     * Only digit-valued results are accepted for date fields ([digitsOnly]).
     */
    fun repair(s: String, check: Int, digitsOnly: Boolean = false): String? {
        if (check !in 0..9) return null
        if ((!digitsOnly || s.all { it.isDigit() }) && check(s) == check) return s
        for (i in s.indices) {
            val alts = ALTS[s[i]] ?: continue
            for (a in alts) {
                val t = s.substring(0, i) + a + s.substring(i + 1)
                if (digitsOnly && !t.all { it.isDigit() }) continue
                if (check(t) == check) return t
            }
        }
        return null
    }

    private fun clean(line: String): String =
        line.uppercase().replace('«', '<').replace('‹', '<').replace(" ", "")
            .replace(Regex("[^A-Z0-9<]"), "")

    private val L1_RX = Regex("^[I1][D0O][I1]R[Q0O]")

    fun looksLikeL2(l: String): Boolean = l.length >= 14 && Regex("\\d{6,7}[MF<]\\d{7}").containsMatchIn(fixDigits(l))

    /** Position of the sex letter (M/F/<) in MRZ line 2: the one with 7 digit-like chars on both sides, checksums preferred. */
    fun sexIndex(l2: String): Int {
        var best = 7; var bestScore = -1
        for (i in 6 until l2.length - 6) {
            if (l2[i] !in "MF<") continue
            val b = fixDigits(l2.substring(maxOf(0, i - 7), i)); val e = fixDigits(l2.substring(i + 1, minOf(l2.length, i + 8)))
            if (!Regex("^\\d{6,7}$").matches(b) || !Regex("^\\d{6,7}$").matches(e)) continue
            var score = 1
            if (l2[i] != '<') score += 1
            if (b.length == 7 && check(b.take(6)) == b[6] - '0') score += 2
            if (e.length == 7 && check(e.take(6)) == e[6] - '0') score += 2
            if (i == 7) score += 1
            if (score > bestScore) { bestScore = score; best = i }
        }
        return best
    }

    /** Birth: `YY <= current YY` → 20YY else 19YY.  Expiry: always 20YY. */
    fun birthYear(yy: Int, now: LocalDate = LocalDate.now()): Int =
        if (yy <= now.year % 100) 2000 + yy else 1900 + yy

    private fun date6(s: String, birth: Boolean): String? {
        if (!Regex("^\\d{6}$").matches(s)) return null
        val yy = s.substring(0, 2).toInt(); val m = s.substring(2, 4).toInt(); val d = s.substring(4, 6).toInt()
        val y = if (birth) birthYear(yy) else 2000 + yy
        return if (Dates.valid(y, m, d)) Dates.iso(y, m, d) else null
    }

    /** Parse free OCR text (any number of lines). Returns null when no MRZ is recognised. */
    fun parse(text: String): Mrz? {
        val lines = text.split('\n').map(::clean).filter { it.length >= 18 }
        var l1: String? = null; var l2: String? = null; var l3: String? = null
        for (i in lines.indices) {
            val l = lines[i]
            if (L1_RX.containsMatchIn(l) || l.take(8).contains("IRQ") && !looksLikeL2(l)) {
                l1 = l; l2 = lines.getOrNull(i + 1); l3 = lines.getOrNull(i + 2); break
            }
        }
        if (l1 == null) {
            for (i in lines.indices) {
                if (looksLikeL2(lines[i])) {
                    l2 = lines[i]; l3 = lines.getOrNull(i + 1); l1 = lines.getOrNull(i - 1); break
                }
            }
        }
        if (l1 == null && l2 == null) return null
        var nid: String? = null; var docNo: String? = null; var okDoc = false
        var birth: String? = null; var expiry: String? = null; var sex: String? = null
        var okB = false; var okE = false; var repaired = false; var name: String? = null

        if (l1 != null) {
            val k = l1.indexOf("RQ")
            var s = if (k in 1..4) l1.substring(k + 2) else l1.drop(5)
            // s = docno(9) + check(1) + nid(12) + "<<<"
            docNo = s.take(9)
            val chk = s.getOrNull(9)?.let { fixDigits(it.toString()) }?.toIntOrNull() ?: -1
            val fixedDoc = repair(docNo, chk)
            okDoc = fixedDoc != null
            if (fixedDoc != null) docNo = fixedDoc
            val tail = s.drop(10).replace(Regex("<.*$"), "")
            val cand = fixDigits(if (tail.length >= 12) tail.take(12) else tail)
            nid = if (Regex("^\\d{12}$").matches(cand)) cand else {
                val t2 = fixDigits(s.replace(Regex("<.*$"), "")).takeLast(12)
                if (Regex("^\\d{12}$").matches(t2)) t2 else null
            }
        }
        if (l2 != null) {
            // Anchor on the sex letter instead of fixed offsets: OCR often drops or adds a
            // character at the start of the line, which used to shift expiry into birth.
            val i = sexIndex(l2)
            val b = fixDigits(l2.substring(maxOf(0, i - 7), i)); val sx = l2.getOrNull(i)
            val e = fixDigits(l2.substring(minOf(l2.length, i + 1), minOf(l2.length, i + 8)))
            val b6 = if (b.length == 7) repair(b.take(6), b[6].digitToIntOrNull() ?: -1, true) else null
            val e6 = if (e.length == 7) repair(e.take(6), e[6].digitToIntOrNull() ?: -1, true) else null
            okB = b6 != null; okE = e6 != null
            repaired = (b6 != null && b6 != b.take(6)) || (e6 != null && e6 != e.take(6))
            birth = date6(b6 ?: b.take(6), true)
            expiry = date6(e6 ?: e.take(6), false)
            sex = when (sx) { 'M' -> "M"; 'F' -> "F"; else -> null }
            // sanity: a birth date cannot be after the expiry date or in the future
            val today = LocalDate.now().toString()
            if (birth != null && expiry != null && birth > expiry) {
                val bAsExp = date6((b6 ?: b.take(6)), false); val eAsBirth = date6((e6 ?: e.take(6)), true)
                if (eAsBirth != null && bAsExp != null && eAsBirth <= today) { birth = eAsBirth; expiry = bAsExp; val t = okB; okB = okE; okE = t }
            }
            if (birth != null && birth > today) { birth = null; okB = false }
        }
        if (l3 != null) name = nameFromLine3(l3)
        return Mrz(nid, docNo, birth, sex, expiry, name, okDoc, okB, okE, repaired, listOfNotNull(l1, l2, l3))
    }

    /**
     * Line 3 is `SURNAME<<GIVEN<<<…`. Iraqi cards usually leave the surname empty
     * (`<<KARZAN<<<`) – then the first name is after the leading `<<`. OCR often reads
     * the filler `<` as K / L / C, so runs of those are treated as filler too.
     */
    fun nameFromLine3(l3: String): String {
        var s = l3.replace(Regex("^[KLC]{1,2}<+"), "<<")
        s = s.replace(Regex("<+$"), "")
        val given = if (s.contains("<<")) {
            val parts = s.split(Regex("<<+"))
            if (parts[0].isEmpty()) parts.drop(1).firstOrNull { it.isNotEmpty() } ?: ""
            else parts.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: parts[0]
        } else s.trimStart('<')
        return given.split('<').first()
            .replace(Regex("[KLC]{3,}$"), "")
            .replace(Regex("[^A-Z]"), "")
    }
}
