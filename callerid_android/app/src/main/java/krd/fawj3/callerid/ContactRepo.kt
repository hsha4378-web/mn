package krd.fawj3.callerid

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Contact(
    var name: String,
    var phones: List<String>,
    var rank: String = "",
    var place: String = "",
    var note: String = "",
    var z: String = "",
    var upn: String = "",
    var group: String = "",
    var wife: Int = 0,
    var children: Int = 0,
    var photo: String? = null, // file name inside filesDir/photos
) {
    fun toJson(): JSONObject = JSONObject()
        .put("name", name).put("phones", JSONArray(phones)).put("rank", rank)
        .put("place", place).put("note", note).put("z", z).put("upn", upn)
        .put("group", group).put("wife", wife).put("children", children)
        .put("photo", photo ?: "")

    companion object {
        fun fromJson(o: JSONObject): Contact {
            val ph = o.optJSONArray("phones")
            val phones = if (ph != null) (0 until ph.length()).map { ph.optString(it) }
            else listOfNotNull(o.optString("phone").ifBlank { null })
            return Contact(
                name = o.optString("name").trim(),
                phones = phones.map { it.trim() }.filter { it.isNotEmpty() },
                rank = o.optString("rank"), place = o.optString("place"),
                note = o.optString("note"), z = o.optString("z"),
                upn = o.optString("upn"), group = o.optString("group"),
                wife = o.optInt("wife", 0), children = o.optInt("children", 0),
                photo = o.optString("photo").ifBlank { null },
            )
        }
    }
}

/** Incoming record from an import file; photo bytes are only kept until saved. */
class Parsed(val c: Contact, val photoBytes: ByteArray?, val fromVcf: Boolean)

object ContactRepo {
    private const val DB = "contacts.json"
    private val lock = Any()
    @Volatile private var contacts: List<Contact> = emptyList()
    @Volatile private var index: Map<String, List<Contact>> = emptyMap()
    @Volatile private var loaded = false

    fun all(): List<Contact> = contacts

