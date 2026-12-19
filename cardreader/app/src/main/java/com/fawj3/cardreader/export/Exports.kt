package com.fawj3.cardreader.export

import com.fawj3.cardreader.core.Dates
import com.fawj3.cardreader.core.Family
import com.fawj3.cardreader.core.PageResult
import com.fawj3.cardreader.core.Person
import com.fawj3.cardreader.core.Role
import com.fawj3.cardreader.core.contractDigits
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

object Headers {
    val EMPLOYEE = listOf("UPN *", "ناوی کارمەند", "ژمارەی کارتی نیشتمانی", "الرقم العائلی", "مۆبایل",
        "ڕۆژی دەرچوونی کارت", "مانگی دەرچوونی کارت", "ساڵی دەرچوونی کارت",
        "ڕۆژی بەسەرچوونی کارت", "مانگی بەسەرچوونی کارت", "ساڵی بەسەرچوونی کارت")
    val SPOUSE = listOf("UPN *", "ناوی کارمەند", "ناوی هاوسەر *", "پیشەی هاوسەر", "ڕەگەزنامە", "وەزارەتی هاوسەر",
        "فەرمانگەی هاوسەر", "ڕۆژی هاوسەرگیری", "مانگی هاوسەرگیری", "ساڵی هاوسەرگیری",
        "ژمارەی گرێبەستی هاوسەرگیری", "ژمارەی کارتی نیشتمانی", "الرقم العائلی")
    val CHILDREN = listOf("UPN *", "ناوی کارمەند", "ناوی منداڵ *", "ڕەگەز *", "ڕۆژی لەدایکبوون *", "مانگی لەدایکبوون *",
        "ساڵی لەدایکبوون *", "دۆخ", "ژمارەی کارتی نیشتمانی", "الرقم العائلی",
        "ڕۆژی دەرچوونی کارت", "مانگی دەرچوونی کارت", "ساڵی دەرچوونی کارت",
        "ڕۆژی بەسەرچوونی کارت", "مانگی بەسەرچوونی کارت", "ساڵی بەسەرچوونی کارت")
    const val SHEET_EMPLOYEE = "کارمەند"
    const val SHEET_SPOUSE = "هاوسەر"
    const val SHEET_CHILDREN = "منداڵان"
}

object Names {
    fun full(p: Person?) = listOf(p?.name, p?.father, p?.grand).joinToString(" ") { it.orEmpty().trim() }.replace(Regex("\\s+"), " ").trim()
    /** Child full name = child first name + peshmerga first name + peshmerga father (e.g. «ئادەم ئاکار جبار»). */
    fun child(c: Person, pesh: Person?): String {
        val first = c.firstName
        return if (pesh != null && pesh.firstName.isNotEmpty())
            listOf(first, pesh.firstName, pesh.father.split(' ').firstOrNull().orEmpty()).filter { it.isNotEmpty() }.joinToString(" ")
        else full(c)
    }
    fun sexKu(s: String) = when (s) { "M" -> "نێر"; "F" -> "مێ"; else -> "" }
}

object MinistryExport {
    fun build(families: List<Family>): XlsxWriter {
        val emp = mutableListOf(Headers.EMPLOYEE); val sp = mutableListOf(Headers.SPOUSE); val ch = mutableListOf(Headers.CHILDREN)
        for (f in families) {
            val pesh = f.peshmerga ?: continue
            val pn = Names.full(pesh)
            val (id, im, iy) = Dates.dmy(pesh.issue); val (ed, em, ey) = Dates.dmy(pesh.expiry)
            emp += listOf(f.upn, pn, pesh.nid, pesh.fam, f.mobile, id, im, iy, ed, em, ey)
            f.wife?.let { w ->
                val (md, mm, my) = Dates.dmy(f.marriageDate)
                sp += listOf(f.upn, pn, Names.full(w), "", "", "", "", md, mm, my, contractDigits(f.contractNo), w.nid, w.fam)
            }
            for (c in f.children.filter { it.counted }) {   // boys born before 2009 and children beyond the 4th are not claimed
                val (bd, bm, by) = Dates.dmy(c.birth); val (cid, cim, ciy) = Dates.dmy(c.issue); val (ced, cem, cey) = Dates.dmy(c.expiry)
                ch += listOf(f.upn, pn, Names.child(c, pesh), Names.sexKu(c.sex), bd, bm, by, "", c.nid, c.fam, cid, cim, ciy, ced, cem, cey)
            }
        }
        return XlsxWriter().sheet(Headers.SHEET_EMPLOYEE, emp).sheet(Headers.SHEET_SPOUSE, sp).sheet(Headers.SHEET_CHILDREN, ch)
    }
}

/** Extra data for the Scan_Check patch, from the imported UPN list. */
data class UpnInfo(val upn: String = "", val name: String = "", val nid: String = "", val zNo: String = "",
                   val rank: String = "", val group: String = "", val unit: String = "", val mobile: String = "")

