package com.fawj3.cardreader.core

/** Optional list of known names imported by the user; used to suggest the nearest known spelling. */
class NameDictionary(names: Collection<String>) {
    private val byFold: Map<String, String> = names.map { CardText.cleanName(it) }.filter { it.isNotEmpty() }
        .flatMap { full -> full.split(' ').filter { it.length >= 2 } }
        .groupBy { CardText.fold(it) }.mapValues { (_, v) -> v.groupingBy { it }.eachCount().maxBy { it.value }.key }

    val size get() = byFold.size

    /** Returns a corrected word-by-word spelling when every word has a close known name, else null. */
    fun correct(value: String): String? {
        val words = CardText.cleanName(value).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty() || byFold.isEmpty()) return null
        val out = words.map { w ->
            val f = CardText.fold(w)
            byFold[f] ?: byFold.entries.filter { Fuzzy.lev(it.key, f) <= (if (f.length <= 4) 1 else 2) }
                .minByOrNull { Fuzzy.lev(it.key, f) }?.value ?: w
        }
        return out.joinToString(" ")
    }
}
