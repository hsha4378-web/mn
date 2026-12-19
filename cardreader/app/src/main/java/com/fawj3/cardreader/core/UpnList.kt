package com.fawj3.cardreader.core

import com.fawj3.cardreader.export.UpnInfo

/**
 * The optional salary / Access list. Reading cards never depends on it: it only fills UPN,
 * rank, unit … for exports. Columns are detected from the header row by keywords.
 */
class UpnList(val entries: List<UpnInfo>) {
    private val nidMap = entries.filter { it.nid.isNotEmpty() }.associateBy { it.nid }

    fun byNid(nid: String): UpnInfo? = nidMap[nid]

    /** Listed peshmerga with no card found in this job. */
    fun missing(families: List<Family>): List<UpnInfo> {
        val nids = families.flatMap { f -> f.members.map { it.nid } }.toSet()
        val matched = families.mapNotNull { it.info }.toSet()
        return entries.filter { e -> e !in matched && (e.nid.isEmpty() || e.nid !in nids) }
    }

    val groups: List<String> get() = entries.map { it.group }.filter { it.isNotBlank() }.distinct().sorted()

    fun match(pesh: Person?): UpnInfo? {
        pesh ?: return null
        nidMap[pesh.nid]?.let { return it }
        if (pesh.name.isEmpty()) return null
        val full = CardText.fold(listOf(pesh.name, pesh.father, pesh.grand).joinToString(" "))
        val words = full.split(' ').filter { it.isNotEmpty() }
        val scored = entries.mapNotNull { e ->
            val ew = CardText.fold(e.name).split(' ').filter { it.isNotEmpty() }
            if (ew.size < 2 || words.size < 2) return@mapNotNull null
            val n = minOf(3, ew.size, words.size)
            val d = (0 until n).sumOf { Fuzzy.lev(ew[it], words[it]) }
            if ((0 until n).all { Fuzzy.lev(ew[it], words[it]) <= 1 }) e to d else null
        }.sortedBy { it.second }
        return if (scored.size == 1 || (scored.size > 1 && scored[0].second < scored[1].second)) scored[0].first else null
    }

