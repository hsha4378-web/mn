package com.fawj3.cardreader.core

import com.fawj3.cardreader.export.UpnInfo

/** Kurdish/Arabic-normalized text for search: ي/ى→ی, ك→ک, ة/ه/ھ→ە, أإآ→ا, no spaces, no diacritics, ASCII digits. */
object KuNorm {
    fun norm(s: String): String = buildString {
        for (c in CardText.asciiDigits(s).lowercase()) when (c) {
            'ي', 'ى', 'ئ' -> append('ی')
            'ك' -> append('ک')
            'ة', 'ه', 'ھ' -> append('ە')
            'أ', 'إ', 'آ', 'ٱ' -> append('ا')
            'ؤ' -> append('و')
            '\u0640' -> {}                                   // tatweel
            in '\u064B'..'\u065F', '\u0670' -> {}            // harakat
            else -> if (!c.isWhitespace() && c != '\u200C' && c != '\u200F' && c != '\u200E') append(c)
        }
    }
}

object RosterSearch {
    /** Name (normalized, partial), UPN or NID. Empty query → everything. */
    fun search(entries: List<UpnInfo>, query: String): List<UpnInfo> {
        val q = KuNorm.norm(query)
        if (q.isEmpty()) return entries
        // every word of the query must be found in the name (order free), or the whole query in UPN / NID
        val words = query.trim().split(Regex("\\s+")).map { KuNorm.norm(it) }.filter { it.isNotEmpty() }
        return entries.filter { e ->
            val n = KuNorm.norm(e.name)
            words.all { n.contains(it) } || n.contains(q) || KuNorm.norm(e.upn).contains(q) || e.nid.contains(q)
        }
    }
}

enum class SlotRole(val code: String, val ku: String) {
    PESH("s", "پێشمەرگە"), WIFE("w", "هاوسەر"), CHILD("c", "منداڵ");
    val role get() = when (this) { PESH -> Role.PESHMERGA; WIFE -> Role.WIFE; CHILD -> Role.CHILD }
    companion object { fun of(c: String) = entries.firstOrNull { it.code == c } ?: CHILD }
}

/** One card (person) inside a peshmerga's profile. [read] holds the back and/or front as read. */
data class GuidedSlot(
    val id: Long = 0,
    val upn: String,
    val role: SlotRole,
    val order: Int,
    val frontPath: String = "",
    val backPath: String = "",
    val back: BackRead? = null,
    val front: FrontRead? = null,
    /** Values typed by the user: name, father, grand, mother, motherFather, birth, sex, issue, expiry, fam. */
    val edits: Map<String, String> = emptyMap(),
) {
    val nid: String get() = back?.mrz?.nid ?: front?.nid.orEmpty()
    val sides get() = (if (back != null) 1 else 0) + (if (front != null) 1 else 0)
    /** «منداڵ ٢» … */
    fun label(index: Int) = if (role == SlotRole.CHILD) "${role.ku} ${Guided.kuNum(index + 1)}" else if (role == SlotRole.WIFE && index > 0) "${role.ku} ${Guided.kuNum(index + 1)}" else role.ku
}

data class GuidedProfile(val upn: String, val setupDone: Boolean = false, val marriageDate: String = "", val contractNo: String = "", val mobile: String = "")

object Guided {
    enum class State { NOT_STARTED, INCOMPLETE, COMPLETE }

    fun kuNum(n: Int) = n.toString().map { "٠١٢٣٤٥٦٧٨٩"[it - '0'] }.joinToString("")

    /** Pesh (always) + N wives + N children, in this order. */
    fun setupSlots(upn: String, wives: Int, children: Int): List<GuidedSlot> =
        listOf(GuidedSlot(upn = upn, role = SlotRole.PESH, order = 0)) +
            (0 until wives).map { GuidedSlot(upn = upn, role = SlotRole.WIFE, order = 1 + it) } +
            (0 until children).map { GuidedSlot(upn = upn, role = SlotRole.CHILD, order = 10 + it) }

    fun newChild(upn: String, slots: List<GuidedSlot>) =
        GuidedSlot(upn = upn, role = SlotRole.CHILD, order = (slots.filter { it.role == SlotRole.CHILD }.maxOfOrNull { it.order } ?: 9) + 1)

