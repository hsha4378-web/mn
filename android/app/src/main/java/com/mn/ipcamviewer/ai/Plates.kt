package com.mn.ipcamviewer.ai

/** Picks number-plate text out of OCR lines (pure Kotlin, unit tested). */
object Plates {
    private val arabicDigits = "٠١٢٣٤٥٦٧٨٩"
    private val farsiDigits = "۰۱۲۳۴۵۶۷۸۹"
    // common plate layouts: "12345 A", "A 12345", "21 B 34567", "123-4567", plain 4..8 digits
    private val patterns = listOf(
        Regex("""\b\d{1,3}[ -]?[A-Z]{1,2}[ -]?\d{3,6}\b"""),
        Regex("""\b[A-Z]{1,3}[ -]?\d{3,7}\b"""),
        Regex("""\b\d{3,7}[ -]?[A-Z]{1,3}\b"""),
        Regex("""\b\d{2,4}[ -]\d{3,5}\b"""),
        Regex("""\b\d{4,8}\b"""),
    )

    fun normalize(s: String): String {
        val sb = StringBuilder()
        for (ch in s.uppercase()) {
            val a = arabicDigits.indexOf(ch)
            val f = farsiDigits.indexOf(ch)
            sb.append(
                when {
                    a >= 0 -> '0' + a
                    f >= 0 -> '0' + f
                    ch.isLetterOrDigit() && ch.code < 128 -> ch
                    ch == '-' -> '-'
                    else -> ' '
                },
            )
        }
        return sb.toString().replace(Regex(" +"), " ").trim()
    }

    /** Best plate candidate among OCR lines, formatted with single spaces, or null. */
    fun best(lines: List<String>): String? {
        val cands = mutableListOf<String>()
        val norm = lines.map { normalize(it) }.filter { it.isNotEmpty() }
        // also try neighbouring lines together (two-row plates)
        val tries = norm + norm.zipWithNext { a, b -> "$a $b" }
        for (t in tries) for (p in patterns) p.findAll(t).forEach { cands += it.value.replace('-', ' ').trim() }
        return cands.distinct()
            .filter { c -> c.count { it.isDigit() } >= 3 && c.replace(" ", "").length in 4..10 }
            .maxWithOrNull(compareBy<String>({ score(it) }, { it.length }))
    }

    private fun score(c: String): Int {
        val digits = c.count { it.isDigit() }
        val letters = c.count { it.isLetter() }
        // digits + a letter or two is the most plate-like; long letter runs are words, not plates
        return digits * 2 + (if (letters in 1..2) 3 else 0) - (if (letters > 3) 6 else 0)
    }

    /** "12 A 345" and "12A345" are the same plate */
    fun key(plate: String) = plate.replace(" ", "")
}
