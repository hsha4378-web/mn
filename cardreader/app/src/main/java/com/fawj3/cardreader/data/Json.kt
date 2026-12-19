package com.fawj3.cardreader.data

import com.fawj3.cardreader.core.*
import org.json.JSONArray
import org.json.JSONObject

/** PageResult / edits ⇄ JSON for Room. */
object Json {
    private fun s(o: JSONObject, k: String): String? = if (!o.has(k) || o.isNull(k)) null else o.getString(k)
    private fun strs(a: JSONArray?): List<String> = a?.let { (0 until it.length()).map { i -> it.getString(i) } } ?: emptyList()

    fun mrz(m: Mrz) = JSONObject().put("nid", m.nid).put("doc", m.docNo).put("birth", m.birth).put("sex", m.sex)
        .put("exp", m.expiry).put("name", m.name).put("okD", m.okDoc).put("okB", m.okBirth).put("okE", m.okExpiry).put("rep", m.repaired)
        .put("lines", JSONArray(m.lines))

    fun mrz(o: JSONObject) = Mrz(s(o, "nid"), s(o, "doc"), s(o, "birth"), s(o, "sex"), s(o, "exp"), s(o, "name"),
        o.optBoolean("okD"), o.optBoolean("okB"), o.optBoolean("okE"), o.optBoolean("rep"),
        o.optJSONArray("lines")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList())

    fun names(n: FrontNames?) = n?.let {
        JSONObject().put("name", it.name).put("father", it.father).put("grand", it.grand).put("mother", it.mother)
            .put("mf", it.motherFather).put("sex", it.sex).put("eng", it.engine).put("conf", it.confidence)
    }

    fun names(o: JSONObject?) = o?.let {
        FrontNames(it.optString("name"), it.optString("father"), it.optString("grand"), it.optString("mother"),
            it.optString("mf"), s(it, "sex"), it.optString("eng"), it.optDouble("conf", 0.0))
    }

    fun page(p: PageResult): String = JSONObject().put("page", p.page).put("n", p.lineCount).put("rot", p.rotation).put("text", p.rawText).put("cards", p.cards)
        .put("backs", JSONArray(p.backs.map { b ->
            JSONObject().put("mrz", mrz(b.mrz)).put("dates", JSONArray(b.dates)).put("fam", b.fam)
                .put("mbox", b.mrzBox.encode()).put("cbox", b.cardBox.encode()).put("txt", b.mrzText)
                .put("iss", b.issueTxt).put("exp", b.expiryTxt).put("bir", b.birthTxt).put("issA", JSONArray(b.issueAlts)).put("via", b.via)
        }))
        .put("fronts", JSONArray(p.fronts.map { f ->
            JSONObject().put("nid", f.nid).put("nbox", f.nidBox.encode()).put("namebox", f.nameBox.encode()).put("cbox", f.cardBox.encode())
                .put("names", names(f.names)).put("ai", names(f.namesAi)).put("raw", f.rawText)
                .put("doc", f.docNo).put("via", f.via).put("aiS", JSONObject(f.aiStatus))
        })).toString()

    fun page(json: String): PageResult? {
        if (json.isBlank()) return null
        val o = JSONObject(json)
        val backs = o.optJSONArray("backs")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { b ->
            BackRead(mrz(b.getJSONObject("mrz")), b.optJSONArray("dates")?.let { d -> (0 until d.length()).map { d.getString(it) } } ?: emptyList(),
                s(b, "fam"), Box.decode(b.optString("mbox")) ?: Box(0, 0, 0, 0), Box.decode(b.optString("cbox")) ?: Box(0, 0, 0, 0), b.optString("txt"),
                s(b, "iss"), s(b, "exp"), s(b, "bir"), strs(b.optJSONArray("issA")), b.optString("via", "page"))
        } } ?: emptyList()
        val fronts = o.optJSONArray("fronts")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.map { f ->
            FrontRead(f.getString("nid"), Box.decode(f.optString("nbox")) ?: Box(0, 0, 0, 0), Box.decode(f.optString("namebox")) ?: Box(0, 0, 0, 0),
                Box.decode(f.optString("cbox")) ?: Box(0, 0, 0, 0), names(f.optJSONObject("names")), names(f.optJSONObject("ai")), f.optString("raw"),
                s(f, "doc"), f.optString("via", "page"), f.optJSONObject("aiS")?.let { m -> m.keys().asSequence().associateWith { m.getString(it) } } ?: emptyMap())
        } } ?: emptyList()
        return PageResult(o.optInt("page"), backs, fronts, o.optInt("n"), o.optString("text"), o.optInt("rot"), o.optInt("cards"))
    }

    fun personEdit(e: PersonEdit): String = JSONObject().put("nid", e.nid).put("fields", JSONObject(e.fields)).put("role", e.role)
        .put("fam", e.fam).put("del", e.deleted).put("into", e.mergedInto).toString()

    fun personEdit(j: String): PersonEdit {
        val o = JSONObject(j)
        val f = o.optJSONObject("fields")
        val fields = f?.keys()?.asSequence()?.associateWith { f.getString(it) } ?: emptyMap()
        return PersonEdit(o.getString("nid"), fields, s(o, "role"), s(o, "fam"), o.optBoolean("del"), s(o, "into"))
    }

    fun familyEdit(e: FamilyEdit): String = JSONObject().put("key", e.key).put("md", e.marriageDate).put("mc", e.contractNo)
        .put("upn", e.upn).put("mob", e.mobile).put("nm", e.newlyMarried).put("rn", e.rosterNid).toString()

    fun familyEdit(j: String): FamilyEdit {
        val o = JSONObject(j)
        return FamilyEdit(o.getString("key"), o.optString("md"), o.optString("mc"), o.optString("upn"), o.optString("mob"), o.optBoolean("nm"), o.optString("rn"))
    }
}