    fun newWife(upn: String, slots: List<GuidedSlot>) =
        GuidedSlot(upn = upn, role = SlotRole.WIFE, order = (slots.filter { it.role == SlotRole.WIFE }.maxOfOrNull { it.order } ?: 0) + 1)

    /** Sides taken / sides needed (2 per slot). */
    fun progress(slots: List<GuidedSlot>) = slots.sumOf { it.sides } to slots.size * 2

    fun state(p: GuidedProfile?, slots: List<GuidedSlot>): State {
        val (done, total) = progress(slots)
        return when {
            p?.setupDone != true || done == 0 -> State.NOT_STARTED
            done < total -> State.INCOMPLETE
            else -> State.COMPLETE
        }
    }

    // ------------------------------------------------------------------ capture checks
    const val ERR_MRZ = "MRZ نەخوێندرایەوە — دووبارە بگرە، ڕووناکی زیاد بکە"
    const val ERR_PAIR = "ئەم ڕووە هی ئەم پشتە نییە"
    const val ERR_WRONG_SIDE_BACK = "ئەمە ڕووی کارتە — پشتی کارت بگرە"
    const val ERR_WRONG_SIDE_FRONT = "ئەمە پشتی کارتە — ڕووی کارت بگرە"
    const val ERR_NOTHING = "کارت نەخوێندرایەوە — دووبارە بگرە"
    fun errNotPesh(rosterName: String) = "ئەم کارتە هی $rosterName نییە"
    fun errDuplicate(where: String) = "ئەم کارتە پێشتر تۆمار کراوە: $where"

    /** A back is accepted only when every MRZ checksum passes and the NID was read. */
    fun acceptBack(b: BackRead): String? =
        if (b.mrz.nid != null && Regex("^\\d{12}$").matches(b.mrz.nid) && b.mrz.okDoc && b.mrz.okBirth && b.mrz.okExpiry) null else ERR_MRZ

    /** Front against an existing back: NID and doc number must be the same card. */
    fun frontMatchesBack(f: FrontRead, b: BackRead?): String? {
        if (b == null) return null
        val nidOk = f.nid == b.mrz.nid
        val docOk = f.docNo == null || b.mrz.docNo == null || f.docNo == b.mrz.docNo
        return if (nidOk && docOk) null else ERR_PAIR
    }

    /** Peshmerga slot: the card NID must be the roster NID. */
    fun checkPesh(slotRole: SlotRole, cardNid: String, roster: UpnInfo?): String? =
        if (slotRole == SlotRole.PESH && roster != null && roster.nid.isNotEmpty() && cardNid.isNotEmpty() && cardNid != roster.nid) errNotPesh(roster.name) else null

    /** The same NID cannot be in two slots / two profiles. Returns the other slot. */
    fun duplicate(nid: String, slotId: Long, all: List<GuidedSlot>): GuidedSlot? =
        if (nid.isEmpty()) null else all.firstOrNull { it.id != slotId && it.nid == nid }

    // ------------------------------------------------------------------ family
    private fun first(s: String) = s.trim().split(' ').firstOrNull().orEmpty()

