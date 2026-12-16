package krd.fawj3.callerid

/**
 * Excel / CSV → people: finds the header row and the columns by name, matches each row
 * (UPN → phone → زنجیرە → name) and builds a preview of the changes before anything is saved.
 */
object ExcelSync {
    /** field key → full Kurdish label */
    val LABELS = linkedMapOf(
        "subAmount" to "ئابوونە", "subStatus" to "باری ئابوونە", "subMonth" to "مانگی کۆتایی ئابوونە",
        "salary" to "مووچە", "name" to "ناو", "z" to "زنجیرە", "rank" to "پلە", "workplace" to "شوێنکار",
        "sariya" to "سریە", "phone" to "ژمارەی مۆبایل", "upn" to "UPN", "unit" to "یەکە",
        "residence" to "شوێنی نیشتەجێبوون", "group" to "گروپ", "wife" to "هاوسەر", "children" to "منداڵ",
    )

    private val SYN: Map<String, List<String>> = mapOf(
        "subAmount" to listOf("ئابوونە", "ئابونە", "ئابوونه", "اشتراك", "الاشتراك", "اشتراک", "subscription", "sub"),
        "subStatus" to listOf("بار", "باری ئابوونە", "دۆخ", "دۆخی ئابوونە", "دراوە/نەدراوە", "دراوە", "حالة", "الحالة", "حالة الاشتراك", "status", "paid"),
        "subMonth" to listOf("مانگ", "مانگی کۆتایی ئابوونە", "مانگی کۆتایی", "دوایین مانگ", "شهر", "الشهر", "month", "last month"),
        "salary" to listOf("مووچە", "موچە", "مووچه", "راتب", "الراتب", "salary"),
        "name" to listOf("ناو", "ناوی چواری", "ناوی سیانی", "ناوی تەواو", "الاسم", "اسم", "الاسم الرباعي", "name", "full name"),
        "z" to listOf("زنجیرە", "ز", "ت", "تسلسل", "التسلسل", "ز.", "no"),
        "rank" to listOf("پلە", "پله", "الرتبة", "رتبة", "rank"),
        "workplace" to listOf("شوێنکار", "شوێن", "شوێنی کار", "مكان العمل", "مكان", "workplace"),
        "sariya" to listOf("سریە", "سرية", "السرية", "سریه"),
        "phone" to listOf("ژمارەی مۆبایل", "مۆبایل", "موبایل", "ژمارەی تەلەفۆن", "هاتف", "الهاتف", "رقم الهاتف", "موبايل", "رقم", "mobile", "phone", "tel"),
        "upn" to listOf("upn", "الرقم الموحد", "موحد", "رقم الموحد", "یو پی ئێن"),
        "unit" to listOf("یەکە", "الوحدة", "وحدة", "unit"),
        "residence" to listOf("شوێنی نیشتەجێبوون", "نیشتەجێ", "نیشتەجێبوون", "السكن", "العنوان", "residence"),
        "group" to listOf("گروپ", "گرووپ", "مجموعة", "group"),
        "wife" to listOf("هاوسەر", "زوجة", "الزوجة", "wife"),
        "children" to listOf("منداڵ", "مندال", "اطفال", "الاطفال", "أطفال", "children"),
    ).mapValues { (_, v) -> v.map { normH(it) }.distinct() }

    /** Header text normalised: no spaces / punctuation, ی/ي, ک/ك, ە/ه, ٠-٩ = 0-9. */
    fun normH(s: String): String = normText(s).replace(" ", "")