object ScanCheckExport {
    fun build(families: List<Family>, upnOf: (Family) -> UpnInfo?, nowEpoch: Long = System.currentTimeMillis() / 1000,
              today: LocalDate = LocalDate.now()): String {
        val patch = JSONObject()
        var pv = nowEpoch
        for (f in families) {
            val pesh = f.peshmerga ?: continue
            val info = upnOf(f)
            val upn = f.upn.ifEmpty { info?.upn.orEmpty() }
            val key = upn.ifEmpty { pesh.nid }
            val fm = JSONArray()
            fun row(role: String, name: String, p: Person) = JSONArray(listOf(role, name, Names.sexKu(p.sex), p.birth, p.nid, p.fam, p.issue, p.expiry, ""))
            fm.put(row("s", Names.full(pesh), pesh))
            f.wife?.let { fm.put(row("w", Names.full(it), it)) }
            f.children.forEach { fm.put(row("c", Names.child(it, pesh), it)) }
            val notes = JSONArray()
            for (p in f.members) {
                if (p.issueFlag == "حیسابکراو") notes.put("${p.firstName}: بەرواری دەرچوون حیسابکراوە")
                if (p.issueFlag == "پێویستی بە سکانە") notes.put("${p.firstName}: بەرواری دەرچوون پێویستی بە سکانە")
                if (p.needsReview) notes.put("${p.firstName}: " + p.flags.filter { it.severity.name != "INFO" }.joinToString("، ") { it.message })
            }
            if (upn.isEmpty()) notes.put("UPN نەدۆزرایەوە — کلیل ژمارەی نیشتمانییە")
            val o = JSONObject()
                .put("k", key).put("s", info?.zNo.orEmpty()).put("n", info?.name?.ifEmpty { null } ?: Names.full(pesh))
                .put("r", info?.rank.orEmpty()).put("g", info?.group.orEmpty()).put("st", "کارا").put("u", upn)
                .put("id", pesh.nid).put("m", f.mobile.ifEmpty { info?.mobile.orEmpty() }).put("w", info?.unit.orEmpty())
                .put("sc", 1).put("pv", pv++)
                .put("fm", fm)
                .put("md", f.marriageDate).put("mc", contractDigits(f.contractNo))
                .put("f", JSONObject().put("h", f.wife?.let { Names.full(it) } ?: "")
                    .put("c", JSONArray(f.children.map { JSONArray(listOf(it.firstName, it.birth.take(4))) }))
                    .put("p", JSONArray()).put("m", JSONArray()))
                .put("fp", JSONArray()).put("pr", JSONArray()).put("nf", JSONArray()).put("nt", notes)
            patch.put(key, o)
        }
        return JSONObject().put("v", 5).put("app", "Scan_Check").put("date", today.toString()).put("_by", Ownership.BY).put("patch", patch).toString()
    }
}

object TableExport {
    val COLS = listOf("family", "role", "nid", "name", "father", "grand", "mother", "mother_father", "mrz_name", "sex",
        "birth", "issue", "issue_flag", "expiry", "fam_no", "name_engine", "flags")

    private fun values(f: Family, p: Person) = listOf(f.key, p.role.code, p.nid, p.name, p.father, p.grand, p.mother, p.motherFather,
        p.mrzName, p.sex, p.birth, p.issue, p.issueFlag, p.expiry, p.fam, p.nameEngine, p.flags.joinToString(" | ") { it.message })

    fun csv(families: List<Family>): ByteArray {
        fun q(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        val sb = StringBuilder("\uFEFF").append(COLS.joinToString(",")).append("\r\n")
        // NIDs are prefixed with a tab-free apostrophe-less form; Excel keeps them as text because of ="…"
        for (f in families) for (p in f.members) sb.append(values(f, p).mapIndexed { i, v -> if (COLS[i] == "nid" && v.isNotEmpty()) "=\"$v\"" else q(v) }.joinToString(",")).append("\r\n")
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    fun json(families: List<Family>): String = JSONArray(families.map { f ->
        JSONObject().put("family", f.key).put("upn", f.upn).put("marriage_date", f.marriageDate).put("contract", f.contractNo)
            .put("members", JSONArray(f.members.map { p -> JSONObject(COLS.zip(values(f, p)).toMap()) }))
    }).toString(1)

    fun debug(pages: List<PageResult>): String = JSONArray(pages.map { pg ->
        JSONObject().put("page", pg.page).put("lines", pg.lineCount).put("rotation", pg.rotation).put("text", pg.rawText)
            .put("backs", JSONArray(pg.backs.map { JSONObject().put("mrz", it.mrzText).put("nid", it.mrz.nid).put("birth", it.mrz.birth)
                .put("expiry", it.mrz.expiry).put("ok_birth", it.mrz.okBirth).put("ok_exp", it.mrz.okExpiry).put("dates", JSONArray(it.dates)).put("fam", it.fam) }))
            .put("fronts", JSONArray(pg.fronts.map { JSONObject().put("nid", it.nid).put("text", it.rawText)
                .put("names", it.names?.let { n -> JSONObject().put("name", n.name).put("father", n.father).put("grand", n.grand).put("mother", n.mother) })
                .put("names_ai", it.namesAi?.let { n -> JSONObject().put("name", n.name).put("father", n.father).put("grand", n.grand).put("mother", n.mother) }) }))
    }).toString(1)
}

fun Role.ku() = when (this) { Role.PESHMERGA -> "پێشمەرگە"; Role.WIFE -> "هاوسەر"; Role.CHILD -> "منداڵ" }

/** v3 §5: authorship marks on exported files (no data rows change). */
object Ownership {
    const val AUTHOR = "هاوکار باقی"
    const val COMPANY = "فەوجی ٣ — لیوای ٥١"
    const val APP = "Fawj3 Card Reader"
    const val BY = "Fawj3 Card Reader — هاوکار باقی"
    fun xlsx(version: String, device: String, date: String = java.time.LocalDate.now().toString()) =
        XlsxWriter.DocProps(AUTHOR, COMPANY, "$APP $version · $device · $date")
    fun pdf(version: String) = PdfWriter.Info(AUTHOR, "$APP $version")
}
