package com.fawj3.cardreader.core

import java.util.concurrent.ConcurrentHashMap

/** Result of checking one name word. */
data class NameCheck(
    /** '✔' dictionary + MRZ agree, '⚠' one check failed, '✘' both failed. */
    val status: Char,
    /** Safe automatic correction (dictionary distance ≤ 1 and the MRZ agrees), else null. */
    val fix: String? = null,
    /** Top suggestions shown as chips. */
    val alts: List<String> = emptyList(),
)

/**
 * Known name words: the unit's own list (`kurdish_names_fawj3.json`, preferred spellings with
 * frequency) plus anything the user imported. Matching is done on folded forms and on an
 * "OCR-confusion" fold, so ب/ت/ن, ج/ح/خ, ر/ز … that OCR mixes up still find the right name.
 * Results are memoised: the families are re-assembled after every edit.
 */
class NameDictionary(names: Map<String, Int>) {
    constructor(names: Collection<String>) : this(names.associateWith { 1 })

    private class Entry(val word: String, val fold: String, val conf: String, val skel: String, val count: Int)

    private val entries: List<Entry>
    private val byFold: Map<String, Entry>

    init {
        val acc = HashMap<String, Triple<String, Int, Int>>()   // fold → (preferred word, its count, total)
        for ((raw, n) in names) for (w in CardText.normalizeName(raw).split(' ')) {
            if (w.length < 2) continue
            val f = CardText.fold(w)
            val cur = acc[f]
            acc[f] = if (cur == null) Triple(w, n, n) else if (n > cur.second) Triple(w, n, cur.third + n) else cur.copy(third = cur.third + n)
        }
        entries = acc.map { (f, v) -> Entry(v.first, f, confFold(v.first), Translit.skeleton(Translit.toLatin(v.first)), v.third) }
            .sortedByDescending { it.count }
        byFold = entries.associateBy { it.fold }
    }

    val size get() = entries.size

    fun contains(word: String) = byFold.containsKey(CardText.fold(word))
    fun preferred(word: String): String? = byFold[CardText.fold(word)]?.word

    private val memo = ConcurrentHashMap<String, List<String>>()

    /**
     * The [n] most likely names for an OCR word: by Levenshtein on the folded form, on the
     * OCR-confusion fold, by MRZ consonant skeleton when [mrz] is given, then by frequency.
     * [extra] (e.g. the family's names from the roster) are ranked first when they are close.
     */
    fun candidates(word: String, mrz: String? = null, extra: List<String> = emptyList(), n: Int = 30): List<String> {
        val w = CardText.normalizeName(word).split(' ').firstOrNull().orEmpty()
        val key = "$w|${mrz.orEmpty()}|${extra.joinToString(",")}|$n"
        memo[key]?.let { return it }
        val f = CardText.fold(w); val c = confFold(w)
        val mrzSk = mrz?.takeIf { it.isNotBlank() }?.let { Translit.skeleton(it) }
        fun score(e: Entry): Double {
            var s = if (w.isEmpty()) 5.0 else minOf(Fuzzy.lev(f, e.fold).toDouble(), Fuzzy.lev(c, e.conf) + 0.5)
            if (mrzSk != null) s += 0.8 * Fuzzy.lev(mrzSk, e.skel) - (if (Translit.mrzAgrees(e.word, mrz)) 1.0 else 0.0)
            return s - 0.15 * kotlin.math.ln(e.count.toDouble() + 1)
        }
        val extraEntries = extra.flatMap { CardText.normalizeName(it).split(' ') }.filter { it.length >= 2 }.distinct()
            .map { x -> byFold[CardText.fold(x)] ?: Entry(x, CardText.fold(x), confFold(x), Translit.skeleton(Translit.toLatin(x)), 1) }
        val ranked = (extraEntries.map { it to score(it) - 1.5 } + entries.map { it to score(it) })
            .sortedBy { it.second }.map { it.first.word }.distinct().take(n)
        if (memo.size > 20000) memo.clear()
        memo[key] = ranked
        return ranked
    }

