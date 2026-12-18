package com.fawj3.cardreader.core

/**
 * Family-level name filling and checking (spec v2 §4–§6), run after roles are known.
 * Values the user edited are never touched.
 */
object FamilyRules {
    private fun first(s: String) = s.trim().split(' ').firstOrNull().orEmpty()

    /** Roster name words of this family (peshmerga first, father, grandfather …). */
    private fun rosterWords(f: Family) = f.info?.name?.let { CardText.normalizeName(it).split(' ').filter { w -> w.isNotEmpty() } } ?: emptyList()

    /**
     * Children take father/grandfather from the peshmerga when his name is known for sure
     * (roster or typed by the user); the wife's first name is confirmed by the children's
     * «mother» field; members with no front get a name from the MRZ.
     */
    fun fillNames(f: Family, dict: NameDictionary?) {
        val pesh = f.peshmerga
        val sure = pesh != null && (pesh.nameEngine == "roster" || "name" in pesh.edited)
        val pFirst = pesh?.firstName.orEmpty(); val pFather = first(pesh?.father.orEmpty())

        for (p in f.members) if (p.name.isBlank() && "name" !in p.edited && p.mrzName.isNotEmpty()) {
            val guess = dict?.candidates("", p.mrzName, rosterWords(f), 5)?.firstOrNull { Translit.mrzAgrees(it, p.mrzName) }
                ?: Assembler.fromLatin(p.mrzName)
            p.name = guess
            p.nameEngine = "mrz"
            p.flags += Flag("name_from_mrz", "ناو لە MRZ (${p.mrzName}) دانرا — ڕووی کارت نییە، بیپشکنە", Severity.WARN, "name",
                alts = dict?.candidates("", p.mrzName, emptyList(), 3).orEmpty())
        }

        if (pesh != null && pFirst.isNotEmpty()) for (c in f.children) {
            if (sure || c.father.isBlank()) {
                if ("father" !in c.edited && !Fuzzy.same(first(c.father), pFirst)) {
                    if (c.father.isNotBlank()) c.flags += Flag("father_set", "باوک لە ناوی پێشمەرگەوە دانرا (OCR: «${c.father}»)", Severity.INFO, "father")
                    c.father = pFirst
                }
                if ("grand" !in c.edited && pFather.isNotEmpty() && !Fuzzy.same(first(c.grand), pFather)) {
                    if (c.grand.isNotBlank()) c.flags += Flag("grand_set", "باپیر لە باوکی پێشمەرگەوە دانرا (OCR: «${c.grand}»)", Severity.INFO, "grand")
                    c.grand = pFather
                }
                c.nameStatus["father"] = '✔'; c.nameStatus["grand"] = '✔'
            }
        }

        // wife ← the name the children give their mother
        val wife = f.wife
        val mothers = f.children.map { first(it.mother) }.filter { it.isNotEmpty() }
        if (wife != null && mothers.isNotEmpty() && "name" !in wife.edited) {
            val best = mothers.groupBy { CardText.fold(it) }.maxBy { it.value.size }.value
            val m = dict?.preferred(best[0]) ?: best[0]
            when {
                wife.firstName.isEmpty() -> { wife.name = m; wife.flags += Flag("wife_from_children", "ناوی هاوسەر لە ناوی دایکی منداڵەکانەوە دانرا", Severity.WARN, "name") }
                Fuzzy.same(wife.firstName, m) -> wife.nameStatus["mother_ok"] = '✔'
                best.size * 2 >= mothers.size && Fuzzy.close(wife.firstName, m) -> {
                    wife.flags += Flag("wife_fixed", "ناوی هاوسەر «${wife.firstName}» → «$m» (ناوی دایکی منداڵەکان)", Severity.INFO, "name")
                    wife.name = (listOf(m) + wife.name.trim().split(' ').drop(1)).joinToString(" ")
                    wife.nameStatus["mother_ok"] = '✔'
                }
                else -> wife.flags += Flag("wife_vs_children", "منداڵەکان ناوی دایکیان «$m» نووسیوە", Severity.WARN, "name",
                    (listOf(m) + wife.name.trim().split(' ').drop(1)).joinToString(" "))
            }
        }
    }