    /**
     * Builds the family of one profile with what is already known:
     *  - peshmerga: NID must be the roster NID; name always from the roster
     *  - wife: family number should be the peshmerga's; her first name is the children's expected mother
     *  - child: father = peshmerga first name, grandfather = peshmerga father; only the first name is read
     * Children rules (6-year validity / age-12 cap, ✔ ⚠ ✘, allowance count) are the v2 rules.
     */
    fun family(info: UpnInfo, profile: GuidedProfile?, slots: List<GuidedSlot>, dict: NameDictionary? = null, preferAi: Boolean = true): Family {
        val asm = Assembler(dict, preferAi, null)
        val members = ArrayList<Person>()
        val ocrFather = java.util.IdentityHashMap<Person, String>()   // Person is a mutable data class: no hash keys
        for (s in slots.sortedBy { it.order }) {
            if (s.back == null && s.front == null) continue
            val page = PageResult(s.order, listOfNotNull(s.back), listOfNotNull(s.front), 0)
            val nid = s.nid
            val edits = if (s.edits.isEmpty()) emptyMap() else mapOf(nid to PersonEdit(nid, s.edits.filterKeys { it != "fam" }))
            val (people, _) = asm.collect(listOf(page), edits)
            val p = people[nid] ?: people.values.firstOrNull() ?: continue
            s.edits["fam"]?.let { p.fam = it; p.edited += "fam" }
            p.role = s.role.role
            p.backPage = if (s.back != null) s.order else -1
            p.frontPage = if (s.front != null) s.order else -1
            ocrFather[p] = p.father
            members += p
        }
        val pesh = members.firstOrNull { it.role == Role.PESHMERGA }
        val key = pesh?.fam?.ifEmpty { null } ?: ("upn:" + info.upn)
        val f = Family(key, members, profile?.marriageDate.orEmpty(), profile?.contractNo.orEmpty(), info.upn,
            profile?.mobile?.ifEmpty { null } ?: info.mobile, info = info)

        // peshmerga: roster decides
        if (pesh != null) {
            if (info.nid.isNotEmpty() && pesh.nid != info.nid)
                pesh.flags += Flag("pesh_nid", errNotPesh(info.name), Severity.ERROR, "nid")
            val w = CardText.normalizeName(info.name).split(' ').filter { it.isNotEmpty() }
            if (w.isNotEmpty()) {
                val ocr = listOf(pesh.name, pesh.father, pesh.grand).filter { it.isNotEmpty() }.joinToString(" ")
                if ("name" !in pesh.edited) pesh.name = w[0]
                if ("father" !in pesh.edited && w.size > 1) pesh.father = w[1]
                if ("grand" !in pesh.edited && w.size > 2) pesh.grand = w[2]
                pesh.nameEngine = "roster"; pesh.nameStatus["roster"] = '✔'
                pesh.flags.removeAll { it.code == "names_wait" || it.code == "names_offline" }
                if (ocr.isNotEmpty() && !Fuzzy.same(ocr, w.take(3).joinToString(" ")))
                    pesh.flags += Flag("roster_name", "ناو لە لیستەوە؛ OCR خوێندبوویەوە: «$ocr»", Severity.INFO, "name")
            }
        }
        val pFirst = pesh?.firstName.orEmpty()
        val pFather = first(pesh?.father.orEmpty())
        val pFam = pesh?.fam.orEmpty()
        for (p in members) {
            if (p === pesh) continue
            if (pFam.isNotEmpty() && p.fam.isNotEmpty() && p.fam != pFam)
                p.flags += Flag("fam_other", "ژمارەی خێزانی جیاوازە (${p.fam})" + if (p.role == Role.WIFE) " — لەوانەیە تازە زەواجی کردبێت" else "",
                    if (p.role == Role.WIFE) Severity.WARN else Severity.ERROR, "fam")
            if (p.role != Role.CHILD) continue
            // father / grandfather from the peshmerga; only the child's first name comes from the card
            val readFather = first(ocrFather[p].orEmpty())
            if (pFirst.isNotEmpty()) {
                if ("father" !in p.edited) p.father = pFirst
                if ("grand" !in p.edited && pFather.isNotEmpty()) p.grand = pFather
                if (readFather.isNotEmpty() && !Fuzzy.close(readFather, pFirst))
                    p.flags += Flag("not_child", "ئەم کارتە منداڵی ئەم پێشمەرگەیە نییە؟ (باوک: «$readFather»)", Severity.ERROR, "father")
            }
        }
        f.newlyMarried = members.any { it.role == Role.WIFE && it.fam.isNotEmpty() && pFam.isNotEmpty() && it.fam != pFam }
        FamilyRules.fillNames(f, dict)
        FamilyRules.checkNames(f, dict)
        FamilyRules.children(f)
        Validator.validate(f)
        f.members.sortWith(compareBy<Person> { it.role.ordinal }.thenBy { it.birth })
        return f
    }

    /** Any ✘ in a family: ERROR flags or a ✘ field / name status. */
    fun hasErrors(f: Family) = f.flags.any { it.severity == Severity.ERROR } ||
        f.members.any { p -> p.flags.any { it.severity == Severity.ERROR } || '✘' in p.fieldStatus.values || '✘' in p.nameStatus.values }

    fun fileName(info: UpnInfo) = ((if (info.zNo.isNotEmpty()) "ز" + info.zNo else info.upn) + " - " + info.name + " - کارتەکان.pdf").replace(Regex("[/\\\\:*?\"<>|]"), " ")
}