    fun photosDir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }
    fun photoFile(ctx: Context, c: Contact): File? =
        c.photo?.let { File(photosDir(ctx), it) }?.takeIf { it.exists() }

    /** Loads the local DB; on the very first start builds it from the bundled assets. */
    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val f = File(ctx.filesDir, DB)
            if (f.exists()) {
                runCatching {
                    val arr = JSONArray(f.readText())
                    setData((0 until arr.length()).map { Contact.fromJson(arr.getJSONObject(it)) })
                }
            }
            if (!f.exists() || contacts.isEmpty()) importBundled(ctx)
            loaded = true
        }
    }

    fun importBundled(ctx: Context) {
        synchronized(lock) {
            val json = runCatching { ctx.assets.open("fawj3_callerid_data.json").use { parseAny(it.readBytes()) } }.getOrNull()
            val vcf = runCatching { ctx.assets.open("Fawj3_Contacts_v5.vcf").use { parseAny(it.readBytes()) } }.getOrNull()
            // JSON gives the full details, the VCF adds the photos
            if (json != null) apply(ctx, json, replace = true)
            if (vcf != null) apply(ctx, vcf, replace = json == null)
        }
    }

    /** Merges imported records. replace=true drops people who are not in the file. Returns (added, updated). */
    fun apply(ctx: Context, incoming: List<Parsed>, replace: Boolean): Pair<Int, Int> {
        synchronized(lock) {
            val list = ArrayList(contacts.map { it.copy() })
            val touched: MutableSet<Contact> = java.util.Collections.newSetFromMap(java.util.IdentityHashMap())
            var added = 0; var updated = 0
            for (p in incoming) {
                val n = p.c
                val nn = normName(n.name)
                val target = list.firstOrNull { c -> c !in touched && normName(c.name) == nn }
                    ?: list.firstOrNull { c -> c !in touched && c.phones.any { a -> n.phones.any { b -> norm(a).length >= 7 && norm(a) == norm(b) } } }
                val c = if (target == null) {
                    added++; Contact(n.name, n.phones).also { list += it }
                } else { if (target !in touched) updated++; target }
                if (p.fromVcf) {
                    c.name = n.name.ifBlank { c.name }
                    c.phones = mergePhones(c.phones, n.phones)
                    if (n.rank.isNotBlank()) c.rank = n.rank
                    if (n.place.isNotBlank()) c.place = n.place
                    if (n.note.isNotBlank()) c.note = n.note
                    if (c.z.isBlank()) c.z = n.z
                } else {
                    c.name = n.name.ifBlank { c.name }
                    c.phones = mergePhones(c.phones, n.phones)
                    c.rank = n.rank.ifBlank { c.rank }; c.place = n.place.ifBlank { c.place }
                    c.note = n.note.ifBlank { c.note }; c.z = n.z.ifBlank { c.z }
                    c.upn = n.upn.ifBlank { c.upn }; c.group = n.group.ifBlank { c.group }
                    c.wife = n.wife; c.children = n.children
                }
                p.photoBytes?.let { bytes ->
                    val name = UUID.randomUUID().toString() + ".jpg"
                    File(photosDir(ctx), name).writeBytes(bytes)
                    c.photo = name
                }
                touched += c
            }
            val result = if (replace) list.filter { it in touched } else list
            save(ctx, result)
            // remove photo files nobody uses any more
            val used = result.mapNotNull { it.photo }.toHashSet()
            photosDir(ctx).listFiles()?.forEach { if (it.name !in used) it.delete() }
            setData(result)
            loaded = true
            return added to updated
        }
    }

    private fun mergePhones(old: List<String>, new: List<String>): List<String> {
        val out = ArrayList(new)
        old.forEach { o -> if (out.none { norm(it) == norm(o) }) out += o }
        return out
    }

    private fun save(ctx: Context, list: List<Contact>) {
        val arr = JSONArray(); list.forEach { arr.put(it.toJson()) }
        val tmp = File(ctx.filesDir, "$DB.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(File(ctx.filesDir, DB))
    }

    private fun setData(list: List<Contact>) {
        val m = HashMap<String, MutableList<Contact>>()
        list.forEach { c -> c.phones.map { norm(it) }.filter { it.length >= 7 }.distinct().forEach { m.getOrPut(it) { ArrayList() } += c } }
        contacts = list; index = m
    }

    fun lookup(ctx: Context, number: String?): List<Contact> {
        if (number.isNullOrBlank()) return emptyList()
        ensureLoaded(ctx)
        val n = norm(number)
        if (n.length < 7) return emptyList()
        return index[n] ?: emptyList()
    }

    fun search(q: String): List<Contact> {
        val t = q.trim()
        if (t.isEmpty()) return contacts
        val nq = normName(t)
        val dq = digits(t)
        return contacts.filter { c ->
            normName(c.name).contains(nq) || normName(c.rank).contains(nq) || normName(c.place).contains(nq) ||
                (dq.isNotEmpty() && (c.z == dq || c.phones.any { digits(it).contains(dq) || norm(it).contains(dq) }))
        }
    }

    // ---------- number / text normalisation ----------
    fun digits(s: String): String {
        val sb = StringBuilder()
        for (ch in s) when (ch) {
            in '0'..'9' -> sb.append(ch)
            in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
            in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
        }
        return sb.toString()
    }

    /** +964 / 00964 / 0 prefixes all compare on the last 10 digits (e.g. 7726588275). */
    fun norm(s: String): String { val d = digits(s); return if (d.length > 10) d.takeLast(10) else d.trimStart('0') }

    fun normName(s: String) = s.lowercase().replace('ي', 'ی').replace('ك', 'ک').replace('ى', 'ی')
        .replace('ة', 'ە').replace("‌", "").replace(Regex("\\s+"), " ").trim()

    // ---------- parsers ----------
    fun parseAny(bytes: ByteArray): List<Parsed> {
        val text = String(bytes, Charsets.UTF_8).removePrefix("﻿")
        val head = text.trimStart()
        return when {
            head.startsWith("[") || head.startsWith("{") -> parseJson(head)
            text.contains("BEGIN:VCARD", ignoreCase = true) -> parseVcf(text)
            else -> throw IllegalArgumentException("not VCF / JSON")
        }
    }

    private fun parseJson(text: String): List<Parsed> {
        val arr = if (text.startsWith("{")) JSONObject(text).let { it.optJSONArray("contacts") ?: it.optJSONArray("data") ?: JSONArray() }
        else JSONArray(text)
        return (0 until arr.length()).mapNotNull { i ->
            val c = Contact.fromJson(arr.getJSONObject(i)).copy(photo = null)
            if (c.name.isBlank() && c.phones.isEmpty()) null else Parsed(c, null, false)
        }
    }

    private fun parseVcf(raw: String): List<Parsed> {
        // quoted-printable soft breaks, then RFC folding
        val text = raw.replace("\r\n", "\n").replace("\r", "\n").replace(Regex("\n[ \t]"), "")
        val out = ArrayList<Parsed>()
        var cur: MutableMap<String, MutableList<String>>? = null
        var photo: ByteArray? = null
        val lines = text.split('\n')
        var li = 0
        while (li < lines.size) {
            var line = lines[li++]
            // quoted-printable soft line breaks (only on QP lines: base64 photos also end with '=')
            if (line.substringBefore(':').contains("QUOTED-PRINTABLE", true))
                while (line.endsWith("=") && li < lines.size) line = line.dropLast(1) + lines[li++]
            if (line.isBlank()) continue
            val colon = line.indexOf(':'); if (colon < 0) continue
            val left = line.substring(0, colon); val value = line.substring(colon + 1)
            val parts = left.split(';')
            val key = parts[0].substringAfter('.').uppercase()
            val params = parts.drop(1).joinToString(";").uppercase()
            when {
                key == "BEGIN" -> { cur = HashMap(); photo = null }
                key == "END" -> {
                    cur?.let { m -> buildVcf(m, photo)?.let { out += it } }
                    cur = null
                }
                key == "PHOTO" -> {
                    val b64 = value.substringAfter("base64,", value).filterNot { it.isWhitespace() }
                    if (params.contains("B") || value.startsWith("data:") || params.contains("BASE64"))
                        photo = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                }
                else -> {
                    val v = if (params.contains("QUOTED-PRINTABLE")) decodeQp(value) else value
                    cur?.getOrPut(key) { ArrayList() }?.add(unescape(v))
                }
            }
        }
        return out
    }

    private fun buildVcf(m: Map<String, List<String>>, photo: ByteArray?): Parsed? {
        val fn = m["FN"]?.firstOrNull()?.trim().orEmpty().ifBlank {
            m["N"]?.firstOrNull()?.split(';')?.filter { it.isNotBlank() }?.reversed()?.joinToString(" ").orEmpty()
        }
        val phones = m["TEL"].orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        if (fn.isBlank() && phones.isEmpty()) return null
        val note = m["NOTE"]?.firstOrNull().orEmpty()
        val z = Regex("(?m)^\\s*ز\\s*[:：]\\s*(\\S+)").find(note)?.groupValues?.get(1).orEmpty()
        return Parsed(
            Contact(
                name = fn, phones = phones,
                rank = m["TITLE"]?.firstOrNull().orEmpty().trim(),
                place = m["ORG"]?.firstOrNull().orEmpty().replace(';', ' ').trim(),
                note = note, z = z,
            ), photo, true,
        )
    }

    private fun unescape(s: String) = s.replace("\\n", "\n").replace("\\N", "\n")
        .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun decodeQp(s: String): String {
        val bytes = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '=' && i + 2 < s.length) {
                val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                if (v != null) { bytes.write(v); i += 3; continue }
            }
            ch.toString().toByteArray().forEach { bytes.write(it.toInt()) }; i++
        }
        return bytes.toString("UTF-8")
    }
}