    /** ✔ / ⚠ / ✘ for each name field; ⚠ and ✘ become review flags with suggestion chips. */
    fun checkNames(f: Family, dict: NameDictionary?) {
        val extra = rosterWords(f)
        val pesh = f.peshmerga; val wife = f.wife
        for (p in f.members) {
            // first name: dictionary + MRZ
            val st: Char = when {
                p.nameEngine == "roster" || "name" in p.edited -> '✔'
                p.name.isBlank() -> '✘'
                p.nameEngine == "mrz" -> '⚠'
                else -> {
                    val w = first(p.name)
                    val chk = dict?.check(w, p.mrzName.ifEmpty { null }, extra)
                        ?: NameCheck(if (p.mrzName.isEmpty()) '⚠' else if (Translit.mrzAgrees(w, p.mrzName)) '✔' else '✘')
                    if (chk.fix != null && chk.fix != w) {
                        p.flags += Flag("name_fixed", "ناو ڕاستکرایەوە: «$w» → «${chk.fix}» (فەرهەنگ + MRZ)", Severity.INFO, "name")
                        p.name = (listOf(chk.fix) + p.name.trim().split(' ').drop(1)).joinToString(" ")
                        '✔'
                    } else {
                        if (chk.status != '✔') p.flags += Flag("name_chk",
                            if (chk.status == '✘') "ناو «$w» نە لە فەرهەنگدایە نە لەگەڵ MRZ (${p.mrzName}) دەگونجێت" else "ناو «$w» پێویستی بە پشکنینە" + if (p.mrzName.isNotEmpty()) " (MRZ: ${p.mrzName})" else "",
                            if (chk.status == '✘') Severity.ERROR else Severity.WARN, "name", chk.alts.firstOrNull()?.let { a -> (listOf(a) + p.name.trim().split(' ').drop(1)).joinToString(" ") },
                            chk.alts)
                        chk.status
                    }
                }
            }
            p.nameStatus["name"] = st

            fun other(field: String, value: String, trusted: Boolean) {
                if (p.nameStatus[field] == '✔' || field in p.edited) { p.nameStatus[field] = '✔'; return }
                if (value.isBlank()) { p.nameStatus[field] = if (p.hasFront) '⚠' else '✘'; return }
                if (trusted) { p.nameStatus[field] = '✔'; return }
                val w = first(value)
                val chk = dict?.check(w, null, extra) ?: NameCheck('⚠')
                p.nameStatus[field] = chk.status
                if (chk.fix != null && chk.fix != w && Fuzzy.same(chk.fix, w)) {
                    val v = (listOf(chk.fix) + value.trim().split(' ').drop(1)).joinToString(" ")
                    when (field) { "father" -> p.father = v; "grand" -> p.grand = v; "mother" -> p.mother = v }
                } else if (chk.status != '✔') p.flags += Flag("${field}_chk", "«$w» لە فەرهەنگی ناوەکاندا نییە", Severity.WARN, field,
                    chk.alts.firstOrNull()?.let { a -> (listOf(a) + value.trim().split(' ').drop(1)).joinToString(" ") }, chk.alts)
            }
            val isChild = p.role == Role.CHILD && pesh != null
            other("father", p.father, p.nameEngine == "roster" || (isChild && Fuzzy.same(first(p.father), pesh!!.firstName) && pesh.nameStatus["name"] == '✔'))
            other("grand", p.grand, p.nameEngine == "roster" || (isChild && pesh!!.father.isNotEmpty() && Fuzzy.same(first(p.grand), first(pesh.father)) && pesh.nameStatus["father"] == '✔'))
            if (p.mother.isNotBlank() || p.hasFront)
                other("mother", p.mother, isChild && wife != null && Fuzzy.same(first(p.mother), wife.firstName) && wife.nameStatus["name"] == '✔')
        }
    }

    /**
     * Children (§6): the four fields NID / birth / issue / expiry get ✔ ⚠ ✘; boys born before
     * 2009 and children beyond the 4th are kept but not counted for the allowance.
     */
    fun children(f: Family) {
        for (c in f.children) {
            val nidSt = when {
                c.hasFront && c.hasBack && c.frontNid == c.nid -> '✔'
                c.hasFront && c.hasBack -> '✘'
                else -> '⚠'
            }
            var nid = nidSt
            val y = c.nid.take(4)
            if (c.birth.length >= 4 && y != c.birth.take(4)) {
                if (nid == '✔') nid = '⚠'
                c.flags.removeAll { it.code == "nid_year" }
                c.flags += Flag("nid_year", "ژمارەی نیشتمانی بە ساڵی لەدایکبوون (${c.birth.take(4)}) دەست پێناکات", Severity.WARN, "nid")
            }
            c.fieldStatus["nid"] = nid
            fun dateSt(v: String, txt: String, code: String): Char = when {
                v.isEmpty() -> '✘'
                c.flags.any { it.code == code && it.severity == Severity.ERROR } -> '✘'
                c.flags.any { it.code == code } -> '⚠'
                txt.isNotEmpty() && txt != v -> '⚠'
                else -> '✔'
            }
            c.fieldStatus["birth"] = if ("birth" in c.edited) '✔' else dateSt(c.birth, c.birthTxt, "mrz_birth")
            c.fieldStatus["expiry"] = if ("expiry" in c.edited) '✔' else dateSt(c.expiry, c.expiryTxt, "mrz_exp")
            c.fieldStatus["issue"] = when {
                "issue" in c.edited -> '✔'
                c.issueFlag == Assembler.F_OK -> '✔'
                c.issueFlag == Assembler.F_COMPUTED || c.issueFlag == Assembler.F_MISMATCH -> '⚠'
                else -> '✘'
            }
        }
        // allowance count
        var n = 0
        for (c in f.children.sortedBy { it.birth.ifEmpty { "9999" } }) {
            when {
                c.sex == "M" && c.birth.isNotEmpty() && c.birth < Assembler.BOYS_FROM -> { c.counted = false; c.notCountedReason = "کوڕی پێش ٢٠٠٩" }
                n >= Assembler.MAX_CHILDREN -> { c.counted = false; c.notCountedReason = "زیاتر لە ٤ منداڵ" }
                else -> { c.counted = true; n++ }
            }
            if (!c.counted) c.flags += Flag("not_counted", "حیساب ناکرێت: ${c.notCountedReason}", Severity.INFO, "role")
        }
    }
}
