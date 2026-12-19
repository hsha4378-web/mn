package com.fawj3.cardreader.core

/**
 * Arabic / Kurdish Sorani script → MRZ Latin, following the spellings seen on real Iraqi cards
 * (خ→X, ح→H or XH, ش→SH, ژ→ZH, و→W, ی→Y, short vowels not written …), plus a tolerant
 * distance that treats the usual alternatives (H/A, W/O, Y/I, X/H) as near-equal.
 */
object Translit {
    private val MAP: Map<Char, String> = mapOf(
        'ا' to "A", 'أ' to "A", 'إ' to "A", 'آ' to "A", 'ء' to "", 'ئ' to "",
        'ب' to "B", 'پ' to "P", 'ت' to "T", 'ث' to "S", 'ج' to "J", 'چ' to "CH",
        'ح' to "H", 'خ' to "X", 'د' to "D", 'ذ' to "Z", 'ر' to "R", 'ڕ' to "R",
        'ز' to "Z", 'ژ' to "ZH", 'س' to "S", 'ش' to "SH", 'ص' to "S", 'ض' to "D",
        'ط' to "T", 'ظ' to "Z", 'ع' to "", 'غ' to "GH", 'ف' to "F", 'ڤ' to "V",
        'ق' to "Q", 'ک' to "K", 'ك' to "K", 'گ' to "G", 'ل' to "L", 'ڵ' to "L",
        'م' to "M", 'ن' to "N", 'ه' to "H", 'ە' to "H", 'ة' to "H", 'و' to "W",
        'ۆ' to "O", 'ی' to "Y", 'ي' to "Y", 'ى' to "Y", 'ێ' to "Y",
    )

    fun toLatin(arabic: String): String {
        val s = CardText.cleanName(arabic)
        val sb = StringBuilder()
        for (c in s) {
            if (c == ' ') { sb.append(' '); continue }
            sb.append(MAP[c] ?: "")
        }
        return sb.toString().trim()
    }

    /**
     * MRZ spelling on Iraqi cards adds marker letters: X before a long vowel or ح (MXHMD, DXYADAR,
     * MXYARVAN, XSHADXOVST), KH for ک (KHXYAWAN), OV for ۆ. They are dropped here so both sides
     * compare letter by letter.
     */
    fun norm(s: String) = s.uppercase()
        .replace(Regex("[^A-Z]"), "")
        .replace("KH", "K")
        .replace("X", "")
        .replace(Regex("OV(?![AEIOUY])"), "O")
        .replace('O', 'W').replace('I', 'Y').replace('E', 'A').replace('Q', 'K')

    /** Consonant skeleton: vowels and vowel-like letters (A H W Y) removed. */
    fun skeleton(latin: String) = norm(latin).filter { it !in "AHWY" }

    private val SOFT = setOf('A', 'H', 'W', 'Y')
    private val NEAR = setOf("AH", "HA", "WY", "YW", "AY", "YA", "AW", "WA", "KG", "GK", "SZ", "ZS", "TD", "DT",
        "RZ", "ZR", "WV", "VW", "FV", "VF", "BT", "TB", "BN", "NB", "TN", "NT", "JH", "HJ", "DZ", "ZD")

    /** Weighted edit distance: soft letters (vowel-like) cost 0.5 to insert/delete, near pairs 0.4. */
    fun distance(a0: String, b0: String): Double {
        val a = norm(a0); val b = norm(b0)
        val d = Array(a.length + 1) { DoubleArray(b.length + 1) }
        for (i in 1..a.length) d[i][0] = d[i - 1][0] + if (a[i - 1] in SOFT) 0.5 else 1.0
        for (j in 1..b.length) d[0][j] = d[0][j - 1] + if (b[j - 1] in SOFT) 0.5 else 1.0
        for (i in 1..a.length) for (j in 1..b.length) {
            val ca = a[i - 1]; val cb = b[j - 1]
            val sub = when { ca == cb -> 0.0; "$ca$cb" in NEAR -> 0.4; else -> 1.0 }
            d[i][j] = minOf(
                d[i - 1][j - 1] + sub,
                d[i - 1][j] + if (ca in SOFT) 0.5 else 1.0,
                d[i][j - 1] + if (cb in SOFT) 0.5 else 1.0,
            )
        }
        return d[a.length][b.length]
    }

    /** 0 = identical … 1 = unrelated. */
    fun mismatch(arabicName: String, mrzName: String): Double {
        val lat = toLatin(arabicName.trim().split(' ').firstOrNull().orEmpty())
        val n = maxOf(norm(lat).length, norm(mrzName).length)
        if (n == 0) return 0.0
        return (distance(lat, mrzName) / n).coerceAtMost(1.0)
    }

    fun matches(arabicName: String, mrzName: String) = mrzAgrees(arabicName, mrzName)

    /**
     * MRZ check of an Arabic first name: consonant skeletons within one edit (one OCR-confusable
     * letter, e.g. بازین/بارین ↔ BARXYAN) and a small weighted distance overall.
     */
    fun mrzAgrees(arabicName: String, mrzName: String): Boolean {
        if (mrzName.isBlank()) return false
        val lat = toLatin(arabicName.trim().split(' ').firstOrNull().orEmpty())
        if (lat.isEmpty()) return false
        val a = skeleton(lat); val b = skeleton(mrzName)
        val sk = Fuzzy.lev(a, b)
        return sk == 0 || (sk <= 1 && maxOf(a.length, b.length) >= 3 && mismatch(arabicName, mrzName) <= 0.45) || mismatch(arabicName, mrzName) <= 0.2
    }

    /** Choose the candidate spelling closest to the MRZ Latin first name. */
    fun bestByMrz(candidates: List<String>, mrzName: String): String? =
        candidates.filter { it.isNotBlank() }.minByOrNull { mismatch(it, mrzName) }

    /**
     * Known OCR confusion: a printed «ئ» at the start of a word is read as «ن».
     * If the MRZ name starts with a vowel, turn a leading ن back into ئ.
     */
    fun fixLeadingHamza(name: String, mrzName: String): String {
        if (name.startsWith("ن") && mrzName.isNotEmpty() && mrzName[0] in "AEIOU" ) {
            val fixed = "ئ" + name.drop(1)
            if (mismatch(fixed, mrzName) < mismatch(name, mrzName)) return fixed
        }
        return name
    }
}

/** Plain Levenshtein on folded Arabic strings (for family / dictionary checks). */
object Fuzzy {
    fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    fun same(a: String, b: String) = CardText.fold(a) == CardText.fold(b)
    fun close(a: String, b: String, max: Int = 2): Boolean {
        val fa = CardText.fold(a); val fb = CardText.fold(b)
        if (fa.isEmpty() || fb.isEmpty()) return false
        return lev(fa, fb) <= minOf(max, maxOf(1, minOf(fa.length, fb.length) / 3))
    }
    fun hamming(a: String, b: String): Int {
        var d = 0
        for (i in 0 until maxOf(a.length, b.length)) if (a.getOrNull(i) != b.getOrNull(i)) d++
        return d
    }
}
