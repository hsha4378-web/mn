package krd.fawj3.callerid

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

object ContactRepo {
    private const val DB = "contacts.json"
    /** Bump when the bundled JSON in assets changes: installed apps then merge it in once. */
    private const val BUNDLED_DATA_VERSION = 2
    private val lock = Any()
    @Volatile private var contacts: List<Contact> = emptyList()
    @Volatile private var shown: List<Contact> = emptyList()
    @Volatile private var index: Map<String, List<Contact>> = emptyMap()
    @Volatile private var loaded = false

    /** Everyone that may be shown: has a phone number and is not deleted. */
    fun all(): List<Contact> = shown
    fun allIncludingHidden(): List<Contact> = contacts.filter { !it.deleted }
    fun byId(id: String?): Contact? = contacts.firstOrNull { it.id == id }

    fun photosDir(ctx: Context) = File(ctx.filesDir, "photos").apply { mkdirs() }
    fun photoFile(ctx: Context, c: Contact): File? =
        c.photo?.let { File(photosDir(ctx), it) }?.takeIf { it.exists() }

    /** Loads the local DB; first start builds it from assets; after an app update merges the new bundled data. */
    fun ensureLoaded(ctx: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val f = File(ctx.filesDir, DB)
            if (f.exists()) runCatching {
                val arr = JSONArray(f.readText())
                setData((0 until arr.length()).map { Contact.fromJson(arr.getJSONObject(it)) })
            }
            val prefs = Prefs(ctx)
            if (contacts.isEmpty()) importBundled(ctx)
            else if (prefs.dataVersion < BUNDLED_DATA_VERSION) {
                runCatching { ctx.assets.open("fawj3_callerid_data.json").use { apply(ctx, parseAny(it.readBytes()), replace = true) } }
                prefs.dataVersion = BUNDLED_DATA_VERSION
            }
            loaded = true
        }
    }

    /** Bundled JSON (details) + VCF (photos). People the user added or edited are kept. */
    fun importBundled(ctx: Context) {
        synchronized(lock) {
            val json = runCatching { ctx.assets.open("fawj3_callerid_data.json").use { parseAny(it.readBytes()) } }.getOrNull()
            val vcf = runCatching { ctx.assets.open("Fawj3_Contacts_v5.vcf").use { parseAny(it.readBytes()) } }.getOrNull()
            if (json != null) apply(ctx, json, replace = true)
            if (vcf != null) apply(ctx, vcf, replace = json == null)
            Prefs(ctx).dataVersion = BUNDLED_DATA_VERSION
        }
    }

    private fun sharesPhone(a: Contact, b: Contact) =
        a.phones.any { x -> norm(x).length >= 7 && b.phones.any { y -> norm(x) == norm(y) } }

    /**
     * Merges imported records: matched by UPN, else by phone (+name), else by name.
     * replace=true drops people missing from the file, except ones the user added or edited.
     * Edited people and deleted markers are never overwritten (counted as skipped).
     */
    fun apply(ctx: Context, incoming: List<Parsed>, replace: Boolean): ImportResult {
        synchronized(lock) {
            val list = ArrayList(contacts.map { it.copy() })
            val touched: MutableSet<Contact> = java.util.Collections.newSetFromMap(java.util.IdentityHashMap())
            var added = 0; var updated = 0; var skipped = 0
            for (p in incoming) {
                val n = p.c
                val nn = normName(n.name)
                val free = list.filter { it !in touched }
                val differentUpn = { c: Contact -> c.upn.isNotBlank() && n.upn.isNotBlank() && c.upn != n.upn }
                val target = (if (n.upn.isNotBlank()) free.firstOrNull { it.upn == n.upn } else null)
                    ?: free.firstOrNull { !differentUpn(it) && sharesPhone(it, n) && normName(it.name) == nn }
                    ?: free.firstOrNull { !differentUpn(it) && sharesPhone(it, n) }
                    ?: free.firstOrNull { !differentUpn(it) && nn.isNotEmpty() && normName(it.name) == nn }
                if (target == null) {
                    added++
                    val c = n.copy(id = UUID.randomUUID().toString(), photo = null, edited = false, userAdded = false, deleted = false,
                        wife = n.wife.coerceAtLeast(0), children = n.children.coerceAtLeast(0))
                    savePhoto(ctx, c, p.photoBytes)
                    list += c; touched += c; continue
                }
                touched += target
                if (target.deleted || target.edited) {
                    skipped++
                    if (!target.deleted && target.photo == null) savePhoto(ctx, target, p.photoBytes)
                    continue
                }
                updated++
                val c = target
                c.name = n.name.ifBlank { c.name }
                c.phones = mergePhones(c.phones, n.phones)
                c.rank = n.rank.ifBlank { c.rank }; c.place = n.place.ifBlank { c.place }
                c.note = n.note.ifBlank { c.note }
                if (p.fromVcf) { if (c.z.isBlank()) c.z = n.z } else c.z = n.z.ifBlank { c.z }
                c.upn = n.upn.ifBlank { c.upn }; c.group = n.group.ifBlank { c.group }
                if (n.wife >= 0 && !p.fromVcf) c.wife = n.wife
                if (n.children >= 0 && !p.fromVcf) c.children = n.children
                c.sariya = n.sariya.ifBlank { c.sariya }; c.workplace = n.workplace.ifBlank { c.workplace }
                c.unit = n.unit.ifBlank { c.unit }; c.residence = n.residence.ifBlank { c.residence }
                c.salary = n.salary.ifBlank { c.salary }
                c.subAmount = n.subAmount.ifBlank { c.subAmount }; c.subStatus = n.subStatus.ifBlank { c.subStatus }
                c.subMonth = n.subMonth.ifBlank { c.subMonth }
                savePhoto(ctx, c, p.photoBytes)
            }
            val result = if (replace) list.filter { it in touched || it.edited || it.userAdded } else list
            commit(ctx, result)
            return ImportResult(added, updated, skipped)
        }
    }

    private fun savePhoto(ctx: Context, c: Contact, bytes: ByteArray?) {
        if (bytes == null || bytes.isEmpty()) return
        val name = UUID.randomUUID().toString() + ".jpg"
        File(photosDir(ctx), name).writeBytes(bytes)
        c.photo = name
    }

    /** Add or replace one person (from the edit form). newPhoto = null keeps the old photo. */
    fun upsert(ctx: Context, c: Contact, newPhoto: ByteArray?) {
        synchronized(lock) {
            ensureLoaded(ctx)
            val list = ArrayList(contacts.map { it.copy() })
            val copy = c.copy(edited = true)
            savePhoto(ctx, copy, newPhoto)
            val i = list.indexOfFirst { it.id == c.id }
            if (i >= 0) list[i] = copy else list += copy.apply { userAdded = true }
            commit(ctx, list)
        }
    }

    fun delete(ctx: Context, id: String) {
        synchronized(lock) {
            val list = ArrayList(contacts.map { it.copy() })
            val c = list.firstOrNull { it.id == id } ?: return
            // people from the official data stay as hidden markers so an update does not bring them back
            if (c.userAdded) list.remove(c) else { c.deleted = true; c.photo = null }
            commit(ctx, list)
        }
    }

    /** In-place changes on a copy of everyone (salary import), then saved. */
    fun modify(ctx: Context, block: (MutableList<Contact>) -> Unit) {
        synchronized(lock) {
            val list = ArrayList(contacts.map { it.copy() })
            block(list)
            commit(ctx, list)
        }
    }

    // ---------- backup ----------
    fun exportBackup(ctx: Context): ByteArray {
        ensureLoaded(ctx)
        val arr = JSONArray()
        contacts.forEach { c ->
            val o = c.toJson()
            photoFile(ctx, c)?.let { o.put("photo_b64", Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)) }
            o.remove("photo")
            arr.put(o)
        }
        return JSONObject().put("fawj3_backup", 1).put("app", "krd.fawj3.callerid")
            .put("created", System.currentTimeMillis()).put("contacts", arr).toString().toByteArray()
    }

    fun isBackup(bytes: ByteArray): Boolean = runCatching {
        val head = String(bytes, 0, minOf(bytes.size, 200), Charsets.UTF_8)
        head.contains("\"fawj3_backup\"")
    }.getOrDefault(false)

    /** Replaces everything with the backup. Returns how many people were restored. */
    fun restoreBackup(ctx: Context, bytes: ByteArray): Int {
        synchronized(lock) {
            val arr = JSONObject(String(bytes, Charsets.UTF_8)).getJSONArray("contacts")
            val list = ArrayList<Contact>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val c = Contact.fromJson(o).copy(photo = null)
                val b64 = o.optString("photo_b64")
                if (b64.isNotEmpty()) savePhoto(ctx, c, runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull())
                list += c
            }
            commit(ctx, list)
            Prefs(ctx).dataVersion = BUNDLED_DATA_VERSION
            return list.count { it.visible }
        }
    }

    private fun commit(ctx: Context, list: List<Contact>) {
        save(ctx, list)
        val used = list.mapNotNull { it.photo }.toHashSet()
        photosDir(ctx).listFiles()?.forEach { if (it.name !in used) it.delete() }
        setData(list)
        loaded = true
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
        val vis = list.filter { it.visible }
        val m = HashMap<String, MutableList<Contact>>()
        vis.forEach { c -> c.phones.map { norm(it) }.filter { it.length >= 7 }.distinct().forEach { m.getOrPut(it) { ArrayList() } += c } }
        contacts = list; shown = vis; index = m
    }

    fun lookup(ctx: Context, number: String?): List<Contact> {
        if (number.isNullOrBlank()) return emptyList()
        ensureLoaded(ctx)
        val n = norm(number)
        if (n.length < 7) return emptyList()
        return index[n] ?: emptyList()
    }

    /** Other visible people that already use this number. */
    fun owners(number: String, exceptId: String?): List<Contact> =
        index[norm(number)].orEmpty().filter { it.id != exceptId }

    fun search(q: String): List<Contact> {
        val t = q.trim()
        if (t.isEmpty()) return shown
        val nq = normName(t)
        val dq = digits(t)
        return shown.filter { c ->
            normName(c.name).contains(nq) || normName(c.rank).contains(nq) || normName(c.sariya).contains(nq) ||
                normName(c.workplace).contains(nq) || normName(c.place).contains(nq) ||
                (dq.isNotEmpty() && (c.z == dq || c.phones.any { digits(it).contains(dq) || norm(it).contains(dq) }))
        }
    }

    /** Money formatted as 1,234,000 د.ع (raw text when it is not a plain number). */
    fun money(s: String): String {
        val t = s.replace(Regex("[\\s,٬،]|د\\.ع|دینار|دينار|IQD", RegexOption.IGNORE_CASE), "")
            .map { if (it in '\u0660'..'\u0669') '0' + (it - '\u0660') else if (it in '\u06F0'..'\u06F9') '0' + (it - '\u06F0') else it }
            .joinToString("").substringBefore('.').substringBefore('٫')
        if (t.isEmpty() || !t.all { it.isDigit() } || t.length > 15) return s.trim()
        return "%,d".format(java.util.Locale.US, t.toLong()) + " د.ع"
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
            val c = Contact.fromJson(arr.getJSONObject(i), missingAsMinus1 = true).copy(photo = null, edited = false, userAdded = false, deleted = false)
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
