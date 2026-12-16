package krd.fawj3.callerid

import org.json.JSONArray
import org.json.JSONObject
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
    var sariya: String = "",     // سریە
    var workplace: String = "",  // شوێنکار
    var unit: String = "",
    var residence: String = "",
    var salary: String = "",     // مووچە
    var subAmount: String = "",  // ئابوونە
    var subStatus: String = "",
    var subMonth: String = "",
    var photo: String? = null,   // file name inside filesDir/photos
    var edited: Boolean = false, // user edits win over imported data
    var userAdded: Boolean = false,
    var deleted: Boolean = false, // kept as a hidden marker so updates do not bring the person back
    var id: String = UUID.randomUUID().toString(),
) {
    /** Shown in lists and popups only with a phone number and when not deleted. */
    val visible get() = !deleted && phones.any { ContactRepo.norm(it).length >= 7 }

    fun hasSub() = subAmount.isNotBlank() || subStatus.isNotBlank() || subMonth.isNotBlank()

    /** true = paid, false = not paid, null = unknown */
    fun subPaid(): Boolean? {
        val s = ContactRepo.normName(subStatus)
        if (s.isBlank()) return null
        val no = s in setOf("no", "0", "✗", "x", "نا", "نەخێر", "false") ||
            listOf("نەدراو", "نهدراو", "نه دراو", "لم ", "غير", "unpaid", "not paid").any { s.contains(it) } || s == "لم"
        if (no) return false
        val yes = s in setOf("yes", "1", "✓", "بەڵێ", "true", "تم") ||
            listOf("دراو", "paid", "مدفوع", "واصل", "تم ").any { s.contains(it) }
        return if (yes) true else null
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("phones", JSONArray(phones)).put("rank", rank)
        .put("place", place).put("note", note).put("z", z).put("upn", upn)
        .put("group", group).put("wife", wife).put("children", children)
        .put("sariya", sariya).put("workplace", workplace).put("unit", unit).put("residence", residence)
        .put("salary", salary)
        .put("subscription", JSONObject().put("amount", subAmount).put("status", subStatus).put("last_month", subMonth))
        .put("photo", photo ?: "")
        .put("edited", edited).put("user_added", userAdded).put("deleted", deleted)

    companion object {
        private fun str(o: JSONObject, k: String): String {
            val v = o.opt(k) ?: return ""
            if (v == JSONObject.NULL) return ""
            return when (v) {
                is Double -> if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
                else -> v.toString()
            }.trim()
        }

        /** missingAsMinus1: imports use -1 for "not in the file" so existing values are kept. */
        fun fromJson(o: JSONObject, missingAsMinus1: Boolean = false): Contact {
            val ph = o.optJSONArray("phones")
            val phones = if (ph != null) (0 until ph.length()).map { ph.optString(it) }
            else listOfNotNull(str(o, "phone").ifBlank { null })
            val sub = o.opt("subscription")
            val (sa, ss, sm) = when (sub) {
                is JSONObject -> Triple(str(sub, "amount"), str(sub, "status"), str(sub, "last_month"))
                null, JSONObject.NULL -> Triple("", "", "")
                else -> Triple(sub.toString(), "", "")
            }
            val miss = if (missingAsMinus1) -1 else 0
            return Contact(
                name = str(o, "name"),
                phones = phones.map { it.trim() }.filter { it.isNotEmpty() },
                rank = str(o, "rank"), place = str(o, "place"),
                note = o.optString("note"), z = str(o, "z"),
                upn = str(o, "upn"), group = str(o, "group"),
                wife = if (o.has("wife")) o.optInt("wife", 0) else miss,
                children = if (o.has("children")) o.optInt("children", 0) else miss,
                sariya = str(o, "sariya"), workplace = str(o, "workplace"),
                unit = str(o, "unit"), residence = str(o, "residence"),
                salary = str(o, "salary"), subAmount = sa, subStatus = ss, subMonth = sm,
                photo = str(o, "photo").ifBlank { null },
                edited = o.optBoolean("edited"), userAdded = o.optBoolean("user_added"),
                deleted = o.optBoolean("deleted"),
                id = str(o, "id").ifBlank { UUID.randomUUID().toString() },
            )
        }
    }
}

/** Incoming record from an import file; photo bytes are only kept until saved. */
class Parsed(val c: Contact, val photoBytes: ByteArray?, val fromVcf: Boolean)

data class ImportResult(val added: Int, val updated: Int, val skipped: Int)