    companion object {
        private val KEYS = mapOf(
            "upn" to listOf("upn"),
            "nid" to listOf("نیشتمانی", "national", "nid", "البطاقة", "الوطنية", "ناسنامە"),
            "z" to listOf("ژ.ز", "ز.", "رقم الزمني", "zno", "ژمارەی ز"),
            "name" to listOf("ناو", "پێشمەرگە", "name", "الاسم", "اسم"),
            "rank" to listOf("پلە", "rank", "الرتبة", "رتبة"),
            "group" to listOf("گروپ", "group", "مجموعة", "فەوج", "فوج"),
            "unit" to listOf("یەکە", "unit", "الوحدة", "وحدة", "شوێن"),
            "mobile" to listOf("مۆبایل", "mobile", "موبايل", "هاتف", "phone", "تەلەفۆن"),
        )

        fun fromRows(rows: List<List<String>>): UpnList {
            if (rows.isEmpty()) return UpnList(emptyList())
            // header = first row among the first 5 that matches the most keywords
            val (hi, header) = rows.take(5).withIndex().maxBy { (_, r) -> r.count { c -> KEYS.values.flatten().any { c.lowercase().contains(it.lowercase()) } } }
            val col = HashMap<String, Int>()
            for ((k, kws) in KEYS) {
                val i = header.indexOfFirst { h -> val l = h.lowercase().trim(); kws.any { l.contains(it.lowercase()) } && col.values.none { it == header.indexOf(h) } }
                if (i >= 0) col[k] = i
            }
            if (!col.containsKey("z")) header.indexOfFirst { it.trim() == "ز" }.takeIf { it >= 0 }?.let { col["z"] = it }
            var start = hi + 1
            if (!col.containsKey("nid") || !col.containsKey("name")) {
                // no recognisable header: guess the columns from the data itself
                val sample = rows.take(30)
                val ncol = sample.maxOf { it.size }
                fun share(c: Int, rx: Regex) = sample.count { r -> rx.matches(com.fawj3.cardreader.export.XlsxReader.plainNumber(CardText.asciiDigits(r.getOrElse(c) { "" }).trim())) }
                val nidC = (0 until ncol).maxBy { share(it, Regex("[12]\\d{11}")) }
                if (!col.containsKey("nid") && share(nidC, Regex("[12]\\d{11}")) > 0) col["nid"] = nidC
                val nameC = (0 until ncol).filter { it != col["nid"] }.maxBy { c -> sample.count { r -> r.getOrElse(c) { "" }.count { ch -> ch in '\u0600'..'\u06FF' } >= 3 } }
                if (!col.containsKey("name")) col["name"] = nameC
                if (!col.containsKey("upn")) (0 until ncol).filter { it != col["nid"] && it != col["name"] }
                    .maxByOrNull { share(it, Regex("[A-Za-z0-9-]{2,20}")) }?.let { if (share(it, Regex("[A-Za-z0-9-]{2,20}")) > 0) col["upn"] = it }
                if (header.none { h -> KEYS.values.flatten().any { h.lowercase().contains(it.lowercase()) } }) start = 0
            }
            fun get(r: List<String>, k: String) = col[k]?.let { r.getOrNull(it) }?.trim().orEmpty()
            val list = rows.drop(start).mapNotNull { r ->
                val nid = com.fawj3.cardreader.export.XlsxReader.plainNumber(CardText.asciiDigits(get(r, "nid"))).filter { it.isDigit() }
                val e = UpnInfo(get(r, "upn"), get(r, "name"), nid, get(r, "z"), get(r, "rank"), get(r, "group"), get(r, "unit"), get(r, "mobile"))
                if (e.upn.isEmpty() && e.nid.isEmpty() && e.name.isEmpty()) null else e
            }
            return UpnList(list)
        }

        fun parseCsv(text: String): List<List<String>> = text.removePrefix("\uFEFF").lines().filter { it.isNotBlank() }.map { line ->
            val out = ArrayList<String>(); val sb = StringBuilder(); var q = false
            val sep = if (line.count { it == ';' } > line.count { it == ',' }) ';' else if (line.contains('\t')) '\t' else ','
            var i = 0
            while (i < line.length) {
                val c = line[i]
                when {
                    q && c == '"' && line.getOrNull(i + 1) == '"' -> { sb.append('"'); i++ }
                    c == '"' -> q = !q
                    c == sep && !q -> { out += sb.toString(); sb.clear() }
                    else -> sb.append(c)
                }
                i++
            }
            out += sb.toString(); out
        }
    }
}

/** Developer accuracy test: compares the app's people with a ground-truth JSON list. */
object Accuracy {
    data class Truth(val nid: String, val birth: String, val expiry: String, val issue: String, val famno: String, val name: String, val role: String)
    data class Report(val perField: Map<String, Pair<Int, Int>>, val mismatches: List<String>, val missing: List<String>)

    fun compare(truth: List<Truth>, families: List<Family>): Report {
        val people = families.flatMap { f -> f.members }.associateBy { it.nid }
        val fields = linkedMapOf<String, Pair<Int, Int>>()
        val mism = ArrayList<String>(); val missing = ArrayList<String>()
        fun check(field: String, exp: String, got: String, nid: String) {
            if (exp.isEmpty()) return
            val (ok, n) = fields[field] ?: (0 to 0)
            val good = if (field == "name") Fuzzy.same(exp, got) else exp == got
            fields[field] = (ok + if (good) 1 else 0) to (n + 1)
            if (!good) mism += "$nid · $field: «$exp» ≠ «$got»"
        }
        for (t in truth) {
            val p = people[t.nid]
            val (ok, n) = fields["nid"] ?: (0 to 0)
            fields["nid"] = (ok + if (p != null) 1 else 0) to (n + 1)
            if (p == null) { missing += t.nid; continue }
            check("birth", t.birth, p.birth, t.nid); check("expiry", t.expiry, p.expiry, t.nid)
            check("issue", t.issue, p.issue, t.nid); check("famno", t.famno, p.fam, t.nid)
            check("name", t.name, p.name, t.nid); check("role", t.role, p.role.code, t.nid)
        }
        return Report(fields, mism, missing)
    }
}