    /**
     * Checks one name word. With [mrz] the Latin MRZ first name is used as the second check.
     * Auto-correction only when the dictionary word is ≤ 1 edit away AND the MRZ agrees with it.
     */
    fun check(word: String, mrz: String? = null, extra: List<String> = emptyList()): NameCheck {
        val w = CardText.normalizeName(word).split(' ').firstOrNull().orEmpty()
        if (w.isEmpty()) return NameCheck('✘')
        val inDict = contains(w) || extra.any { Fuzzy.same(it, w) }
        val hasMrz = !mrz.isNullOrBlank()
        val mrzOk = hasMrz && Translit.mrzAgrees(w, mrz!!)
        if (inDict && (mrzOk || !hasMrz)) {
            val pref = preferred(w)
            return NameCheck('✔', fix = pref?.takeIf { it != w })
        }
        val cands = candidates(w, mrz, extra, 10)
        val fix = cands.firstOrNull { c ->
            val d = Fuzzy.lev(CardText.fold(c), CardText.fold(w))
            val dc = Fuzzy.lev(confFold(c), confFold(w))
            (d <= 1 || dc == 0 && d <= 2) && (if (hasMrz) Translit.mrzAgrees(c, mrz!!) else false)
        }
        if (fix != null) return NameCheck('⚠', fix = fix, alts = (listOf(fix) + cands).distinct().take(3))
        val status = when {
            inDict || mrzOk -> '⚠'
            !hasMrz && cands.any { Fuzzy.lev(CardText.fold(it), CardText.fold(w)) <= 1 } -> '⚠'
            else -> '✘'
        }
        return NameCheck(status, alts = cands.filter { !Fuzzy.same(it, w) }.take(3))
    }

    /** Legacy: word-by-word nearest known spelling, or null. */
    fun correct(value: String): String? {
        val words = CardText.normalizeName(value).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty() || entries.isEmpty()) return null
        return words.joinToString(" ") { w ->
            byFold[CardText.fold(w)]?.word ?: candidates(w, n = 1).firstOrNull()?.takeIf { Fuzzy.lev(CardText.fold(it), CardText.fold(w)) <= (if (w.length <= 4) 1 else 2) } ?: w
        }
    }

    /** Merged dictionary (base + user's own list). */
    operator fun plus(other: Collection<String>): NameDictionary =
        NameDictionary(entries.associate { it.word to it.count } + other.associateWith { 1 })

    companion object {
        /**
         * Letters printed OCR engines confuse on these cards, folded into one class each:
         * ئ↔ن↔ب↔ت↔ث (dots), ە↔ه, ێ↔ی, ڵ↔ل, ڕ↔ر↔ز, ڤ↔ف, ۆ↔و, ج↔ح↔خ, د↔ذ, س↔ش, ص↔ض, ع↔غ.
         */
        private val CONF: Map<Char, Char> = buildMap {
            "ئنبتثپ".forEach { put(it, 'ب') }
            "ەهة".forEach { put(it, 'ه') }
            "ێیيى".forEach { put(it, 'ی') }
            "ڵل".forEach { put(it, 'ل') }
            "ڕرزژ".forEach { put(it, 'ر') }
            "ڤف".forEach { put(it, 'ف') }
            "ۆو".forEach { put(it, 'و') }
            "جحخچ".forEach { put(it, 'ح') }
            "دذ".forEach { put(it, 'د') }
            "سش".forEach { put(it, 'س') }
            "صض".forEach { put(it, 'ص') }
            "عغ".forEach { put(it, 'ع') }
            "كک".forEach { put(it, 'ک') }
            "أإآا".forEach { put(it, 'ا') }
        }

        fun confFold(s: String): String = CardText.cleanName(s).map { CONF[it] ?: it }.joinToString("")

        /** Parses `kurdish_names_fawj3.json` (`{"names":[{"n":..,"count":..},…]}`). */
        fun fromJson(text: String): Map<String, Int> {
            val o = org.json.JSONObject(text)
            val a = o.getJSONArray("names")
            return (0 until a.length()).associate { i -> a.getJSONObject(i).let { it.getString("n") to it.optInt("count", 1) } }
        }
    }
}
