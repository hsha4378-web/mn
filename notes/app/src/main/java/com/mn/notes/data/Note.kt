package com.mn.notes.data

import android.content.Context
import androidx.core.content.ContextCompat
import com.mn.notes.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Note(
    var id: Long = 0,
    var uid: String = UUID.randomUUID().toString(),
    var title: String = "",
    var body: String = "",
    var isChecklist: Boolean = false,
    var color: Int = 0,
    var pinned: Boolean = false,
    var archived: Boolean = false,
    /** time it was moved to trash, 0 = not in trash */
    var trashed: Long = 0,
    var locked: Boolean = false,
    var category: String = "",
    /** reminder time in ms, 0 = none */
    var reminder: Long = 0,
    var images: MutableList<String> = mutableListOf(),
    /** voice recordings (file names in the audio folder) */
    var audio: MutableList<String> = mutableListOf(),
    var created: Long = System.currentTimeMillis(),
    var updated: Long = System.currentTimeMillis(),
) {
    val isEmpty get() = title.isBlank() && body.isBlank() && images.isEmpty() && audio.isEmpty()

    fun deepCopy() = copy(images = images.toMutableList(), audio = audio.toMutableList())

    /** title + body as plain text, for sharing and copying */
    fun plainText(): String {
        val text = if (isChecklist) Checklist.parse(body).joinToString("\n") {
            (if (it.checked) "☑ " else "☐ ") + it.text
        } else body
        return listOf(title, text).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    fun toJson() = JSONObject().apply {
        put("uid", uid); put("title", title); put("body", body); put("checklist", isChecklist)
        put("color", color); put("pinned", pinned); put("archived", archived); put("trashed", trashed)
        put("locked", locked); put("category", category); put("reminder", reminder)
        put("images", JSONArray(images)); put("audio", JSONArray(audio)); put("created", created); put("updated", updated)
    }

    companion object {
        fun fromJson(o: JSONObject) = Note(
            uid = o.optString("uid").ifEmpty { UUID.randomUUID().toString() },
            title = o.optString("title"), body = o.optString("body"),
            isChecklist = o.optBoolean("checklist"), color = o.optInt("color"),
            pinned = o.optBoolean("pinned"), archived = o.optBoolean("archived"),
            trashed = o.optLong("trashed"), locked = o.optBoolean("locked"),
            category = o.optString("category"), reminder = o.optLong("reminder"),
            images = o.optJSONArray("images")?.let { a -> MutableList(a.length()) { a.getString(it) } }
                ?: mutableListOf(),
            audio = o.optJSONArray("audio")?.let { a -> MutableList(a.length()) { a.getString(it) } }
                ?: mutableListOf(),
            created = o.optLong("created", System.currentTimeMillis()),
            updated = o.optLong("updated", System.currentTimeMillis()),
        )
    }
}

data class CheckItem(var text: String, var checked: Boolean = false)

/** A checklist is kept in the note body as lines of "- [ ] text" / "- [x] text". */
object Checklist {
    fun parse(body: String): MutableList<CheckItem> = body.lines().filter { it.isNotBlank() }.map { line ->
        when {
            line.startsWith("- [x] ", true) -> CheckItem(line.substring(6), true)
            line.startsWith("- [ ] ") -> CheckItem(line.substring(6), false)
            else -> CheckItem(line.trim(), false)
        }
    }.toMutableList()

    fun serialize(items: List<CheckItem>) =
        items.joinToString("\n") { (if (it.checked) "- [x] " else "- [ ] ") + it.text.replace('\n', ' ') }

    fun fromText(text: String) = serialize(text.lines().filter { it.isNotBlank() }.map { CheckItem(it.trim()) })
    fun toText(body: String) = parse(body).joinToString("\n") { it.text }
}

object NoteColors {
    const val COUNT = 10 // 0 = no color
    private val ids = intArrayOf(
        0, R.color.note_1, R.color.note_2, R.color.note_3, R.color.note_4, R.color.note_5,
        R.color.note_6, R.color.note_7, R.color.note_8, R.color.note_9,
    )
    fun get(c: Context, index: Int): Int? =
        if (index in 1 until COUNT) ContextCompat.getColor(c, ids[index]) else null

    /** the colour of the letter square on a card: the chosen colour, or one picked from the note itself */
    fun avatar(c: Context, n: Note): Int =
        get(c, n.color) ?: ContextCompat.getColor(c, ids[1 + Math.floorMod(n.uid.hashCode(), COUNT - 1)])
}
