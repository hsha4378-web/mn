package com.fawj3.cardreader.core

/**
 * Builds people and families from the page results:
 * fronts ↔ backs by NID, families by family number, roles, issue dates, then all
 * validation flags. Pure function of its inputs, so it is re-run after every page and every edit.
 */
class Assembler(
    private val dictionary: NameDictionary? = null,
    private val preferAi: Boolean = true,
    /** Imported peshmerga list. Its NIDs decide who is a peshmerga and split shared family numbers. */
    private val roster: UpnList? = null,
) {
    data class IssueResult(val issue: String, val flag: String)

    companion object {
        const val F_COMPUTED = "حیسابکراو"
        const val F_NEEDS_SCAN = "پێویستی بە سکانە"
        const val F_MISMATCH = "ڕێک نییە"
        const val F_MISSING = "نییە"
        const val F_OK = "ok"

        /** Issue date from the dates read on the back + the expiry/birth rules (10y adults, 6y children, age-12 cap). */
        fun issueFor(dates: List<String>, expiry: String?, birth: String?): IssueResult {
            val ocr = dates.filter { it != expiry && it != birth }
            if (expiry.isNullOrEmpty()) return IssueResult(ocr.firstOrNull() ?: "", if (ocr.isNotEmpty()) F_OK else F_MISSING)
            val a10 = Dates.issueFrom(expiry, 10); val a6 = Dates.issueFrom(expiry, 6)
            ocr.firstOrNull { it == a10 || it == a6 }?.let { return IssueResult(it, F_OK) }
            val cap = !birth.isNullOrEmpty() && Dates.age12Cap(birth) == expiry
            if (cap) {
                val c = ocr.firstOrNull { it < expiry && it > birth }
                return if (c != null) IssueResult(c, F_OK) else IssueResult("", F_NEEDS_SCAN)
            }
            ocr.firstOrNull { it < expiry && it > "2015" }?.let { return IssueResult(it, F_MISMATCH) }
            // minors (under 18 when the card was issued) get 6-year cards
            val ageAtA10 = if (birth.isNullOrEmpty()) null else Dates.parse(a10)?.let { Dates.ageOn(birth, it) }
            val d = if (ageAtA10 != null && ageAtA10 < 18) a6 else a10
            return IssueResult(d, F_COMPUTED)
        }
    }

    fun build(
        pages: List<PageResult>,
        personEdits: Map<String, PersonEdit> = emptyMap(),
        familyEdits: Map<String, FamilyEdit> = emptyMap(),
    ): List<Family> {
        val people = LinkedHashMap<String, Person>()
        val pagesOf = HashMap<String, MutableSet<Int>>()

        // 1. backs, keyed by NID; keep the read with the most passing checksums
        val backs = HashMap<String, MutableList<Pair<Int, BackRead>>>()
        for (p in pages) for (b in p.backs) {
            val n = b.mrz.nid ?: continue
            backs.getOrPut(n) { mutableListOf() } += p.page to b
        }
        for ((nid, list) in backs) {
            val (page, b) = list.maxBy { (_, r) -> (if (r.mrz.okBirth) 1 else 0) + (if (r.mrz.okExpiry) 1 else 0) + (if (r.fam != null) 1 else 0) + r.dates.size * 0.1 }
            val allDates = (b.dates + list.flatMap { it.second.dates }).distinct()
            val iss = issueFor(allDates, b.mrz.expiry, b.mrz.birth)
            val fam = b.fam ?: list.firstNotNullOfOrNull { it.second.fam } ?: ""
            val p = Person(nid, birth = b.mrz.birth ?: "", sex = b.mrz.sex ?: "", expiry = b.mrz.expiry ?: "",
                issue = iss.issue, issueFlag = iss.flag, fam = fam, famRead = fam, mrzName = b.mrz.name ?: "",
                hasBack = true, backPage = page, backBox = b.cardBox, mrzBox = b.mrzBox,
                mrzOk = b.mrz.okBirth && b.mrz.okExpiry)
            if (!b.mrz.okBirth) p.flags += Flag("mrz_birth", "checksumی لەدایکبوون سەرکەوتوو نەبوو", Severity.ERROR, "birth")
            if (!b.mrz.okExpiry) p.flags += Flag("mrz_exp", "checksumی بەسەرچوون سەرکەوتوو نەبوو", Severity.ERROR, "expiry")
            if (b.mrz.repaired) p.flags += Flag("mrz_fix", "پیتێکی MRZ بە checksum ڕاستکرایەوە", Severity.INFO)
            if (fam.isEmpty()) p.flags += Flag("no_fam", "ژمارەی خێزانی نەخوێندرایەوە", Severity.ERROR, "fam")
            people[nid] = p
            pagesOf.getOrPut(nid) { mutableSetOf() } += list.map { it.first }
        }

        // 2. fronts → exact NID, else unique Hamming ≤ 2
        for (pg in pages) for (f in pg.fronts) {
            var key: String? = if (people.containsKey(f.nid)) f.nid else null
            if (key == null) {
                val c = people.keys.filter { it.length == f.nid.length && Fuzzy.hamming(it, f.nid) <= 2 && !people[it]!!.hasFront }
                if (c.size == 1) key = c[0]
            }
            if (key == null) {
                key = f.nid
                people[key] = Person(f.nid).also {
                    it.flags += Flag("no_back", "پشتی کارتەکە نەدۆزرایەوە (بەروار و MRZ نییە)", Severity.ERROR)
                }
            }
            val p = people[key]!!
            pagesOf.getOrPut(key) { mutableSetOf() } += pg.page
            if (p.hasFront) continue
            p.hasFront = true; p.frontNid = f.nid; p.frontPage = pg.page; p.frontBox = f.cardBox; p.nameBox = f.nameBox
            applyNames(p, f)
            if (key != f.nid) p.flags += Flag("nid_diff", "ژمارەی ڕووی کارت (${f.nid}) لەگەڵ MRZ جیاوازە", Severity.WARN, "nid")
        }

        // 3. merges and deletions chosen by the user
        for (e in personEdits.values) {
            val target = e.mergedInto ?: continue
            val src = people[e.nid] ?: continue
            val dst = people[target] ?: continue
            mergeInto(src, dst)
            people.remove(e.nid)
            pagesOf.getOrPut(target) { mutableSetOf() } += pagesOf[e.nid].orEmpty()
        }
        personEdits.values.filter { it.deleted }.forEach { people.remove(it.nid) }

        // 4. field edits
        for (p in people.values) personEdits[p.nid]?.let { applyEdit(p, it) }

        for (p in people.values) {
            if (!p.hasFront) p.flags += Flag("no_front", "ڕووی کارت نەدۆزرایەوە (ناو نییە)", Severity.ERROR, "name")
            if (!Regex("^\\d{12}$").matches(p.nid)) p.flags += Flag("nid_len", "ژمارەی نیشتمانی ١٢ ژمارە نییە", Severity.ERROR, "nid")
            val y = p.nid.take(4).toIntOrNull()
            if (y != null && y in 1900..2035 && p.birth.length >= 4 && p.birth.take(4).toInt() != y)
                p.flags += Flag("nid_year", "سەرەتای ژمارە ($y) و ساڵی لەدایکبوون جیاوازن", Severity.INFO, "nid")
        }

        // 5. family-number vote: numbers within Hamming ≤ 2 merge into the most frequent one
        val counts = people.values.filter { CardText.isFam(it.fam) && "fam" !in it.edited }.groupingBy { it.fam }.eachCount()
        val order = counts.keys.sortedByDescending { counts[it] }
        val canon = HashMap<String, String>()
        for (k in order) {
            if (k in canon) continue
            canon[k] = k
            for (k2 in order) if (k2 !in canon && Fuzzy.hamming(k, k2) <= 2) canon[k2] = k
        }
        for (p in people.values) {
            val c = canon[p.fam] ?: continue
            if (c != p.fam) {
                p.flags += Flag("fam_fix", "ژ.خێزانی ${p.fam} وەک $c ڕاستکرایەوە", Severity.WARN, "fam")
                p.fam = c
            }
        }

        // 6. group
        val groups = LinkedHashMap<String, MutableList<Person>>()
        for (p in people.values) {
            val k = personEdits[p.nid]?.fam ?: p.fam.ifEmpty { "?" + p.nid }
            groups.getOrPut(k) { mutableListOf() } += p
        }
        attachLoneWives(groups, pagesOf, personEdits)
        if (roster != null) splitByRoster(groups, personEdits)

        val fams = groups.map { (k, mem) ->
            val fe = familyEdits[k]
            Family(k, mem, fe?.marriageDate ?: "", fe?.contractNo ?: "", fe?.upn ?: "", fe?.mobile ?: "", fe?.newlyMarried ?: false)
        }
        for (f in fams) {
            assignRoles(f, personEdits)
            if (roster != null) {
                val pesh = f.peshmerga
                f.info = pesh?.let { roster.byNid(it.nid) ?: roster.match(it) }
                f.info?.let { i -> if (f.upn.isEmpty()) f.upn = i.upn; if (f.mobile.isEmpty()) f.mobile = i.mobile }
                if (pesh != null && f.info == null && !f.key.startsWith("?"))
                    f.flags += Flag("not_in_list", "پێشمەرگە لە لیستی پێشمەرگەکاندا نییە", Severity.INFO)
            }
            Validator.validate(f)
            f.members.sortWith(compareBy<Person> { it.role.ordinal }.thenBy { it.birth })
        }
        return fams.sortedWith(compareBy<Family> { it.key.startsWith("?") }.thenByDescending { it.members.size })
    }

    private fun applyNames(p: Person, f: FrontRead) {
        val off = f.names; val ai = f.namesAi
        val chosen: FrontNames? = when {
            ai != null && off != null && p.mrzName.isNotEmpty() && ai.name.isNotEmpty() && off.name.isNotEmpty() ->
                if (!preferAi && Translit.mismatch(off.name, p.mrzName) < Translit.mismatch(ai.name, p.mrzName)) off
                else if (Translit.mismatch(off.name, p.mrzName) + 0.25 < Translit.mismatch(ai.name, p.mrzName)) off else ai
            ai != null && (ai.name.isNotEmpty() || off == null) -> ai
            else -> off
        }
        if (chosen == null) {
            p.flags += Flag("names_wait", "ناوەکان هێشتا نەخوێندراونەتەوە", Severity.WARN, "name"); return
        }
        p.name = Translit.fixLeadingHamza(CardText.stripLabel(chosen.name), p.mrzName)
        p.father = CardText.stripLabel(chosen.father)
        p.grand = CardText.stripLabel(chosen.grand)
        p.mother = CardText.stripLabel(chosen.mother)
        p.motherFather = CardText.stripLabel(chosen.motherFather)
        p.nameEngine = chosen.engine
        if (p.sex.isEmpty() && chosen.sex != null) p.sex = chosen.sex
        else if (chosen.sex != null && p.sex.isNotEmpty() && chosen.sex != p.sex)
            p.flags += Flag("sex_diff", "ڕەگەز لە ڕوو و پشتی کارت جیاوازە", Severity.WARN, "sex")
        if (chosen.engine == "tesseract")
            p.flags += Flag("names_offline", "ناو بە خوێندنەوەی ئۆفلاین — پێویستی بە پشکنین", Severity.WARN, "name")
        dictionary?.let { d ->
            listOf("name" to p.name, "father" to p.father, "grand" to p.grand, "mother" to p.mother).forEach { (field, v) ->
                val best = d.correct(v)
                if (best != null && best != v) p.flags += Flag("dict_$field", "لە فەرهەنگی ناوەکان: $best", Severity.INFO, field, best)
            }
        }
    }

    private fun mergeInto(src: Person, dst: Person) {
        if (!dst.hasFront && src.hasFront) {
            dst.hasFront = true; dst.name = src.name; dst.father = src.father; dst.grand = src.grand
            dst.mother = src.mother; dst.motherFather = src.motherFather; dst.nameEngine = src.nameEngine
            dst.frontPage = src.frontPage; dst.frontBox = src.frontBox; dst.nameBox = src.nameBox; dst.frontNid = src.frontNid
            dst.flags.removeAll { it.code == "no_front" || it.code == "names_wait" }
            dst.flags += src.flags.filter { it.field == "name" || it.code.startsWith("dict_") || it.code == "names_offline" }
        }
        if (!dst.hasBack && src.hasBack) {
            dst.hasBack = true; dst.birth = src.birth; dst.sex = src.sex.ifEmpty { dst.sex }; dst.expiry = src.expiry
            dst.issue = src.issue; dst.issueFlag = src.issueFlag; dst.fam = src.fam; dst.famRead = src.famRead
            dst.mrzName = src.mrzName; dst.backPage = src.backPage; dst.backBox = src.backBox; dst.mrzBox = src.mrzBox
            dst.mrzOk = src.mrzOk
            dst.flags.removeAll { it.code == "no_back" }
            dst.flags += src.flags.filter { it.code.startsWith("mrz") || it.code == "no_fam" }
        }
        dst.flags += Flag("merged", "تێکەڵ کرا لەگەڵ ${src.nid}", Severity.INFO)
    }

    private fun applyEdit(p: Person, e: PersonEdit) {
        for ((k, v) in e.fields) {
            when (k) {
                "name" -> p.name = v; "father" -> p.father = v; "grand" -> p.grand = v
                "mother" -> p.mother = v; "motherFather" -> p.motherFather = v
                "birth" -> p.birth = v; "sex" -> p.sex = v; "expiry" -> p.expiry = v
                "issue" -> { p.issue = v; p.issueFlag = F_OK }
                "fam" -> p.fam = v
                else -> continue
            }
            p.edited += k
            p.flags.removeAll { it.field == k && it.severity != Severity.INFO }
            if (k in setOf("name", "father", "grand", "mother")) p.flags.removeAll { it.code == "names_offline" || it.code == "names_wait" }
            if (k == "name") p.nameEngine = "user"
        }
    }

    /**
     * A newly-married wife still carries her father's family number, so she lands alone in her
     * own group. If such a lone adult woman was scanned on the same page as a family whose
     * peshmerga has no wife yet, attach her there (flagged, the user can move her back).
     */
    private fun attachLoneWives(groups: MutableMap<String, MutableList<Person>>, pagesOf: Map<String, Set<Int>>, edits: Map<String, PersonEdit>) {
        val lone = groups.filter { (_, m) -> m.size == 1 && m[0].sex == "F" && (m[0].age ?: 0) >= 16 && edits[m[0].nid]?.fam == null }
        for ((k, m) in lone) {
            val w = m[0]
            val pg = pagesOf[w.nid].orEmpty()
            val cands = groups.filter { (k2, m2) ->
                k2 != k && m2.size >= 2 && m2.none { it.sex == "F" && (it.age ?: 0) >= 16 && it.birth < Dates.addYears(w.birth, 8) && it.birth > Dates.addYears(w.birth, -15) } &&
                    m2.any { pagesOf[it.nid].orEmpty().intersect(pg).isNotEmpty() } &&
                    (m2.none { it.mother.isNotEmpty() } || m2.any { it.mother.isNotEmpty() && w.firstName.isNotEmpty() && Fuzzy.close(it.mother.split(' ')[0], w.firstName) })
            }
            if (cands.size == 1) {
                val (k2, m2) = cands.entries.first()
                w.flags += Flag("fam_other", "ژمارەی خێزانی جیاوازە ($k) — لەوانەیە تازە زەواج بێت", Severity.WARN, "fam")
                m2 += w; groups.remove(k)
                groups[k2] = m2
            }
        }
    }

    private fun first(s: String) = s.trim().split(' ').firstOrNull().orEmpty()

    /**
     * Several listed peshmerga can share one family number (e.g. a father and his married son
     * on the same household card). Give each listed peshmerga his own family: children go to
     * the one whose name is their father's name, a wife to the one whose children name her as
     * mother (else the closest age). Anything unclear stays with the oldest, flagged.
     */
    private fun splitByRoster(groups: MutableMap<String, MutableList<Person>>, edits: Map<String, PersonEdit>) {
        for ((k, mem) in groups.entries.toList()) {
            val heads = mem.filter { roster!!.byNid(it.nid) != null && edits[it.nid]?.role.let { r -> r == null || r == "s" } }
                .sortedBy { it.birth.ifEmpty { "9999" } }
            if (heads.size < 2) continue
            val sub = LinkedHashMap<Person, MutableList<Person>>()
            heads.forEach { sub[it] = mutableListOf(it) }
            val rest = mem.filter { it !in heads }.toMutableList()
            // children: father's name = peshmerga's first name
            for (c in rest.toList()) {
                val f = first(c.father); if (f.isEmpty()) continue
                val h = heads.filter { Fuzzy.close(f, it.firstName) }
                if (h.size == 1) { sub[h[0]]!! += c; rest -= c }
            }
            // wives: named as mother by that peshmerga's children, else age closest
            for (w in rest.filter { it.sex == "F" && (it.age ?: 0) >= 16 }) {
                val byMother = heads.filter { h -> sub[h]!!.any { it !== h && first(it.mother).isNotEmpty() && Fuzzy.close(first(it.mother), w.firstName) } }
                val h = byMother.singleOrNull() ?: heads.filter { h ->
                    sub[h]!!.none { it.sex == "F" && (it.age ?: 0) >= 16 } && !(first(w.father).isNotEmpty() && Fuzzy.close(first(w.father), h.firstName))
                }.minByOrNull { h -> kotlin.math.abs((h.birth.take(4).toIntOrNull() ?: 0) - (w.birth.take(4).toIntOrNull() ?: 0)) }
                if (h != null) { sub[h]!! += w; rest -= w }
            }
            for (p in rest) {
                p.flags += Flag("split_unsure", "دڵنیا نییە سەر بە کام پێشمەرگەیە (ژمارەی خێزانی هاوبەش)", Severity.WARN, "role")
                sub[heads[0]]!! += p
            }
            groups.remove(k)
            for ((h, list) in sub) {
                list.filter { it !== h }.forEach { it.flags += Flag("split", "جیاکرایەوە بۆ خێزانی ${h.firstName.ifEmpty { h.nid }}", Severity.INFO) }
                groups.getOrPut("$k#${h.nid}") { mutableListOf() } += list
            }
        }
    }

    private fun assignRoles(f: Family, edits: Map<String, PersonEdit>) {
        val mem = f.members
        val fixed = mem.filter { edits[it.nid]?.role != null }
        fixed.forEach { it.role = Role.of(edits[it.nid]!!.role) ?: Role.CHILD }
        val free = mem.filter { it !in fixed }
        var pesh = fixed.firstOrNull { it.role == Role.PESHMERGA }
        // a person on the imported peshmerga list is the peshmerga of his family
        if (pesh == null && roster != null) {
            pesh = free.filter { roster.byNid(it.nid) != null }.minByOrNull { it.birth.ifEmpty { "9999" } }
            pesh?.role = Role.PESHMERGA
        }
        if (pesh == null) {
            val adultsM = free.filter { it.sex == "M" && (it.age ?: 0) >= 17 }
            // the peshmerga's first name is the father's name of his children
            pesh = adultsM.maxWithOrNull(compareBy<Person> { a ->
                mem.count { it !== a && it.father.isNotEmpty() && a.firstName.isNotEmpty() && Fuzzy.close(it.father.split(' ')[0], a.firstName) }
            }.thenByDescending { it.birth.ifEmpty { "9999" } })
            // an adult son is never the peshmerga
            if (pesh != null) {
                val older = adultsM.filter { it.birth < pesh!!.birth && it.birth.isNotEmpty() }
                if (older.isNotEmpty() && older.none { o -> mem.count { it.father.isNotEmpty() && Fuzzy.close(it.father.split(' ')[0], o.firstName) } > 0 } &&
                    mem.count { it.father.isNotEmpty() && Fuzzy.close(it.father.split(' ')[0], pesh!!.firstName) } == 0) pesh = older.minBy { it.birth }
            }
            pesh?.role = Role.PESHMERGA
        }
        var wife = fixed.firstOrNull { it.role == Role.WIFE }
        if (wife == null && pesh != null) {
            val cands = free.filter { it !== pesh && it.sex == "F" && (it.age ?: 0) >= 16 &&
                (it.birth.isEmpty() || pesh.birth.isEmpty() || it.birth > Dates.addYears(pesh.birth, -12)) &&
                !(it.father.isNotEmpty() && pesh.firstName.isNotEmpty() && Fuzzy.close(it.father.split(' ')[0], pesh.firstName)) }
            wife = cands.maxWithOrNull(compareBy<Person> { w ->
                mem.count { it.mother.isNotEmpty() && w.firstName.isNotEmpty() && Fuzzy.close(it.mother.split(' ')[0], w.firstName) }
            }.thenBy { w -> -kotlin.math.abs((w.birth.take(4).toIntOrNull() ?: 0) - (pesh.birth.take(4).toIntOrNull() ?: 0)) })
            wife?.role = Role.WIFE
        }
        free.filter { it !== pesh && it !== wife }.forEach { it.role = Role.CHILD }
    }
}
