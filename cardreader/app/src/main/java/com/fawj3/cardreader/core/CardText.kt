package com.fawj3.cardreader.core

/** Text helpers for the back header (dates, family number) and the Arabic front. */
object CardText {
    private val DATE_RX = Regex("(\\d{4})\\s*[/\\-.]\\s*(\\d{1,2})\\s*[/\\-.]\\s*(\\d{1,2})")
    val FAM_RX = Regex("(\\d{4}[A-Z][0-9A-Z]{13})")

    /** Arabic-Indic and Persian digits → ASCII. */
    fun asciiDigits(s: String): String = buildString(s.length) {
        for (c in s) append(when (c) {
            in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
            in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
            else -> c
        })
    }

    fun dates(text: String): List<String> {
        val t = asciiDigits(text).replace('O', '0').replace('o', '0')
        return DATE_RX.findAll(t).mapNotNull { m ->
            val y = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); val d = m.groupValues[3].toInt()
            if (y in 1901..2099 && Dates.valid(y, mo, d)) Dates.iso(y, mo, d) else null
        }.toList()
    }

    /**
     * Family number: 4 digits + a letter + 13 alphanumerics (e.g. 1315L0M73740011901).
     * The first four are always digits, so O→0 is safe there.
     */
    fun familyNumber(text: String): String? {
        val t = asciiDigits(text).uppercase().replace(Regex("\\s"), "")
        for (i in 0..t.length - 18) {
            val head = MrzParser.fixDigits(t.substring(i, i + 4))
            val cand = head + t.substring(i + 4, i + 18)
            if (FAM_RX.matches(cand) && !cand.contains("IRQ") && cand.count { it.isDigit() } >= 10) return normalizeFam(cand)
        }
        return null
    }

    /** OCR-safe normalisation: the 4 leading chars and the 6 trailing chars are digits on real cards. */
    fun normalizeFam(s: String): String {
        if (s.length != 18) return s
        return MrzParser.fixDigits(s.take(4)) + s.substring(4, 12) + MrzParser.fixDigits(s.takeLast(6))
    }

    fun isFam(s: String?) = s != null && Regex("^\\d{4}[A-Z][0-9A-Z]{13}$").matches(s)

    // ---------------- Arabic front ----------------
    private val BIDI = Regex("[\u200e\u200f\u202a-\u202e\u2066-\u2069\u0640]")   // includes tatweel
    private val DIAC = Regex("[\u064B-\u0652\u0670]")
    private val PUNCT = Regex("[|:/\\\\\\[\\]{}()<>«»\"'“”_*.,;!?،؛0-9٠-٩۰-۹\\-]")
    val LABELS = Regex("(الاسم|الأسم|الإسم|الاسـم|ناو|نار|الأب|الاب|باوك|باوک|بابير|بابیر|الجد|اللقب|نازناو|تازناو|الأم|الام|دايك|دابك|دایک|الجنس|ڕەگەز|رەگەز|رهگهز)")

    /** Remove labels, punctuation, digits and invisible marks; collapse spaces. */
    fun cleanName(t: String?): String = (t ?: "")
        .replace(BIDI, "").replace(DIAC, "")
        .replace(PUNCT, " ")
        .replace(Regex("[A-Za-z]"), " ")
        .replace(Regex("\\s+"), " ").trim()

    /**
     * Name normalisation for storage and display (spec v2 §5.1): Arabic ي/ى→ی, ك→ک, ة→ە,
     * no tatweel/diacritics, label words that leaked in removed, single spaces.
     */
    fun normalizeName(t: String?): String = stripLabel(t ?: "")
        .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک').replace('ة', 'ە')

    /** Normalise Arabic/Kurdish letter variants so that two spellings can be compared. */
    fun fold(s: String): String = cleanName(s)
        .replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک')
        .replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ە', 'ه')
        .replace('ۆ', 'و').replace('ێ', 'ی').replace('ڵ', 'ل').replace('ڕ', 'ر')

    /** Label words printed on the front (Arabic / Kurdish) and the ways OCR misreads them. */
    private val LABEL_WORDS = listOf("الاسم", "الأسم", "الإسم", "الاسـم", "اسم", "ناو", "نار", "تاو", "ناؤ", "باو",
        "الأب", "الاب", "الآب", "باوک", "باوك", "الجد", "الحد", "بابیر", "بابير", "بابێر", "اللقب", "نازناو", "تازناو",
        "الأم", "الام", "دایک", "دايك", "دابك", "دابک", "الجنس", "ڕەگەز", "رەگەز", "رهگهز")
    private val LABEL_FOLDED = LABEL_WORDS.map { fold0(it) }.toSet()
    private fun fold0(s: String) = s.replace(BIDI, "").replace(DIAC, "").replace('ي', 'ی').replace('ك', 'ک')
        .replace(Regex("[أإآ]"), "ا").replace('ە', 'ه').replace('ێ', 'ی').replace('ڕ', 'ر')

    private fun isLabel(w: String): Boolean {
        val f = fold0(w)
        if (f in LABEL_FOLDED) return true
        // long labels (≥ 4 letters) also match with one OCR error; short ones only exactly (ناو ≠ ناز)
        return f.length >= 4 && LABEL_FOLDED.any { it.length >= 4 && Fuzzy.lev(it, f) <= 1 }
    }

    /**
     * Keeps only the person's name from a labelled line such as «الاسم / ناو : کارزان»:
     * the text after the colon when there is one, and never the label words themselves.
     */
    fun stripLabel(line: String): String {
        var t = line.replace(BIDI, "").replace('：', ':').replace('؛', ':')
        if (t.contains(':')) {
            val after = t.substringAfterLast(':')
            val before = t.substringBeforeLast(':')
            // in RTL OCR output the label can come after the colon; pick the side that is not only labels
            val afterWords = cleanName(after).split(' ').filter { it.isNotEmpty() && !isLabel(it) }
            t = if (afterWords.isNotEmpty()) after else before
        }
        return cleanName(t).split(' ').filter { it.isNotEmpty() && !isLabel(it) }.joinToString(" ")
    }

    private fun grab(lines: List<String>, label: Regex, skip: Int = 0): String {
        var seen = 0
        for ((i, l) in lines.withIndex()) {
            if (label.containsMatchIn(l)) {
                if (seen++ < skip) continue
                val v = stripLabel(l)
                if (v.isNotEmpty()) return v
                // OCR put the value on its own line right after the label
                val next = lines.getOrNull(i + 1)
                if (next != null && !LABELS.containsMatchIn(next)) return stripLabel(next)
                return ""
            }
        }
        return ""
    }

    fun parseFront(text: String, engine: String = "tesseract"): FrontNames {
        val lines = text.split('\n').map { it.replace(BIDI, "").trim() }.filter { it.isNotEmpty() }
        val name = grab(lines, Regex("(الاسم|الأسم|الإسم|ناو\\b|نار\\b)"))
        val father = grab(lines, Regex("(الأب|الاب|باوک|باوك)"))
        val grand = grab(lines, Regex("(الجد|بابیر|بابير)"), 0)
        val mother = grab(lines, Regex("(الأم|الام|دایک|دابك|دايك)"))
        val motherFather = grab(lines, Regex("(الجد|بابیر|بابير)"), 1)
        val sex = when {
            Regex("ذكر|ذکر|نێر").containsMatchIn(text) -> "M"
            Regex("انثى|أنثى|انثی|مێ\\b").containsMatchIn(text) -> "F"
            else -> null
        }
        return FrontNames(name, father, grand, mother, motherFather, sex, engine)
    }
}
