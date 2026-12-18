package com.fawj3.cardreader.core

import kotlin.math.abs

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

        private val SWAPS = mapOf('1' to "7", '7' to "1", '3' to "8", '8' to "30", '5' to "6", '6' to "5", '0' to "8")

        /** The date itself, then every single-digit OCR swap (1↔7, 3↔8, 5↔6, 0↔8) that is still a valid date. */
        fun swapVariants(d: String): List<String> {
            val out = mutableListOf(d)
            for (i in d.indices) for (a in SWAPS[d[i]] ?: continue) {
                val t = d.substring(0, i) + a + d.substring(i + 1)
                if (Dates.parse(t) != null) out += t
            }
            return out
        }

        /**
         * Issue date from the issue-date readings + the expiry/birth rules: adults 10 years, children
         * 6 years (expiry = issue + 6y − 1 day) or capped at age 12 (expiry = birth + 12y − 1 day).
         * A reading that breaks the rule is retried with digit swaps; if still wrong it is kept and
         * marked; if nothing was read it is computed (6y/10y) or left for a scan (age-12 cap).
         */
        fun issueFor(dates: List<String>, expiry: String?, birth: String?): IssueResult {
            val ocr = dates.filter { it.isNotEmpty() && it != expiry && it != birth }.distinct()
            if (expiry.isNullOrEmpty()) return IssueResult(ocr.firstOrNull() ?: "", if (ocr.isNotEmpty()) F_OK else F_MISSING)
            val a10 = Dates.issueFrom(expiry, 10); val a6 = Dates.issueFrom(expiry, 6)
            val cap = !birth.isNullOrEmpty() && Dates.age12Cap(birth) == expiry
            fun fits(d: String) = d == a10 || d == a6 || (cap && d < expiry && d > birth!! && d >= Dates.addYears(expiry, -6))
            ocr.firstOrNull { fits(it) }?.let { return IssueResult(it, F_OK) }
            for (d in ocr) swapVariants(d).drop(1).firstOrNull { fits(it) }?.let { return IssueResult(it, F_OK) }
            if (cap && ocr.isEmpty()) return IssueResult("", F_NEEDS_SCAN)
            ocr.firstOrNull { it < expiry && it > "2010" }?.let { return IssueResult(it, F_MISMATCH) }
            if (cap) return IssueResult("", F_NEEDS_SCAN)
            // minors (under 18 when the card was issued) get 6-year cards
            val ageAtA10 = if (birth.isNullOrEmpty()) null else Dates.parse(a10)?.let { Dates.ageOn(birth, it) }
            val d = if (ageAtA10 != null && ageAtA10 < 18) a6 else a10
            return IssueResult(d, F_COMPUTED)
        }

        /** Rough Latin → Arabic-script spelling for a name known only from the MRZ. */
        fun fromLatin(mrz: String): String {
            var t = mrz.uppercase().replace("KH", "K").replace("X", "")
            val sb = StringBuilder()
            var i = 0
            while (i < t.length) {
                val two = t.substring(i, minOf(t.length, i + 2))
                val m = when (two) { "SH" -> "ش"; "CH" -> "چ"; "ZH" -> "ژ"; "GH" -> "غ"; else -> null }
                if (m != null) { sb.append(m); i += 2; continue }
                val c = t[i]
                sb.append(when (c) {
                    'A' -> if (i == 0) "ئا" else "ا"; 'B' -> "ب"; 'C' -> "ک"; 'D' -> "د"; 'E' -> if (i == 0) "ئە" else "ە"; 'F' -> "ف"; 'G' -> "گ"
                    'H' -> if (i == t.length - 1) "ە" else "ه"; 'I' -> if (i == 0) "ئی" else "ی"; 'J' -> "ج"; 'K' -> "ک"; 'L' -> "ل"; 'M' -> "م"
                    'N' -> "ن"; 'O' -> if (i == 0) "ئۆ" else "ۆ"; 'P' -> "پ"; 'Q' -> "ق"; 'R' -> "ر"; 'S' -> "س"; 'T' -> "ت"
                    'U' -> "و"; 'V' -> "ڤ"; 'W' -> "و"; 'Y' -> "ی"; 'Z' -> "ز"; else -> ""
                })
                i++
            }
            return sb.toString()
        }

        /** Boys born before this date are not counted for the allowance. */
        const val BOYS_FROM = "2009-01-01"
        const val MAX_CHILDREN = 4
    }

    /** Steps 1–4: one Person per card (back + front paired), user edits applied. Also used by guided capture. */
    fun collect(pages: List<PageResult>, personEdits: Map<String, PersonEdit> = emptyMap()): Pair<LinkedHashMap<String, Person>, HashMap<String, MutableSet<Int>>> {
        val people = LinkedHashMap<String, Person>()
        val pagesOf = HashMap<String, MutableSet<Int>>()

        // 1. backs, keyed by NID; keep the read with the most passing checksums
        val backs = HashMap<String, MutableList<Pair<Int, BackRead>>>()
        for (p in pages) for (b in p.backs) {
            val n = b.mrz.nid ?: continue
            backs.getOrPut(n) { mutableListOf() } += p.page to b
        }
        for ((nid, list) in backs) {
            val (page, b) = list.maxBy { (_, r) -> (if (r.mrz.okBirth) 1 else 0) + (if (r.mrz.okExpiry) 1 else 0) + (if (r.fam != null) 1 else 0) + r.dates.size * 0.1 + (if (r.via == "card") 0.5 else 0.0) }
            val reads = listOf(b) + list.map { it.second }.filter { it !== b }
            val birthTxt = reads.firstNotNullOfOrNull { it.birthTxt }.orEmpty()
            val expTxt = reads.firstNotNullOfOrNull { it.expiryTxt }.orEmpty()
            // MRZ (checksum) first; the printed date only when the checksum failed
            var birth = b.mrz.birth.orEmpty(); var expiry = b.mrz.expiry.orEmpty()
            val bFromTxt = !b.mrz.okBirth && birthTxt.isNotEmpty() && birthTxt != birth
            val eFromTxt = !b.mrz.okExpiry && expTxt.isNotEmpty() && expTxt != expiry
            if (bFromTxt) birth = birthTxt
            if (eFromTxt) expiry = expTxt
            val issueC = reads.flatMap { CardReader.issueCandidates(it) }.filter { it != expiry && it != birth }
            val iss = issueFor(issueC, expiry.ifEmpty { null }, birth.ifEmpty { null })
            val fam = b.fam ?: list.firstNotNullOfOrNull { it.second.fam } ?: ""
            val p = Person(nid, birth = birth, sex = b.mrz.sex ?: "", expiry = expiry,
                issue = iss.issue, issueFlag = iss.flag, fam = fam, famRead = fam, mrzName = b.mrz.name ?: "",
                hasBack = true, backPage = page, backBox = b.cardBox, mrzBox = b.mrzBox,
                mrzOk = b.mrz.okBirth && b.mrz.okExpiry, docNo = b.mrz.docNo.orEmpty(), birthTxt = birthTxt, expiryTxt = expTxt)
            if (!b.mrz.okBirth) p.flags += Flag("mrz_birth", if (bFromTxt) "checksumی لەدایکبوون سەرکەوتوو نەبوو — لە دەقی پشتەوە وەرگیرا" else "checksumی لەدایکبوون سەرکەوتوو نەبوو",
                if (bFromTxt) Severity.WARN else Severity.ERROR, "birth")
            if (!b.mrz.okExpiry) p.flags += Flag("mrz_exp", if (eFromTxt) "checksumی بەسەرچوون سەرکەوتوو نەبوو — لە دەقی پشتەوە وەرگیرا" else "checksumی بەسەرچوون سەرکەوتوو نەبوو",
                if (eFromTxt) Severity.WARN else Severity.ERROR, "expiry")
            if (b.mrz.okBirth && birthTxt.isNotEmpty() && birthTxt != birth)
                p.flags += Flag("birth_txt", "لەدایکبوون: MRZ ($birth) ≠ دەقی پشتەوە ($birthTxt)", Severity.WARN, "birth", birthTxt)
            if (b.mrz.okExpiry && expTxt.isNotEmpty() && expTxt != expiry)
                p.flags += Flag("exp_txt", "بەسەرچوون: MRZ ($expiry) ≠ دەقی پشتەوە ($expTxt)", Severity.WARN, "expiry", expTxt)
            if (b.mrz.repaired) p.flags += Flag("mrz_fix", "پیتێکی MRZ بە checksum ڕاستکرایەوە", Severity.INFO)
            if (fam.isEmpty()) p.flags += Flag("no_fam", "ژمارەی خێزانی نەخوێندرایەوە", Severity.ERROR, "fam")
            people[nid] = p
            pagesOf.getOrPut(nid) { mutableSetOf() } += list.map { it.first }
        }

        // 2. pair fronts with backs: doc number → NID (exact, Hamming ≤ 2) → position → names
        val byDoc = people.values.filter { it.docNo.length == 9 }.groupBy { it.docNo }
        val frontOnly = ArrayList<Person>()
        for (pg in pages) for (f in pg.fronts) {
            var key: String? = null
            var how = ""
            f.docNo?.let { d -> byDoc[d]?.singleOrNull { !it.hasFront }?.let { key = it.nid; how = "doc" } }
            if (key == null && people.containsKey(f.nid) && people[f.nid]!!.hasBack) key = f.nid
            if (key == null) {
                val c = people.values.filter { it.hasBack && !it.hasFront && it.nid.length == f.nid.length && Fuzzy.hamming(it.nid, f.nid) <= 2 }
                if (c.size == 1) { key = c[0].nid; how = "ham" }
            }
            if (key == null && people[f.nid]?.hasFront == true) { pagesOf.getOrPut(f.nid) { mutableSetOf() } += pg.page; continue }
            if (key == null) {
                key = f.nid
                people[f.nid] = Person(f.nid).also { frontOnly += it }
            }
            val p = people[key]!!
            pagesOf.getOrPut(key!!) { mutableSetOf() } += pg.page
            if (p.hasFront) continue
            attachFront(p, f, pg.page)
            if (key != f.nid) p.flags += Flag("nid_diff", "ژمارەی ڕووی کارت (${f.nid}) ≠ MRZ (${p.nid})" + if (how == "doc") " — بە ژمارەی بەڵگەنامە جووت کرا" else "",
                Severity.ERROR, "nid", null)
        }
        // 2b. same row on the same page: a back on one side, its front on the other
        val lonelyBacks = { people.values.filter { it.hasBack && !it.hasFront } }
        for (f in frontOnly.toList()) {
            val fb = f.frontBox ?: continue
            val c = lonelyBacks().filter { b ->
                val bb = b.backBox ?: return@filter false
                b.backPage == f.frontPage && abs(bb.cy - fb.cy) < 0.35 * (bb.h + fb.h) / 2 &&
                    bb.h.toDouble() / maxOf(1, fb.h) in 0.75..1.33 && (bb.x1 <= fb.x0 + fb.w * 0.2 || fb.x1 <= bb.x0 + bb.w * 0.2)
            }.minByOrNull { b -> abs(b.backBox!!.cy - fb.cy) + 0.1 * abs(b.backBox!!.cx - fb.cx) } ?: continue
            pairFrontOnly(f, c, people, pagesOf, "pair_pos", "بە شوێن جووت کرا (هەمان ڕیز لە لاپەڕە ${f.frontPage + 1})")
            frontOnly -= f
        }
        // 2c. names: the front's first name agrees with the back's MRZ name (and sex)
        for (f in frontOnly.toList()) {
            if (f.name.isEmpty()) continue
            val c = lonelyBacks().filter { b -> b.mrzName.isNotEmpty() && Translit.mrzAgrees(f.name, b.mrzName) && (f.sex.isEmpty() || b.sex.isEmpty() || f.sex == b.sex) }
            if (c.size != 1) continue
            pairFrontOnly(f, c[0], people, pagesOf, "pair_name", "بە ناو جووت کرا (MRZ ${c[0].mrzName})")
            frontOnly -= f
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
            if (!p.hasFront) p.flags += Flag("no_front", "ڕووی کارت نەدۆزرایەوە", Severity.ERROR, "name")
            if (!p.hasBack) p.flags += Flag("no_back", "پشتی کارتەکە نەدۆزرایەوە (بەروار و MRZ نییە)", Severity.ERROR)
            if (!Regex("^\\d{12}$").matches(p.nid)) p.flags += Flag("nid_len", "ژمارەی نیشتمانی ١٢ ژمارە نییە", Severity.ERROR, "nid")
            val y = p.nid.take(4).toIntOrNull()
            if (y != null && y in 1900..2035 && p.birth.length >= 4 && p.birth.take(4).toInt() != y)
                p.flags += Flag("nid_year", "سەرەتای ژمارە ($y) و ساڵی لەدایکبوون جیاوازن", Severity.INFO, "nid")
        }
        return people to pagesOf
    }

    fun build(
        pages: List<PageResult>,
        personEdits: Map<String, PersonEdit> = emptyMap(),
        familyEdits: Map<String, FamilyEdit> = emptyMap(),
    ): List<Family> {
        val (people, pagesOf) = collect(pages, personEdits)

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
            if (roster != null) applyRoster(f, familyEdits[f.key])
            FamilyRules.fillNames(f, dictionary)
            FamilyRules.checkNames(f, dictionary)
            FamilyRules.children(f)
            Validator.validate(f)
            f.members.sortWith(compareBy<Person> { it.role.ordinal }.thenBy { it.birth })
        }
        return fams.sortedWith(compareBy<Family> { it.key.startsWith("?") }.thenByDescending { it.members.size })
    }

    private fun applyNames(p: Person, f: FrontRead) {
        val off = f.names; val ai = f.namesAi
        if (off == null && ai == null) {
            p.flags += Flag("names_wait", "ناوەکان هێشتا نەخوێندراونەتەوە", Severity.WARN, "name"); return
        }
        // first name: the reading that agrees with the MRZ wins; then the preferred engine
        fun ok(n: FrontNames?) = n != null && n.name.isNotBlank() && p.mrzName.isNotEmpty() && Translit.mrzAgrees(CardText.normalizeName(n.name), p.mrzName)
        val main: FrontNames = when {
            ok(ai) && !ok(off) -> ai!!
            ok(off) && !ok(ai) -> off!!
            ai != null && ai.name.isNotBlank() && (preferAi || off == null || off.name.isBlank()) -> ai
            off != null -> off
            else -> ai!!
        }
        val other = if (main === ai) off else ai
        fun pick(sel: (FrontNames) -> String) = CardText.normalizeName(sel(main)).ifEmpty { other?.let { CardText.normalizeName(sel(it)) }.orEmpty() }
        p.name = Translit.fixLeadingHamza(pick { it.name }, p.mrzName)
        p.father = pick { it.father }
        p.grand = pick { it.grand }
        p.mother = pick { it.mother }
        p.motherFather = pick { it.motherFather }
        p.ocrName = listOf(p.name, p.father, p.grand).filter { it.isNotEmpty() }.joinToString(" ")
        p.nameEngine = main.engine
        val sex = main.sex ?: other?.sex
        if (p.sex.isEmpty() && sex != null) p.sex = sex
        else if (sex != null && p.sex.isNotEmpty() && sex != p.sex)
            p.flags += Flag("sex_diff", "ڕەگەز لە ڕوو و پشتی کارت جیاوازە", Severity.WARN, "sex")
        if (main.engine == "tesseract")
            p.flags += Flag("names_offline", "ناو بە خوێندنەوەی ئۆفلاین", Severity.INFO, "name")
        if (f.aiStatus.values.any { it == "fail" })
            p.flags += Flag("ai_fail", "Gemini دوای دووبارەکردنەوەش ناوێکی نەخوێندەوە: " + f.aiStatus.filterValues { it == "fail" }.keys.joinToString("، "), Severity.WARN, "name")
    }

    /**
     * Roster (§4): the person whose NID is on the roster is the peshmerga; his name is the roster
     * name (first/father/grandfather = first three words), OCR kept as information only.
     * When no NID matches, a roster entry picked by the user is used.
     */
    private fun applyRoster(f: Family, fe: FamilyEdit?) {
        val r = roster ?: return
        val pesh = f.peshmerga
        var info = pesh?.let { r.byNid(it.nid) } ?: f.members.firstNotNullOfOrNull { r.byNid(it.nid) }
        if (info == null && !fe?.rosterNid.isNullOrEmpty()) { info = r.byNid(fe!!.rosterNid); f.infoPicked = info != null }
        if (info == null) {
            f.info = pesh?.let { r.match(it) }
            if (f.info == null && pesh != null)
                f.flags += Flag("not_in_list", "پێشمەرگە لە لیستدا نییە", Severity.WARN, "roster")
            else if (f.info != null) f.flags += Flag("list_by_name", "لە لیست بە ناو دۆزرایەوە (ژمارەی نیشتمانی جیاوازە)", Severity.WARN, "roster")
        } else f.info = info
        val i = f.info ?: return
        if (f.upn.isEmpty()) f.upn = i.upn
        if (f.mobile.isEmpty()) f.mobile = i.mobile
        if (pesh == null || (r.byNid(pesh.nid) == null && !f.infoPicked)) return
        val w = CardText.normalizeName(i.name).split(' ').filter { it.isNotEmpty() }
        if (w.isEmpty()) return
        val ocr = listOf(pesh.name, pesh.father, pesh.grand).filter { it.isNotEmpty() }.joinToString(" ")
        if ("name" !in pesh.edited) pesh.name = w[0]
        if ("father" !in pesh.edited && w.size > 1) pesh.father = w[1]
        if ("grand" !in pesh.edited && w.size > 2) pesh.grand = w[2]
        pesh.nameEngine = "roster"
        pesh.nameStatus["roster"] = '✔'
        pesh.flags.removeAll { it.code == "names_wait" }
        if (ocr.isNotEmpty() && !Fuzzy.same(ocr, w.take(3).joinToString(" ")))
            pesh.flags += Flag("roster_name", "ناو لە لیستەوە؛ OCR خوێندبوویەوە: «$ocr»", Severity.INFO, "name")
    }

    private fun attachFront(p: Person, f: FrontRead, page: Int) {
        p.hasFront = true; p.frontNid = f.nid; p.frontPage = page; p.frontBox = f.cardBox; p.nameBox = f.nameBox
        p.frontDocNo = f.docNo.orEmpty()
        applyNames(p, f)
    }

    private fun pairFrontOnly(f: Person, back: Person, people: MutableMap<String, Person>, pagesOf: MutableMap<String, MutableSet<Int>>, code: String, msg: String) {
        mergeInto(f, back)
        back.flags.removeAll { it.code == "merged" }
        back.flags += Flag(code, msg, Severity.WARN, "nid")
        if (f.nid != back.nid) back.flags += Flag("nid_diff", "ژمارەی ڕووی کارت (${f.nid}) ≠ MRZ (${back.nid})", Severity.ERROR, "nid")
        people.remove(f.nid)
        pagesOf.getOrPut(back.nid) { mutableSetOf() } += pagesOf[f.nid].orEmpty()
    }

    private fun mergeInto(src: Person, dst: Person) {
        if (!dst.hasFront && src.hasFront) {
            dst.hasFront = true; dst.name = src.name; dst.father = src.father; dst.grand = src.grand
            dst.mother = src.mother; dst.motherFather = src.motherFather; dst.nameEngine = src.nameEngine
            dst.frontPage = src.frontPage; dst.frontBox = src.frontBox; dst.nameBox = src.nameBox; dst.frontNid = src.frontNid
            dst.frontDocNo = src.frontDocNo; dst.ocrName = src.ocrName
            if (dst.sex.isEmpty()) dst.sex = src.sex
            dst.flags.removeAll { it.code == "no_front" || it.code == "names_wait" }
            dst.flags += src.flags.filter { it.field == "name" || it.code.startsWith("dict_") || it.code == "names_offline" }
        }
        if (!dst.hasBack && src.hasBack) {
            dst.hasBack = true; dst.birth = src.birth; dst.sex = src.sex.ifEmpty { dst.sex }; dst.expiry = src.expiry
            dst.issue = src.issue; dst.issueFlag = src.issueFlag; dst.fam = src.fam; dst.famRead = src.famRead
            dst.mrzName = src.mrzName; dst.backPage = src.backPage; dst.backBox = src.backBox; dst.mrzBox = src.mrzBox
            dst.mrzOk = src.mrzOk; dst.docNo = src.docNo; dst.birthTxt = src.birthTxt; dst.expiryTxt = src.expiryTxt
            dst.flags.removeAll { it.code == "no_back" }
            dst.flags += src.flags.filter { it.code.startsWith("mrz") || it.code == "no_fam" || it.code == "birth_txt" || it.code == "exp_txt" }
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
