package com.fawj3.cardreader.core

/** Family-level checks. Never silently changes a value: it adds flags, with a suggestion when it has one. */
object Validator {
    private fun first(s: String) = s.trim().split(' ').firstOrNull().orEmpty()
    private fun word(s: String, i: Int) = s.trim().split(' ').getOrNull(i).orEmpty()

    fun validate(f: Family) {
        val pesh = f.peshmerga; val wife = f.wife
        if (pesh == null && !f.key.startsWith("?")) f.flags += Flag("no_pesh", "پێشمەرگە دیاری نەکراوە", Severity.WARN)

        // family numbers inside one family
        val famNos = f.members.map { it.fam }.filter { it.isNotEmpty() }.distinct()
        if (famNos.size > 1) {
            val main = pesh?.fam?.ifEmpty { null } ?: f.key
            for (p in f.members) if (p.fam.isNotEmpty() && p.fam != main && p.flags.none { it.code == "fam_other" })
                p.flags += Flag("fam_other", "ژمارەی خێزانی جیاوازە (${p.fam})", if (f.newlyMarried) Severity.INFO else Severity.WARN, "fam")
        }

        if (f.newlyMarried) for (p in f.members) p.flags.replaceAll { if (it.code == "fam_other") it.copy(severity = Severity.INFO) else it }

        // name consistency
        if (pesh != null && pesh.firstName.isNotEmpty()) {
            // vote: peshmerga's own first name vs the "father" of every child
            val votes = (listOf(pesh.firstName) + f.children.map { first(it.father) }.filter { it.isNotEmpty() })
            val best = votes.groupBy { CardText.fold(it) }.maxByOrNull { it.value.size }?.value?.first()
            if (best != null && !Fuzzy.same(best, pesh.firstName) && votes.count { Fuzzy.same(it, best) } >= 2 && Fuzzy.close(best, pesh.firstName, 3))
                pesh.flags += Flag("fam_name", "منداڵەکان ناوی باوکیان «$best» نووسراوە", Severity.WARN, "name", best + pesh.name.removePrefix(pesh.firstName))
            for (c in f.children) {
                if (c.father.isNotEmpty() && !Fuzzy.same(first(c.father), pesh.firstName)) {
                    val sev = if (Fuzzy.close(first(c.father), pesh.firstName)) Severity.WARN else Severity.ERROR
                    c.flags += Flag("father_diff", "ناوی باوک «${first(c.father)}» ≠ پێشمەرگە «${pesh.firstName}»", sev, "father",
                        if (sev == Severity.WARN) (listOf(pesh.firstName) + c.father.split(' ').drop(1)).joinToString(" ") else null)
                }
                val pf = first(pesh.father)
                if (pf.isNotEmpty() && c.grand.isNotEmpty() && !Fuzzy.same(first(c.grand), pf))
                    c.flags += Flag("grand_diff", "ناوی باپیر «${first(c.grand)}» ≠ باوکی پێشمەرگە «$pf»",
                        if (Fuzzy.close(first(c.grand), pf)) Severity.WARN else Severity.ERROR, "grand", if (Fuzzy.close(first(c.grand), pf)) pf else null)
                if (wife != null && wife.firstName.isNotEmpty() && c.mother.isNotEmpty() && !Fuzzy.same(first(c.mother), wife.firstName))
                    c.flags += Flag("mother_diff", "ناوی دایک «${first(c.mother)}» ≠ هاوسەر «${wife.firstName}»",
                        if (Fuzzy.close(first(c.mother), wife.firstName)) Severity.WARN else Severity.INFO, "mother")
            }
            if (wife != null && wife.father.isNotEmpty() && Fuzzy.same(first(wife.father), pesh.firstName))
                wife.flags += Flag("wife_is_daughter", "باوکی هاوسەر هەمان ناوی پێشمەرگەیە — لەوانەیە کچ بێت", Severity.WARN, "role")
        }

        for (p in f.members) {
            // MRZ transliteration check
            if (p.name.isNotEmpty() && p.mrzName.isNotEmpty() && "name" !in p.edited) {
                val mm = Translit.mismatch(p.name, p.mrzName)
                if (mm > 0.34) p.flags += Flag("mrz_name", "ناو لەگەڵ MRZ (${p.mrzName}) ناگونجێت", Severity.WARN, "name")
            }
            // dates
            if (p.hasBack && p.birth.isEmpty()) p.flags += Flag("no_birth", "بەرواری لەدایکبوون نییە", Severity.ERROR, "birth")
            if (p.hasBack && p.expiry.isEmpty()) p.flags += Flag("no_exp", "بەرواری بەسەرچوون نییە", Severity.ERROR, "expiry")
            if (p.issue.isNotEmpty() && p.expiry.isNotEmpty() && p.issue >= p.expiry)
                p.flags += Flag("issue_after", "بەرواری دەرچوون دوای بەسەرچوونە", Severity.ERROR, "issue")
            when (p.issueFlag) {
                Assembler.F_COMPUTED -> p.flags += Flag("issue_calc", "بەرواری دەرچوون حیسابکراوە", Severity.INFO, "issue")
                Assembler.F_NEEDS_SCAN -> p.flags += Flag("issue_scan", "بەرواری دەرچوون پێویستی بە سکانە", Severity.WARN, "issue")
                Assembler.F_MISMATCH -> p.flags += Flag("issue_odd", "بەرواری دەرچوون لەگەڵ یاسای ١٠/٦ ساڵ ڕێک نییە", Severity.WARN, "issue")
                Assembler.F_MISSING -> if (p.hasBack) p.flags += Flag("issue_none", "بەرواری دەرچوون نییە", Severity.WARN, "issue")
            }
            if (p.role == Role.CHILD && pesh != null && p.birth.isNotEmpty() && pesh.birth.isNotEmpty() && p.birth < Dates.addYears(pesh.birth, 13))
                p.flags += Flag("child_age", "تەمەنی منداڵ لەگەڵ باوک ناگونجێت", Severity.WARN, "role")
            if (p.sex.isEmpty()) p.flags += Flag("no_sex", "ڕەگەز نییە", Severity.WARN, "sex")
        }
    }
}