    /** Same normalisation for names, but words kept apart. */
    fun normText(s: String): String {
        val sb = StringBuilder()
        for (ch0 in s.lowercase()) {
            val ch = when (ch0) {
                'ي', 'ى' -> 'ی'
                'ك' -> 'ک'; 'ه', 'ة' -> 'ە'; 'أ', 'إ', 'آ' -> 'ا'
                in '٠'..'٩' -> '0' + (ch0 - '٠')
                in '۰'..'۹' -> '0' + (ch0 - '۰')
                '‌', '‍', '‏', '‎', 'ـ' -> continue
                else -> ch0
            }
            sb.append(if (ch.isLetterOrDigit() || ch == '/') ch else ' ')
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    class Detection(val sheet: Table.Sheet, val headerRow: Int, val cols: Map<String, Int>) {
        fun header(i: Int) = sheet.rows.getOrNull(headerRow)?.getOrNull(i).orEmpty()
    }

    /** best field for one header cell, with a score (exact > longer synonym) */
    private fun candidates(header: String, remembered: Map<String, String>): List<Pair<String, Int>> {
        val h = normH(header)
        if (h.isEmpty()) return emptyList()
        val out = ArrayList<Pair<String, Int>>()
        for ((f, syns) in SYN) {
            if (remembered[f] == h) { out += f to 10_000; continue }
            var best = 0
            for (s in syns) {
                if (s == h) best = maxOf(best, 1000 + s.length)
                else if (s.length >= 3 && h.contains(s)) best = maxOf(best, s.length * 10)
            }
            if (best > 0) out += f to best
        }
        return out
    }

    fun detect(sheet: Table.Sheet, remembered: Map<String, String>): Detection? {
        var bestRow = -1; var bestScore = 0
        for (r in 0 until minOf(15, sheet.rows.size)) {
            val score = sheet.rows[r].count { candidates(it, remembered).isNotEmpty() }
            if (score > bestScore) { bestScore = score; bestRow = r }
        }
        if (bestRow < 0 || bestScore < 2) return null
        return Detection(sheet, bestRow, assign(sheet.rows[bestRow], remembered))
    }

    /** each field gets at most one column and each column at most one field, best score first */
    fun assign(header: List<String>, remembered: Map<String, String>): Map<String, Int> {
        val all = header.flatMapIndexed { i, h -> candidates(h, remembered).map { Triple(i, it.first, it.second) } }
            .sortedByDescending { it.third }
        val cols = LinkedHashMap<String, Int>(); val used = HashSet<Int>()
        for ((i, f, _) in all) if (f !in cols && i !in used) { cols[f] = i; used += i }
        return cols
    }

    // ---------- plan ----------
    class Change(val field: String, val old: String, val new: String)
    class RowPlan(
        val sheet: String, val excelRow: Int, val values: Map<String, String>,
        val contactId: String?, val matchedBy: String, val changes: List<Change>, val statusCol: Boolean = false,
    ) {
        val label get() = values["name"].orEmpty().ifBlank { values["phone"].orEmpty().ifBlank { values["upn"].orEmpty() } }
        fun validPhones() = phonesOf(values["phone"].orEmpty()).filter { valid(it) }
    }
    class Plan(val detections: List<Detection>, val rows: List<RowPlan>) {
        val matched get() = rows.filter { it.contactId != null }
        val changed get() = matched.filter { it.changes.isNotEmpty() }
        val unmatched get() = rows.filter { it.contactId == null }
        val addable get() = unmatched.filter { it.validPhones().isNotEmpty() && it.values["name"].orEmpty().isNotBlank() }
    }

    fun phonesOf(cell: String): List<String> =
        cell.split(Regex("[,،/;|\\n]+")).map { p -> (if (p.trim().startsWith("+")) "+" else "") + ContactRepo.digits(p) }
            .filter { ContactRepo.norm(it).length >= 7 }
            .map { if (it.length == 10 && it.startsWith("7")) "0$it" else it }

    fun valid(p: String) = Regex("^07\\d{9}$").matches(p) || Regex("^(\\+|00)9647\\d{9}$").matches(p)

    /** «دراوە / نەدراوە» written in the ئابوونە column → status, not amount */
    private fun looksLikeStatus(v: String): Boolean {
        if (ContactRepo.digits(v).isNotEmpty()) return false
        return Contact("", emptyList(), subStatus = v).subPaid() != null
    }

    fun plan(sheets: List<Table.Sheet>, people: List<Contact>, remembered: Map<String, String>, manual: Map<String, Detection> = emptyMap()): Plan {
        val dets = sheets.mapNotNull { manual[it.name] ?: detect(it, remembered) }
        val pool = people.filter { !it.deleted }
        val byUpn = HashMap<String, MutableList<Contact>>(); val byPhone = HashMap<String, MutableList<Contact>>()
        val byZ = HashMap<String, MutableList<Contact>>(); val byName = HashMap<String, MutableList<Contact>>()
        for (c in pool) {
            ContactRepo.digits(c.upn).takeIf { it.isNotEmpty() }?.let { byUpn.getOrPut(it) { ArrayList() } += c }
            c.phones.map { ContactRepo.norm(it) }.filter { it.length >= 7 }.distinct().forEach { byPhone.getOrPut(it) { ArrayList() } += c }
            ContactRepo.digits(c.z).takeIf { it.isNotEmpty() }?.let { byZ.getOrPut(it) { ArrayList() } += c }
            normText(c.name).takeIf { it.isNotEmpty() }?.let { byName.getOrPut(it) { ArrayList() } += c }
        }
        // working copies so several rows for one person show the right "old" value
        val work = HashMap<String, Contact>()
        val rows = ArrayList<RowPlan>()
        for (d in dets) {
            if (d.cols.keys.none { it != "name" && it != "phone" && it != "upn" && it != "z" }) continue
            val cols = if (isCounter(d)) d.cols - "z" else d.cols
            for (r in d.headerRow + 1 until d.sheet.rows.size) {
                val row = d.sheet.rows[r]
                val values = cols.mapValues { (_, i) -> row.getOrNull(i).orEmpty().trim() }.filterValues { it.isNotEmpty() }
                if (values.isEmpty()) continue
                // match UPN → phone → زنجیرە → name
                var by = ""
                val hit: Contact? = run {
                    values["upn"]?.let { ContactRepo.digits(it) }?.takeIf { it.isNotEmpty() }?.let { byUpn[it]?.singleOrNull() }?.also { by = "UPN" }
                        ?: phonesOf(values["phone"].orEmpty()).firstNotNullOfOrNull { byPhone[ContactRepo.norm(it)]?.let { l -> pickByName(l, values["name"]) } }?.also { by = "ژمارەی مۆبایل" }
                        ?: values["z"]?.let { ContactRepo.digits(it) }?.takeIf { it.isNotEmpty() }?.let { byZ[it]?.singleOrNull() }
                            ?.takeIf { c -> values["name"].isNullOrBlank() || sameName(c.name, values["name"]!!) }?.also { by = "زنجیرە" }
                        ?: values["name"]?.let { findByName(it, byName, pool) }?.also { by = "ناو" }
                }
                if (hit == null) { rows += RowPlan(d.sheet.name, r + 1, values, null, "", emptyList(), "subStatus" in d.cols); continue }
                val c = work.getOrPut(hit.id) { hit.copy() }
                val sc = "subStatus" in d.cols
                rows += RowPlan(d.sheet.name, r + 1, values, hit.id, by, applyValues(c, values, sc), sc)
            }
        }
        return Plan(dets, rows)
    }

    /** a زنجیرە / ت column that just counts 1, 2, 3 … is a row number, not the person's number */
    private fun isCounter(d: Detection): Boolean {
        val i = d.cols["z"] ?: return false
        val nums = (d.headerRow + 1 until d.sheet.rows.size).mapNotNull { ContactRepo.digits(d.sheet.rows[it].getOrNull(i).orEmpty()).toLongOrNull() }
        if (nums.size < 3) return false
        val steps = nums.zipWithNext().count { (a, b) -> b == a + 1 }
        return steps >= (nums.size - 1) * 0.8 && nums.first() <= 2
    }

    private fun pickByName(list: List<Contact>, name: String?): Contact? {
        if (list.size == 1) return list[0]
        if (name.isNullOrBlank()) return null
        return list.filter { sameName(it.name, name) }.singleOrNull()
    }

    private fun tokens(s: String) = normText(s).split(' ').filter { it.isNotEmpty() }

    /** equal, or one name is the start of the other (3-part vs 4-part name) */
    fun sameName(a: String, b: String): Boolean {
        val x = tokens(a); val y = tokens(b)
        if (x.isEmpty() || y.isEmpty()) return false
        if (x == y) return true
        val (s, l) = if (x.size <= y.size) x to y else y to x
        return s.size >= 3 && l.take(s.size) == s
    }

    private fun findByName(name: String, byName: Map<String, List<Contact>>, pool: List<Contact>): Contact? {
        byName[normText(name)]?.let { return it.singleOrNull() }
        if (tokens(name).size < 3) return null
        return pool.filter { sameName(it.name, name) }.singleOrNull()
    }

    /** Puts each value in its field on c; returns what changed. Edited people keep their own details, only money fields change. */
    private fun applyValues(c: Contact, v: Map<String, String>, hasStatusCol: Boolean): List<Change> {
        val out = ArrayList<Change>()
        fun set(field: String, old: String, new: String, setter: (String) -> Unit) {
            if (new.isBlank()) return
            val same = if (field == "salary" || field == "subAmount") ContactRepo.digits(old) == ContactRepo.digits(new) && ContactRepo.digits(new).isNotEmpty() || old.trim() == new.trim()
            else normText(old) == normText(new)
            if (same) return
            out += Change(field, old, new); setter(new)
        }
        v["salary"]?.let { n -> set("salary", c.salary, n) { c.salary = it } }
        v["subAmount"]?.let { n ->
            if (looksLikeStatus(n) && !hasStatusCol) set("subStatus", c.subStatus, n) { c.subStatus = it }
            else set("subAmount", c.subAmount, n) { c.subAmount = it }
        }
        v["subStatus"]?.let { n -> set("subStatus", c.subStatus, n) { c.subStatus = it } }
        v["subMonth"]?.let { n -> set("subMonth", c.subMonth, n) { c.subMonth = it } }
        if (c.edited) return out
        v["rank"]?.let { n -> set("rank", c.rank, n) { c.rank = it } }
        v["workplace"]?.let { n -> set("workplace", c.workplace, n) { c.workplace = it } }
        v["sariya"]?.let { n -> set("sariya", c.sariya, n) { c.sariya = it } }
        v["unit"]?.let { n -> set("unit", c.unit, n) { c.unit = it } }
        v["residence"]?.let { n -> set("residence", c.residence, n) { c.residence = it } }
        v["group"]?.let { n -> set("group", c.group, n) { c.group = it } }
        // زنجیرە is only filled in when empty (a «ت» column is often just a row counter)
        if (c.z.isBlank()) v["z"]?.let { n -> ContactRepo.digits(n).takeIf { it.isNotEmpty() }?.let { d -> set("z", c.z, d) { c.z = it } } }
        v["upn"]?.let { n -> ContactRepo.digits(n).takeIf { it.length >= 6 }?.let { d -> set("upn", c.upn, d) { c.upn = it } } }
        v["wife"]?.let { n -> ContactRepo.digits(n).toIntOrNull()?.let { d -> set("wife", c.wife.toString(), d.toString()) { c.wife = d } } }
        v["children"]?.let { n -> ContactRepo.digits(n).toIntOrNull()?.let { d -> set("children", c.children.toString(), d.toString()) { c.children = d } } }
        v["phone"]?.let { cell ->
            val add = phonesOf(cell).filter { p -> valid(p) && c.phones.none { ContactRepo.norm(it) == ContactRepo.norm(p) } }
            if (add.isNotEmpty()) { out += Change("phone", c.phones.joinToString(", "), (c.phones + add).joinToString(", ")); c.phones = c.phones + add }
        }
        return out
    }

    data class Result(val added: Int, val updated: Int, val unchanged: Int, val skipped: Int)

    /** Saves the plan; addNew = unmatched rows with a valid phone become new people. */
    fun commit(ctx: android.content.Context, plan: Plan, addNew: Boolean): Result {
        var added = 0
        val updatedIds = HashSet<String>()
        ContactRepo.modify(ctx) { list ->
            val byId = list.associateBy { it.id }
            for (rp in plan.changed) {
                val c = byId[rp.contactId] ?: continue
                applyValues(c, rp.values, rp.statusCol)
                updatedIds += c.id
            }
            if (addNew) for (rp in plan.addable) {
                val v = rp.values
                val c = Contact(v["name"]!!.trim(), rp.validPhones(), userAdded = true)
                applyValues(c, v - "phone", rp.statusCol)
                list += c; added++
            }
        }
        val unchanged = plan.matched.count { it.changes.isEmpty() }
        val skipped = plan.unmatched.size - added
        return Result(added, updatedIds.size, unchanged, skipped)
    }
}
